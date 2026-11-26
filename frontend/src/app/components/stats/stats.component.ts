import {Component, computed, OnInit, signal, WritableSignal} from '@angular/core';
import {StatsService} from '../../services/spotify/stats/stats.service';
import {Artist} from '../../dtos/Artist';
import {TopItems} from '../../dtos/TopItems';
import {TimeRange} from '../../dtos/TimeRange';
import {NgFor, NgIf} from '@angular/common';
import {Track} from '../../dtos/Track';

export interface GenreCount {
  genre: string;
  count: number;
}

@Component({
  selector: 'app-stats',
  imports: [
    NgIf,
    NgFor
  ],
  templateUrl: './stats.component.html',
  standalone: true,
  styleUrl: './stats.component.scss'
})
export class StatsComponent implements OnInit {

  readonly PAGE_SIZE = 5;
  readonly MAX_ITEMS = 10;

  private topArtists = signal<Artist[]>([]);
  private topTracks = signal<Track[]>([]);
  artistPage = signal(0);
  trackPage = signal(0);

  /** Only the 5 entries of the current page; recomputed only when items or page change. */
  visibleArtists = computed(() => this.pageOf(this.topArtists(), this.artistPage()));
  visibleTracks = computed(() => this.pageOf(this.topTracks(), this.trackPage()));
  artistPageCount = computed(() => Math.ceil(this.topArtists().length / this.PAGE_SIZE));
  trackPageCount = computed(() => Math.ceil(this.topTracks().length / this.PAGE_SIZE));

  /** Genres joined once per artist instead of on every render. */
  artistGenres = computed(() => new Map(this.topArtists().map(a => [a.id, (a.genres ?? []).join(', ')])));

  topArtist = "";

  sortedGenres: GenreCount[] = [];
  /** Genres shown in the bar chart, width in % of GENRE_ARTIST_COUNT. */
  genreBars: (GenreCount & {width: number})[] = [];

  readonly GENRE_ARTIST_COUNT = 5;
  private static readonly MAX_GENRES_IN_CHART = 8;

  protected readonly TimeRange = TimeRange;


  constructor(private statsService: StatsService) {
  }

  ngOnInit() {
    this.getTopArtists(TimeRange.MEDIUM_TERM);
    this.getTopTracks(TimeRange.MEDIUM_TERM);
    this.getTopGenres();
  }

  /**
   * Counts the genres of the top 5 artists (long_term) and builds the bar chart.
   */
  getTopGenres() {
    this.statsService.getTopArtists(this.GENRE_ARTIST_COUNT, 0, TimeRange.LONG_TERM).subscribe({
      next: (artists) => {
        const items = (artists as TopItems<Artist>)?.items ?? [];
        const counts = new Map<string, number>();
        for (const artist of items) {
          // Set: count each genre at most once per artist
          for (const genre of new Set(artist.genres ?? [])) {
            counts.set(genre, (counts.get(genre) ?? 0) + 1);
          }
        }
        this.sortedGenres = [...counts.entries()]
          .map(([genre, count]) => ({genre, count}))
          .sort((a, b) => b.count - a.count || a.genre.localeCompare(b.genre));
        this.genreBars = this.sortedGenres
          .slice(0, StatsComponent.MAX_GENRES_IN_CHART)
          .map(g => ({...g, width: g.count / this.GENRE_ARTIST_COUNT * 100}));
      },
      error: (error) => {
        console.log(error);
      }
    });
  }

  getTopTracks(time: TimeRange) {
    this.statsService.getTopTracks(this.MAX_ITEMS, 0, time).subscribe({
      next: (tracks) => {
        this.topTracks.set((tracks as TopItems<Track>)?.items ?? []);
        this.trackPage.set(0);
      },
      error: (error) => {
        console.log(error);
      }
    });
  }

  getTopArtists(time: TimeRange) {
    this.statsService.getTopArtists(this.MAX_ITEMS, 0, time).subscribe({
      next: (artists) => {
        const items = (artists as TopItems<Artist>)?.items ?? [];
        this.topArtists.set(items);
        this.artistPage.set(0);
        this.topArtist = items[0]?.name ?? "";
      },
      error: (error) => {
        console.log(error);
      }
    });
  }

  changePage(page: WritableSignal<number>, pageCount: number, delta: number) {
    page.update(p => Math.min(Math.max(p + delta, 0), pageCount - 1));
  }

  private pageOf<T>(items: T[], page: number): T[] {
    const start = page * this.PAGE_SIZE;
    return items.slice(start, start + this.PAGE_SIZE);
  }
}