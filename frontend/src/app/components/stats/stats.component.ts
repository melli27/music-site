import {Component, computed, signal, ViewChild} from '@angular/core';
import {takeUntilDestroyed, toObservable} from '@angular/core/rxjs-interop';
import {catchError, of, switchMap, tap} from 'rxjs';
import {NgClass, NgFor, NgIf} from '@angular/common';
import {SpotifyService} from '../../services/spotify/spotify.service';
import {MiniPlayerComponent} from '../mini-player/mini-player.component';
import {Artist} from '../../dtos/Artist';
import {Track} from '../../dtos/Track';
import {TimeRange} from '../../dtos/TimeRange';
import {COVER_COLORS, imageUrl} from '../../utils/spotify';
import {FreqblogService} from '../../services/freqblog/freqblog.service';
import {FreqblogTrack} from '../../dtos/FreqblogTrack';
import {Mood, moodFromFeatures} from '../../utils/mood';

@Component({
  selector: 'app-stats',
  standalone: true,
  imports: [NgIf, NgFor, NgClass, MiniPlayerComponent],
  templateUrl: './stats.component.html',
  styleUrl: './stats.component.scss'
})
export class StatsComponent {

  @ViewChild(MiniPlayerComponent, {static: true}) player!: MiniPlayerComponent;

  private static readonly ARTIST_COUNT = 5;
  private static readonly TRACK_COUNT = 5;
  // tracks used for the mood and genre analysis; each new track costs 1 FreqBlog request (cached afterwards)
  private static readonly MOOD_TRACK_COUNT = 20;
  private static readonly GENRE_COUNT = 6;

  readonly colors = COVER_COLORS;
  readonly imageUrl = imageUrl;
  readonly ranges = [
    {value: TimeRange.SHORT_TERM, label: 'Last 4 weeks', text: 'Your listening over the last 4 weeks'},
    {value: TimeRange.MEDIUM_TERM, label: 'Last 6 months', text: 'Your listening over the last 6 months'},
    {value: TimeRange.LONG_TERM, label: 'All time', text: 'Your listening of all time'}
  ];

  /** One time range for the whole page. */
  range = signal(TimeRange.SHORT_TERM);
  artists = signal<Artist[]>([]);
  tracks = signal<Track[]>([]);
  features = signal<FreqblogTrack[]>([]);
  moodLoading = signal(false);
  artistsError = signal(false);
  tracksError = signal(false);
  /** tracks loaded, but their audio features didn't */
  featuresError = signal(false);
  failed = computed(() => this.artistsError() || this.tracksError() || this.featuresError());
  analysisFailed = computed(() => this.tracksError() || this.featuresError());
  private attempt = signal(0);

  currentRange = computed(() => this.ranges.find(r => r.value === this.range())!);
  topFive = computed(() => this.artists().slice(0, 5));
  topTracks = computed(() => this.tracks().slice(0, StatsComponent.TRACK_COUNT));
  mood = computed<Mood | null>(() => moodFromFeatures(this.features()));

  /** Genre share among the top tracks (FreqBlog genre per track), width relative to the biggest genre. */
  genres = computed(() => {
    const counts = new Map<string, number>();
    for (const track of this.features()) {
      const genre = track.genre?.trim();
      if (!genre) continue;
      counts.set(genre, (counts.get(genre) ?? 0) + 1);
    }
    const total = [...counts.values()].reduce((a, b) => a + b, 0);
    const sorted = [...counts.entries()].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))
      .slice(0, StatsComponent.GENRE_COUNT);
    const max = sorted[0]?.[1] ?? 1;
    return sorted.map(([name, count]) => ({
      name,
      percent: Math.round(count / total * 100),
      width: count / max * 100
    }));
  });

  activeId: string | null = null;
  isPlaying = false;

  constructor(private spotifyService: SpotifyService, private freqblogService: FreqblogService) {
    // switchMap drops responses of a previous range, so fast switching can't mix up the data
    // (a new attempt loads the same range again)
    const range$ = toObservable(computed(() => ({range: this.range(), attempt: this.attempt()})));

    range$.pipe(
      tap(() => this.artistsError.set(false)),
      switchMap(({range}) => this.spotifyService.getTopArtists(StatsComponent.ARTIST_COUNT, 0, range).pipe(
        catchError(error => {
          console.error(error);
          this.artistsError.set(true);
          return of(null);
        }))),
      takeUntilDestroyed()
    ).subscribe(data => this.artists.set(data?.items ?? []));

    range$.pipe(
      tap(() => {
        this.features.set([]);
        this.tracksError.set(false);
        this.featuresError.set(false);
        this.moodLoading.set(true);
      }),
      // Top tracks, then their audio features from FreqBlog (one bulk call) for mood and genres
      switchMap(({range}) => this.spotifyService.getTopTracks(StatsComponent.MOOD_TRACK_COUNT, 0, range).pipe(
        tap(data => this.tracks.set(data.items ?? [])),
        switchMap(data => data.items?.length ? this.freqblogService.bulkLookupSpotifyTracks(data.items).pipe(
          catchError(error => {
            console.error(error);
            this.featuresError.set(true);
            return of(null);
          })) : of(null)),
        catchError(error => {
          console.error(error);
          this.tracks.set([]);
          this.tracksError.set(true);
          return of(null);
        }))),
      takeUntilDestroyed()
    ).subscribe(response => {
      this.features.set(response?.results.filter(r => r.found && r.result).map(r => r.result!) ?? []);
      this.moodLoading.set(false);
    });
  }

  setRange(range: TimeRange) {
    this.range.set(range);
  }

  retry() {
    this.attempt.update(n => n + 1);
  }

  playTrack(track: Track) {
    if (track.id === this.activeId) {
      this.player.toggle();
      return;
    }
    this.activeId = track.id;
    this.player.play(track.uri || `spotify:track:${track.id}`);
  }

  artistNames(track: Track): string {
    return (track.artists ?? []).map(a => a.name).join(', ');
  }
}
