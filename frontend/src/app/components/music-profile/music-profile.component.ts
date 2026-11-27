import {Component, computed, DestroyRef, HostListener, inject, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {DatePipe, NgFor, NgIf} from '@angular/common';
import {RouterLink} from '@angular/router';
import {HttpErrorResponse} from '@angular/common/http';
import {Observable, Subscription, timer} from 'rxjs';
import {MusicProfileService} from '../../services/music-profile/music-profile.service';
import {MusicProfile} from '../../dtos/MusicProfile';
import {COVER_COLORS} from '../../utils/spotify';
import {SpotifyService} from '../../services/spotify/spotify.service';
import {createShareImage} from '../../utils/share-image';

/** Status texts while the profile is written, shown from {@code at} ms on. */
const LOADING_STEPS: { at: number; text: string }[] = [
  {at: 0, text: 'Gathering your top artists…'},
  {at: 2500, text: 'Listening through your top tracks…'},
  {at: 5000, text: 'Mapping your genres and moods…'},
  {at: 8000, text: 'Finding the right words…'},
  {at: 12000, text: 'Almost done…'},
  // the backend retries Gemini when it is overloaded, which takes longer
  {at: 20000, text: 'Gemini is busy right now, trying again…'},
  {at: 35000, text: 'Still on it, hang tight…'}
];

/** The loader only appears after this delay, so a saved profile doesn't flash it. */
const LOADER_DELAY_MS = 250;

export interface ProfileError {
  title: string;
  text: string;
}

@Component({
  selector: 'app-music-profile',
  standalone: true,
  imports: [NgIf, NgFor, DatePipe, RouterLink],
  templateUrl: './music-profile.component.html',
  styleUrl: './music-profile.component.scss'
})
export class MusicProfileComponent {

  private readonly destroyRef = inject(DestroyRef);
  private ticker?: Subscription;

  readonly colors = COVER_COLORS;
  readonly bars = [0, 1, 2, 3, 4];

  profile = signal<MusicProfile | null>(null);
  /** true while a profile is being loaded or written */
  busy = signal(true);
  error = signal<ProfileError | null>(null);
  /** ms since loading started, null while the loader is hidden */
  elapsed = signal<number | null>(null);

  loadingText = computed(() => {
    const t = this.elapsed() ?? 0;
    return [...LOADING_STEPS].reverse().find(step => t >= step.at)!.text;
  });
  /** Never quite reaches 100 %: we don't know how long Gemini takes. */
  progress = computed(() => 95 * (1 - Math.exp(-(this.elapsed() ?? 0) / 9000)));

  /** Share popup: open while true, shows the generated image */
  shareOpen = signal(false);
  shareImageUrl = signal<string | null>(null);
  shareImageError = signal(false);
  private shareImage: Blob | null = null;
  private username = '';

  /** Native file sharing (mobile, Safari, Edge); otherwise the popup offers a download. */
  readonly canShareFiles = typeof navigator !== 'undefined' && !!navigator.canShare &&
    navigator.canShare({files: [new File([''], 'test.png', {type: 'image/png'})]});

  constructor(private musicProfileService: MusicProfileService,
              spotifyService: SpotifyService) {
    this.destroyRef.onDestroy(() => {
      this.ticker?.unsubscribe();
      this.revokeImage();
    });
    spotifyService.profile$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: user => this.username = user.display_name || '',
      error: () => this.username = ''
    });
    this.load(this.musicProfileService.get());
  }

  @HostListener('document:keydown.escape')
  closeShare() {
    this.shareOpen.set(false);
  }

  /** Opens the popup and draws the image (again only if the profile changed). */
  async openShare() {
    const p = this.profile();
    if (!p) return;
    this.shareOpen.set(true);
    if (this.shareImageUrl() || this.shareImageError()) return;
    try {
      this.shareImage = await createShareImage({title: p.title, tags: p.tags, name: this.username});
      this.shareImageUrl.set(URL.createObjectURL(this.shareImage));
    } catch (e) {
      console.error(e);
      this.shareImageError.set(true);
    }
  }

  /**
   * Shares only the image via the native share sheet. No link: the page needs a login,
   * others couldn't open it.
   */
  async shareImageFile() {
    const p = this.profile();
    if (!p || !this.shareImage) return;
    const file = new File([this.shareImage], imageFileName(p), {type: 'image/png'});
    try {
      await navigator.share({files: [file]});
    } catch (e) {
      if (e instanceof DOMException && e.name === 'AbortError') return; // user closed the share sheet
      console.error(e);
      this.downloadImage();
    }
  }

  downloadImage() {
    const p = this.profile();
    const url = this.shareImageUrl();
    if (!p || !url) return;
    const a = document.createElement('a');
    a.href = url;
    a.download = imageFileName(p);
    a.click();
  }

  regenerate() {
    if (this.busy()) return;
    this.load(this.musicProfileService.regenerate());
  }

  retry() {
    this.load(this.profile() ? this.musicProfileService.regenerate() : this.musicProfileService.get());
  }

  /** Remaining top artists that are not shown as avatars. */
  moreArtists(profile: MusicProfile): number {
    return Math.max(0, profile.artistCount - profile.topArtists.length);
  }

  private load(request: Observable<MusicProfile>) {
    this.busy.set(true);
    this.error.set(null);
    this.startLoader();
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: profile => {
        this.profile.set(profile);
        this.revokeImage();
        this.done();
      },
      error: (error: unknown) => {
        console.error(error);
        this.error.set(errorFor(error));
        this.done();
      }
    });
  }

  private revokeImage() {
    const url = this.shareImageUrl();
    if (url) URL.revokeObjectURL(url);
    this.shareImageUrl.set(null);
    this.shareImageError.set(false);
    this.shareImage = null;
  }

  private done() {
    this.ticker?.unsubscribe();
    this.elapsed.set(null);
    this.busy.set(false);
  }

  private startLoader() {
    this.ticker?.unsubscribe();
    const start = Date.now();
    this.ticker = timer(LOADER_DELAY_MS, 400).subscribe(() => this.elapsed.set(Date.now() - start));
  }
}


