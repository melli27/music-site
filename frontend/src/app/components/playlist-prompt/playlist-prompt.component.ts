import { Component, computed, DestroyRef, ElementRef, inject, signal, ViewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NgFor, NgIf } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { interval, Observable, Subscription } from 'rxjs';
import { MiniPlayerComponent } from '../mini-player/mini-player.component';
import { PlaylistPromptService } from '../../services/playlist-prompt/playlist-prompt.service';
import { Familiarity, SavedPlaylist, SuggestedTrack, Suggestions, TrackHint } from '../../dtos/PlaylistPrompt';
import { COVER_COLORS } from '../../utils/spotify';
import { errorFor, ProfileError } from '../music-profile/music-profile.component';

export const IDEAS = [
  'Rain, coffee, lo-fi',
  'Running, 10 km, 170 BPM',
  'Cooking with friends, Spanish'
];

export const FAMILIARITY_OPTIONS: { value: Familiarity; label: string }[] = [
  { value: 'KNOWN', label: 'Familiar' },
  { value: 'MIX', label: 'Mix' },
  { value: 'NEW', label: 'Discover new' }
];

export const LENGTHS = [10, 20, 30, 40];
/** Tracks added per "More suggestions" click */
export const MORE_COUNT = 10;
export const MAX_PROMPT_LENGTH = 500;

/** What is running right now; null = idle */
type Busy = 'generate' | 'refine' | 'more' | 'save' | null;

/**
 * Status texts while suggestions load, shown from {@code at} ms on. The backend answers in one go,
 * so they follow its usual timing: Spotify history (~1 s), Gemini (~5-10 s), Spotify search (~2 s).
 * After 20 s Gemini is most likely overloaded and the backend is retrying.
 */
export const LOADING_STEPS: { at: number; text: string }[] = [
  {at: 0, text: 'Reading your request…'},
  {at: 1500, text: 'Picking songs that match the vibe…'},
  {at: 6000, text: 'Checking tempo, mood and flow…'},
  {at: 10000, text: 'Got the songs, finding them on Spotify…'},
  {at: 14000, text: 'Putting everything in order…'},
  // the backend skips a model after 25 s and asks the next one
  {at: 20000, text: 'The AI is busy right now, asking another model…'},
  {at: 40000, text: 'Still on it, almost there…'}
];
/** Same idea, shorter, for the "More suggestions" button */
export const MORE_STEPS: { at: number; text: string }[] = [
  {at: 0, text: 'Picking more songs…'},
  {at: 10000, text: 'Finding them on Spotify…'},
  {at: 20000, text: 'AI is busy, trying another model…'}
];

function stepText(steps: { at: number; text: string }[], elapsed: number): string {
  return [...steps].reverse().find(step => elapsed >= step.at)!.text;
}

@Component({
  selector: 'app-playlist-prompt',
  standalone: true,
  imports: [NgIf, NgFor, FormsModule, MiniPlayerComponent],
  templateUrl: './playlist-prompt.component.html',
  styleUrl: './playlist-prompt.component.scss'
})
export class PlaylistPromptComponent {

  @ViewChild(MiniPlayerComponent, { static: true }) player!: MiniPlayerComponent;
  @ViewChild('trackList') trackList?: ElementRef<HTMLElement>;

  private readonly destroyRef = inject(DestroyRef);
  private request?: Subscription;

  readonly ideas = IDEAS;
  readonly familiarityOptions = FAMILIARITY_OPTIONS;
  readonly lengths = LENGTHS;
  readonly colors = COVER_COLORS;
  readonly maxPromptLength = MAX_PROMPT_LENGTH;
  readonly bars = [0, 1, 2, 3, 4];

  // Form
  prompt = '';
  useTaste = signal(true);
  familiarity = signal<Familiarity>('MIX');
  count = signal(20);
  refineText = '';

  // Playlist draft
  /** prompt the current playlist was made from */
  usedPrompt = signal('');
  refinements = signal<string[]>([]);
  name = signal('');
  detected = signal<Suggestions['detected']>([]);
  tracks = signal<SuggestedTrack[]>([]);
  removed = signal<TrackHint[]>([]);
  saved = signal<SavedPlaylist | null>(null);
  /** playlist in Spotify this draft belongs to: edits are saved to it; null = not created yet */
  playlistId = signal<string | null>(null);

  busy = signal<Busy>(null);
  error = signal<ProfileError | null>(null);
  /** ms since the running request started */
  elapsed = signal(0);
  private ticker?: Subscription;

