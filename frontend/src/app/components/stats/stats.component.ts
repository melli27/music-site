import {Component, computed, OnInit, signal, ViewChild} from '@angular/core';
import {NgClass, NgFor, NgIf} from '@angular/common';
import {StatsService} from '../../services/spotify/stats/stats.service';
import {MiniPlayerComponent} from '../mini-player/mini-player.component';
import {Artist} from '../../dtos/Artist';
import {Track} from '../../dtos/Track';
import {TopItems} from '../../dtos/TopItems';
import {TimeRange} from '../../dtos/TimeRange';
import {MOOD_BY_RANGE} from '../../mocks/mood.mock';
import {COVER_COLORS, imageUrl} from '../../utils/spotify';

@Component({
  selector: 'app-stats',
  standalone: true,
  imports: [NgIf, NgFor, NgClass, MiniPlayerComponent],
  templateUrl: './stats.component.html',
  styleUrl: './stats.component.scss'
})
export class StatsComponent implements OnInit {

  @ViewChild(MiniPlayerComponent, {static: true}) player!: MiniPlayerComponent;

  private static readonly ARTIST_COUNT = 20; // more artists -> better genre distribution
  private static readonly TRACK_COUNT = 5;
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

  currentRange = computed(() => this.ranges.find(r => r.value === this.range())!);
  topFive = computed(() => this.artists().slice(0, 5));
  mood = computed(() => MOOD_BY_RANGE[this.range()]); // TODO replace with analysis of the top tracks

  /** Genre share among the top artists, width relative to the biggest genre. */
  genres = computed(() => {
    const counts = new Map<string, number>();
    for (const artist of this.artists()) {
      for (const genre of new Set(artist.genres ?? [])) {
        counts.set(genre, (counts.get(genre) ?? 0) + 1);
      }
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

  constructor(private statsService: StatsService) {
  }

  ngOnInit() {
    this.load();
  }

  setRange(range: TimeRange) {
    if (range === this.range()) return;
    this.range.set(range);
    this.load();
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

  private load() {
    const range = this.range();
    this.statsService.getTopArtists(StatsComponent.ARTIST_COUNT, 0, range).subscribe({
      next: (data) => this.artists.set((data as TopItems<Artist>)?.items ?? []),
      error: (error) => console.error(error)
    });
    this.statsService.getTopTracks(StatsComponent.TRACK_COUNT, 0, range).subscribe({
      next: (data) => this.tracks.set((data as TopItems<Track>)?.items ?? []),
      error: (error) => console.error(error)
    });
  }
}
