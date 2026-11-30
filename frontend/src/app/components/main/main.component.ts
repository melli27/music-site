import {Component, inject, OnInit} from '@angular/core';
import {CommonModule} from '@angular/common';
import {Router, RouterLink} from '@angular/router';
import {catchError, forkJoin, map, Observable, of, ReplaySubject, shareReplay, switchMap, tap} from 'rxjs';
import {PlayerService} from '../../services/player/player.service';
import {SpotifyService} from '../../services/spotify/spotify.service';
import {FreqblogService} from '../../services/freqblog/freqblog.service';
import {PlayHistoryItem} from '../../dtos/BaseDtos';
import {Track} from '../../dtos/Track';
import {TimeRange} from '../../dtos/TimeRange';
import {ComparedMood, compareMood, Mood, moodFromFeatures, readCachedBaseline, writeCachedBaseline} from '../../utils/mood';
import {ANALYSED_TRACKS, COVER_COLORS, imageUrl} from '../../utils/spotify';

interface QuickStat {
  label: string;
  value: string;
  image: string | null;
  round?: boolean;
}

/** Home page for logged in users. */
@Component({
  selector: 'app-main',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './main.component.html',
  styleUrl: './main.component.scss'
})
export class MainComponent implements OnInit {

  readonly player = inject(PlayerService);

  static readonly RECENT_COUNT = 10;
  static readonly BASELINE_COUNT = 50; // Spotify maximum

  readonly recentCount = MainComponent.RECENT_COUNT;
  readonly colors = COVER_COLORS;
  readonly imageUrl = imageUrl;

  mood: ComparedMood | null = null;
  moodLoading = true;
  moodError = false;

  /** emits once both mood lookups are done, successful or not */
  private readonly moodSettled$ = new ReplaySubject<void>(1);

  userName = '';
  avatarUrl: string | null = null;

  /** Clicked card: a song can be in the list several times, only one of its cards is highlighted. */
  private clickedIndex: number | null = null;
  recentTracks: PlayHistoryItem[] = [];
  recentLoading = true;
  recentError = false;

  quick: QuickStat[] = [
    {label: 'Top artist', value: '–', image: null, round: true},
    {label: 'Top track', value: '–', image: null},
    {label: 'Top genre', value: '–', image: null}
  ];

  constructor(private spotifyService: SpotifyService,
              private freqblogService: FreqblogService,
              private router: Router) {}

  /** Opens the playlist page, which starts generating right away when a prompt is given. */
  openPlaylist(prompt: string) {
    const text = prompt.trim();
    this.router.navigate(['/playlist'], text ? {queryParams: {prompt: text}} : {});
  }

  ngOnInit() {
    this.getUserProfile();
    this.getRecentTracksAndMood();
    this.getMonthStats();
  }

  playTrack(item: PlayHistoryItem, index: number) {
    if (this.isActive(index)) {
      this.player.play(item.track); // same card clicked again -> pause / resume
      return;
    }
    this.clickedIndex = index;
    this.player.start(item.track);
  }

  /** The card of the loaded track: the clicked one, or the first one if it was started on another page. */
  isActive(index: number): boolean {
    const id = this.player.activeId();
    if (id === null) return false;
    const matches = (i: number) => this.recentTracks[i]?.track?.id === id;
    return this.clickedIndex !== null && matches(this.clickedIndex)
      ? index === this.clickedIndex
      : index === this.recentTracks.findIndex((_, i) => matches(i));
  }

  artistNames(item: PlayHistoryItem): string {
    return (item.track?.artists ?? []).map(a => a.name).join(', ');
  }

  timeAgo(playedAt: string | null | undefined, now = Date.now()): string {
    if (!playedAt) return '';
    const minutes = Math.floor((now - new Date(playedAt).getTime()) / 60000);
    if (minutes < 1) return 'just now';
    if (minutes < 60) return `${minutes} min ago`;
    const hours = Math.floor(minutes / 60);
    if (hours < 24) return `${hours} hr ago`;
    return `${Math.floor(hours / 24)} d ago`;
  }