/** e.g. "moodify-the-midnight-explorer.png" */
export function imageFileName(p: MusicProfile): string {
  const slug = p.title.toLowerCase().normalize('NFD').replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');
  return `moodify-${slug || 'music-profile'}.png`;
}

/** User-facing explanation; the backend sends {code} for Gemini problems. */
export function errorFor(error: unknown): ProfileError {
  const status = error instanceof HttpErrorResponse ? error.status : -1;
  const code = error instanceof HttpErrorResponse ? error.error?.code : undefined;

  switch (code) {
    case 'OVERLOADED':
      return {
        title: 'Gemini is overloaded right now',
        text: 'We tried 3 times, but Google\'s AI servers are getting more requests than they can handle at the moment ' +
          '(high demand). This is on Google\'s side and usually passes within a few minutes. Please try again later.'
      };
    case 'RATE_LIMITED':
      return {
        title: 'Request limit reached',
        text: 'The Gemini quota of this app is used up for the moment. Please try again in a minute or two. ' +
          'If it keeps happening, the daily quota is probably exhausted and resets tomorrow.'
      };
    case 'NOT_CONFIGURED':
      return {
        title: 'AI profile not set up',
        text: 'The server has no Gemini API key configured (GEMINI_API_KEY), so no profile can be written.'
      };
  }
  switch (status) {
    case 422:
      return {
        title: 'Not enough listening data yet',
        text: 'Spotify doesn\'t have enough top artists or tracks for you yet. Listen to some more music and try again in a few days.'
      };
    case 0:
      return {
        title: 'Server not reachable',
        text: 'The connection to the server failed. Check your internet connection and try again.'
      };
    default:
      return {
        title: 'Something went wrong',
        text: 'Your profile could not be written this time. Please try again.'
      };
  }
}
