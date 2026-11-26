import {Component, OnInit, ViewChild} from '@angular/core';
import {CommonModule} from '@angular/common';
import {RouterLink} from '@angular/router';
import {MiniPlayerComponent} from '../mini-player/mini-player.component';
import {SpotifyUser} from '../../dtos/SpotifyUser';
import {SpotifyService} from '../../services/spotify/spotify.service';
import {StatsService} from '../../services/spotify/stats/stats.service';
import {PlayHistoryItem} from '../../dtos/BaseDtos';
import {RecentTracks} from '../../dtos/RecentTracks';
import {TopItems} from '../../dtos/TopItems';
import {Artist} from '../../dtos/Artist';
import {Track} from '../../dtos/Track';
import {TimeRange} from '../../dtos/TimeRange';
import {RECENT_MOOD} from '../../mocks/mood.mock';
import {COVER_COLORS, imageUrl} from '../../utils/spotify';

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
  imports: [CommonModule, RouterLink, MiniPlayerComponent],
  templateUrl: './main.component.html',
  styleUrl: './main.component.scss'
})
export class MainComponent implements OnInit {

  @ViewChild(MiniPlayerComponent, {static: true}) player!: MiniPlayerComponent;

  readonly mood = RECENT_MOOD; // TODO replace with analysis of the last played tracks
  readonly colors = COVER_COLORS;
  readonly imageUrl = imageUrl;
  readonly lastLogin = new Date(); // TODO mock until the backend stores the last login

  userName = '';
  avatarUrl: string | null = null;

  // Index of the clicked card (not the URI), so duplicates of the same song aren't all highlighted
  activeIndex: number | null = null;
  isPlaying = false;
  recentTracks: PlayHistoryItem[] = [];
  recentLoading = true;
  recentError = false;

  quick: QuickStat[] = [
    {label: 'Top artist', value: '–', image: null, round: true},
    {label: 'Top track', value: '–', image: null},
    {label: 'Top genre', value: '–', image: null}
  ];

  constructor(private spotifyService: SpotifyService,
              private statsService: StatsService) {}

  ngOnInit() {
    this.getUserProfile();
    this.getRecentTracks();
    this.getMonthStats();
  }

  playTrack(item: PlayHistoryItem, index: number) {
    const track = item.track;
    const uri = track?.uri || (track?.id ? `spotify:track:${track.id}` : null);
    if (!uri) return;

    // Same card clicked again -> pause / resume
    if (index === this.activeIndex) {
      this.player.toggle();
      return;
    }
    this.activeIndex = index;
    this.player.play(uri);
  }

  onPlayerClosed() {
    this.activeIndex = null;
  }

  //TODO store profile in service to avoid multiple calls
  getUserProfile() {
    this.spotifyService.userProfile().subscribe({
      next: (data) => {
        const user = data as SpotifyUser;
        this.userName = user.display_name ?? '';
        this.avatarUrl = imageUrl(user.images, 84);
      },
      error: (error) => console.error(error)
    });
  }

  getRecentTracks() {
    this.statsService.getRecentTracks(10, 0, 0).subscribe({
      next: (data) => {
        this.recentTracks = (data as RecentTracks).items ?? [];
        this.recentLoading = false;
      },
      error: (error) => {
        console.error(error);
        this.recentError = true;
        this.recentLoading = false;
      }
    });
  }

  /** Top artist, track and genre of the last 4 weeks. */
  getMonthStats() {
    this.statsService.getTopArtists(5, 0, TimeRange.SHORT_TERM).subscribe({
      next: (data) => {
        const artists = (data as TopItems<Artist>)?.items ?? [];
        if (artists[0]) {
          this.quick[0] = {...this.quick[0], value: artists[0].name, image: imageUrl(artists[0].images, 56)};
        }
        const counts = new Map<string, number>();
        artists.flatMap(a => a.genres ?? []).forEach(g => counts.set(g, (counts.get(g) ?? 0) + 1));
        const topGenre = [...counts.entries()].sort((a, b) => b[1] - a[1])[0]?.[0];
        if (topGenre) {
          this.quick[2] = {...this.quick[2], value: topGenre};
        }
      },
      error: (error) => console.error(error)
    });
    this.statsService.getTopTracks(1, 0, TimeRange.SHORT_TERM).subscribe({
      next: (data) => {
        const track = (data as TopItems<Track>)?.items?.[0];
        if (track) {
          this.quick[1] = {...this.quick[1], value: track.name, image: imageUrl(track.album?.images, 56)};
        }
      },
      error: (error) => console.error(error)
    });
  }

  artistNames(item: PlayHistoryItem): string {
    return (item.track?.artists ?? []).map(a => a.name).join(', ');
  }

  timeAgo(playedAt: string | null | undefined): string {
    if (!playedAt) return '';
    const minutes = Math.floor((Date.now() - new Date(playedAt).getTime()) / 60000);
    if (minutes < 1) return 'just now';
    if (minutes < 60) return `${minutes} min ago`;
    const hours = Math.floor(minutes / 60);
    if (hours < 24) return `${hours} hr ago`;
    return `${Math.floor(hours / 24)} d ago`;
  }
}