  private getUserProfile() {
    this.spotifyService.profile$.subscribe({
      next: (user) => {
        this.userName = user.display_name ?? '';
        this.avatarUrl = imageUrl(user.images, 84);
      },
      error: (error) => console.error(error)
    });
  }

  private getRecentTracksAndMood() {
    // Shared so the list and the mood analysis use the same single request
    const recent$ = this.spotifyService.getRecentTracks(MainComponent.RECENT_COUNT).pipe(
      map(data => data.items ?? []),
      shareReplay(1)
    );
    recent$.subscribe({
      next: (items) => {
        this.recentTracks = items;
        this.recentLoading = false;
      },
      error: (error) => {
        console.error(error);
        this.recentError = true;
        this.recentLoading = false;
      }
    });
    this.getMood(recent$.pipe(map(items => items.map(i => i.track).filter(t => !!t))));
  }

  /**
   * Mood of the last played tracks compared with the ~6-month average (Spotify's medium_term
   * top tracks). Both load in parallel: the recent mood shows as soon as it's ready, the
   * comparison is added when the average arrives.
   */
  private getMood(recent$: Observable<Track[]>) {
    let recentMood: Mood | null = null;
    let baselineMood: Mood | null = null;
    const update = () => this.mood = recentMood ? compareMood(recentMood, baselineMood) : null;

    const recentDone$ = recent$.pipe(
      switchMap(tracks => tracks.length ? this.moodOf(tracks) : of(null)),
      catchError(error => {
        console.error(error);
        this.moodError = true;
        return of(null);
      }),
      tap(mood => {
        recentMood = mood;
        update();
        this.moodLoading = false;
      })
    );
    const baselineDone$ = this.getBaselineMood().pipe(tap(mood => {
      baselineMood = mood;
      update();
    }));
    forkJoin([recentDone$, baselineDone$]).subscribe(() => {
      this.moodSettled$.next();
      this.moodSettled$.complete();
    });
  }

  /** 6-month average mood; cached in the browser for a day because it changes slowly. */
  private getBaselineMood(): Observable<Mood | null> {
    const cached = readCachedBaseline();
    if (cached) return of(cached);

    return this.spotifyService.getTopTracks(MainComponent.BASELINE_COUNT, 0, TimeRange.MEDIUM_TERM).pipe(
      map(data => data.items ?? []),
      switchMap(tracks => tracks.length ? this.moodOf(tracks) : of(null)),
      tap(mood => mood && writeCachedBaseline(mood)),
      catchError(error => {
        console.error(error);
        return of(null); // mood still works without a comparison
      })
    );
  }

  private moodOf(tracks: Track[]): Observable<Mood | null> {
    return this.freqblogService.bulkLookupSpotifyTracks(tracks).pipe(
      map(response => moodFromFeatures(response.results
        .filter(r => r.found && r.result)
        .map(r => r.result!)))
    );
  }

  /** Top artist, track and genre of the last 4 weeks. */
  private getMonthStats() {
    this.spotifyService.getTopArtists(1, 0, TimeRange.SHORT_TERM).subscribe({
      next: (data) => {
        const artists = data.items ?? [];
        if (artists[0]) {
          this.quick[0] = {...this.quick[0], value: artists[0].name, image: imageUrl(artists[0].images, 56)};
        }
      },
      error: (error) => console.error(error)
    });
    this.spotifyService.getTopTracks(ANALYSED_TRACKS, 0, TimeRange.SHORT_TERM).pipe(
      tap(data => this.showTopTrack(data.items?.[0])),
      // after the mood lookups: in parallel, tracks that are in both would cost FreqBlog quota twice
      switchMap(data => this.moodSettled$.pipe(map(() => data.items ?? []))),
      switchMap(tracks => tracks.length ? this.freqblogService.bulkLookupSpotifyTracks(tracks) : of(null))
    ).subscribe({
      next: (response) => {
        const genre = response?.top_genres[0];
        if (genre) {
          this.quick[2] = {...this.quick[2], value: genre.name};
        }
      },
      error: (error) => console.error(error)
    });
  }

  private showTopTrack(track: Track | undefined) {
    if (track) {
      this.quick[1] = {...this.quick[1], value: track.name, image: imageUrl(track.album?.images, 56)};
    }
  }
}