  /** the refinement being applied right now */
  private pendingRefinement = signal('');

  /** e.g. "Picking songs that match the vibe…"; a refinement starts with what is applied */
  loadingText = computed(() => {
    const t = this.elapsed();
    return this.busy() === 'refine' && t < 1500
      ? `Applying “${this.pendingRefinement()}”…`
      : stepText(LOADING_STEPS, t);
  });
  moreText = computed(() => stepText(MORE_STEPS, this.elapsed()));
  /** Never quite reaches 100 %: we don't know how long the AI takes. */
  progress = computed(() => 95 * (1 - Math.exp(-this.elapsed() / 9000)));

  // Player
  activeId: string | null = null;
  isPlaying = false;

  hasPlaylist = computed(() => this.usedPrompt() !== '');
  covers = computed(() => {
    const images = this.tracks().map(t => t.imageUrl);
    return [0, 1, 2, 3].map(i => images[i] ?? null);
  });
  minutes = computed(() => Math.round(this.tracks().reduce((sum, t) => sum + (t.durationMs ?? 0), 0) / 60000));

  constructor(private playlistService: PlaylistPromptService, route: ActivatedRoute) {
    this.destroyRef.onDestroy(() => {
      this.request?.unsubscribe();
      this.ticker?.unsubscribe();
    });
    // from the prompt box on the home page
    const prompt = route.snapshot.queryParamMap.get('prompt');
    if (prompt?.trim()) {
      this.prompt = prompt.trim().slice(0, MAX_PROMPT_LENGTH);
      this.generate();
    }
  }

  trackById(_: number, track: SuggestedTrack) {
    return track.id;
  }

  useIdea(idea: string) {
    this.prompt = idea;
  }

  /** New playlist from the prompt (forgets refinements and removed tracks). */
  generate() {
    const prompt = this.prompt.trim();
    if (!prompt || this.busy()) return;
    this.run('generate', this.suggest(prompt, [], this.count(), [], []), result => {
      this.usedPrompt.set(prompt);
      this.playlistId.set(null);
      this.refinements.set([]);
      this.removed.set([]);
      this.apply(result, result.tracks);
    });
  }

  /** Same playlist with an adjustment ("darker", "more vocals"): the list is replaced. */
  refine() {
    const text = this.refineText.trim();
    if (!text || !this.hasPlaylist() || this.busy()) return;
    const refinements = [...this.refinements(), text];
    const count = Math.max(this.tracks().length, 5);
    this.pendingRefinement.set(text);
    this.run('refine', this.suggest(this.usedPrompt(), refinements, count, [], this.removed()), result => {
      this.refinements.set(refinements);
      this.refineText = '';
      this.apply(result, result.tracks);
    });
  }

  /** Appends more tracks in the same style. */
  more() {
    if (!this.hasPlaylist() || this.busy()) return;
    const current = this.tracks().map(hint);
    this.run('more', this.suggest(this.usedPrompt(), this.refinements(), MORE_COUNT, current, this.removed()),
      result => {
        const ids = new Set(this.tracks().map(t => t.id));
        this.tracks.update(tracks => [...tracks, ...result.tracks.filter(t => !ids.has(t.id))]);
        this.saved.set(null);
        // show the first new track
        setTimeout(() => this.trackList?.nativeElement.scrollBy({ top: 240, behavior: 'smooth' }));
      });
  }

  remove(track: SuggestedTrack) {
    this.tracks.update(tracks => tracks.filter(t => t.id !== track.id));
    this.removed.update(removed => [...removed, hint(track)]);
    this.saved.set(null);
    if (track.id === this.activeId) {
      this.player.close();
    }
  }

  /** Click on the cover: play, or pause / resume the playing track. */
  play(track: SuggestedTrack) {
    if (track.id === this.activeId) {
      this.player.toggle();
      return;
    }
    this.activeId = track.id;
    this.player.play(track.uri);
  }

  save() {
    if (!this.tracks().length || this.busy()) return;
    const name = this.name().trim() || 'My playlist';
    this.run('save', this.playlistService.save(name, this.usedPrompt(), this.tracks().map(t => t.uri), this.playlistId()),
      saved => {
        this.saved.set(saved);
        this.playlistId.set(saved.id);
      });
  }

  renamed(value: string) {
    this.name.set(value);
    this.saved.set(null);
  }

  private suggest(prompt: string, refinements: string[], count: number, current: TrackHint[], removed: TrackHint[]) {
    return this.playlistService.suggest({
      prompt, refinements, count, current, removed,
      useTaste: this.useTaste(),
      familiarity: this.familiarity()
    });
  }

