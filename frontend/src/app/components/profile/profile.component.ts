import {Component} from '@angular/core';
import {AsyncPipe, NgForOf, NgIf} from '@angular/common';
import {RouterLink} from '@angular/router';
import {catchError, map, Observable, of} from 'rxjs';
import {SpotifyService} from '../../services/spotify/spotify.service';
import {Playlist} from '../../dtos/Playlist';
import {COVER_COLORS, imageUrl} from '../../utils/spotify';

/** Playlists made on the "Playlist per Prompt" page; null = couldn't be loaded. Wrapped so the async pipe can tell
 * "failed" from "still loading". */
interface CreatedPlaylists {
  playlists: Playlist[] | null;
}

@Component({
  selector: 'app-profile',
  imports: [NgIf, NgForOf, AsyncPipe, RouterLink],
  templateUrl: './profile.component.html',
  standalone: true,
  styleUrl: './profile.component.scss'
})
export class ProfileComponent {

  static readonly SHOWN_PLAYLISTS = 5;

  readonly profile$;
  readonly createdPlaylists$: Observable<CreatedPlaylists>;
  readonly imageUrl = imageUrl;
  readonly colors = COVER_COLORS;

  constructor(spotifyService: SpotifyService) {
    this.profile$ = spotifyService.profile$;
    // Spotify lists the newest playlists first; 50 is its maximum per page
    this.createdPlaylists$ = spotifyService.getPlaylists(50).pipe(
      map(page => ({
        playlists: (page.items ?? []).filter(isMadeWithMoodify).slice(0, ProfileComponent.SHOWN_PLAYLISTS)
      })),
      catchError(() => of({playlists: null}))
    );
  }
}

/** Saved playlists get the description "Made with moodify…" (see PlaylistPromptService.save). */
export function isMadeWithMoodify(playlist: Playlist | null): playlist is Playlist {
  return !!playlist?.description?.startsWith('Made with moodify');
}