  private apply(result: Suggestions, tracks: SuggestedTrack[]) {
    this.name.set(result.name);
    this.detected.set(result.detected);
    this.tracks.set(tracks);
    this.saved.set(null);
    this.trackList?.nativeElement.scrollTo({ top: 0 });
  }

  private run<T>(kind: Busy, request: Observable<T>, done: (result: T) => void) {
    this.busy.set(kind);
    this.error.set(null);
    this.startTicker();
    this.request?.unsubscribe();
    const start = performance.now();
    this.request = request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        logTimings(kind, performance.now() - start, result);
        this.idle();
        done(result);
      },
      error: (error: unknown) => {
        console.error(`[playlist] ${kind} failed after ${Math.round(performance.now() - start)} ms`, error);
        this.idle();
        // created without tracks: the next try fills this playlist instead of creating another one
        if (error instanceof HttpErrorResponse && error.error?.code === 'PLAYLIST_INCOMPLETE') {
          this.playlistId.set(error.error.playlistId);
        }
        this.error.set(playlistErrorFor(error, kind));
      }
    });
  }

  private startTicker() {
    this.ticker?.unsubscribe();
    this.elapsed.set(0);
    const start = Date.now();
    this.ticker = interval(400).subscribe(() => this.elapsed.set(Date.now() - start));
  }

  private idle() {
    this.ticker?.unsubscribe();
    this.busy.set(null);
  }
}

/**
 * Debug output: where the time of a request went. "network + rest" is the browser's total minus the
 * backend's total (transfer, JSON, waiting for a free connection).
 */
function logTimings(kind: Busy, browserMs: number, result: unknown) {
  const t = (result as Suggestions | null)?.timings;
  if (!t) {
    console.info(`[playlist] ${kind} took ${Math.round(browserMs)} ms`);
    return;
  }
  console.groupCollapsed(`[playlist] ${kind} took ${Math.round(browserMs)} ms ` +
    `(AI ${t.model} ${t.geminiMs} ms, Spotify search ${t.searchMs} ms)`);
  console.table({
    'Spotify history (taste)': {ms: t.tasteMs},
    'Gemini (incl. retries)': {ms: t.geminiMs},
    'Spotify search': {ms: t.searchMs},
    'backend total': {ms: t.totalMs},
    'network + rest': {ms: Math.max(0, Math.round(browserMs) - t.totalMs)}
  });
  console.info(`AI suggested ${t.suggestedByAi} songs, ${t.foundOnSpotify} found on Spotify`);
  console.info(`Answered by ${t.model}. If it isn't the configured playlist model, that one was busy ` +
    'and the backend switched to a fallback model (see backend log).');
  console.groupEnd();
}

function hint(track: SuggestedTrack): TrackHint {
  return { name: track.name, artist: track.artist };
}

/** User-facing explanation; Gemini problems ({code}) are explained like on the music profile page. */
export function playlistErrorFor(error: unknown, kind: Busy): ProfileError {
  const status = error instanceof HttpErrorResponse ? error.status : -1;
  if (error instanceof HttpErrorResponse && error.error?.code === 'PLAYLIST_INCOMPLETE') {
    return {
      title: 'Songs couldn\'t be added',
      text: 'The playlist was created in Spotify, but the songs are missing. Save again to add them to the same playlist.'
    };
  }
  if (error instanceof HttpErrorResponse && error.error?.code) {
    return errorFor(error);
  }
  if (kind === 'save' && status === 403) {
    return {
      title: 'Spotify didn\'t allow it',
      text: 'moodify may not create playlists for you yet. Log out and log in again to give it permission.'
    };
  }
  switch (status) {
    case 400:
      return { title: 'Check your description', text: 'Please describe the playlist in up to 500 characters.' };
    case 502:
      if (kind === 'save') break;
      return {
        title: 'No fitting songs found',
        text: 'The suggested songs couldn\'t be found on Spotify. Try describing it a bit differently.'
      };
    case 429:
      return { title: 'Too many requests', text: 'Spotify needs a short break. Please try again in a minute.' };
    case 0:
      return { title: 'Server not reachable', text: 'The connection to the server failed. Check your internet connection.' };
    default:
      return kind === 'save'
        ? { title: 'Saving failed', text: 'The playlist couldn\'t be created in Spotify. Please try again.' }
        : { title: 'Something went wrong', text: 'No suggestions this time. Please try again.' };
  }
  return { title: 'Saving failed', text: 'Spotify couldn\'t be reached. Please try again.' };
}
