import {Injectable} from '@angular/core';
import {HttpClient, HttpParams} from '@angular/common/http';
import {Observable, shareReplay} from 'rxjs';
import {API_URL} from '../../config';
import {SpotifyUser} from '../../dtos/SpotifyUser';
import {TopItems} from '../../dtos/TopItems';
import {Playlist} from '../../dtos/Playlist';
import {Artist} from '../../dtos/Artist';
import {Track} from '../../dtos/Track';
import {RecentTracks} from '../../dtos/RecentTracks';
import {TimeRange} from '../../dtos/TimeRange';

/** All Spotify data, via the backend. */
@Injectable({
  providedIn: 'root'
})
export class SpotifyService {

  /**
   * Profile of the logged-in user, loaded once and shared by all components.
   * Logout reloads the page, so it never outlives the session.
   */
  readonly profile$: Observable<SpotifyUser>;

  constructor(private http: HttpClient) {
    this.profile$ = this.http.get<SpotifyUser>(`${API_URL}/user-profile`).pipe(shareReplay(1));
  }

  getPlaylists(limit: number, offset = 0): Observable<TopItems<Playlist>> {
    return this.http.get<TopItems<Playlist>>(`${API_URL}/playlists`, {params: pageParams(limit, offset)});
  }

  getTopArtists(limit: number, offset: number, timeRange: TimeRange): Observable<TopItems<Artist>> {
    return this.http.get<TopItems<Artist>>(`${API_URL}/stats/top-artists`, {
      params: pageParams(limit, offset).set('timeRange', timeRange)
    });
  }

  getTopTracks(limit: number, offset: number, timeRange: TimeRange): Observable<TopItems<Track>> {
    return this.http.get<TopItems<Track>>(`${API_URL}/stats/top-tracks`, {
      params: pageParams(limit, offset).set('timeRange', timeRange)
    });
  }

  /** {@code after} / {@code before}: Unix timestamps in ms, 0 = not set. */
  getRecentTracks(limit: number, after = 0, before = 0): Observable<RecentTracks> {
    const params = new HttpParams()
      .set('limit', limit)
      .set('after', after)
      .set('before', before);
    return this.http.get<RecentTracks>(`${API_URL}/stats/recent-tracks`, {params});
  }
}

function pageParams(limit: number, offset: number): HttpParams {
  return new HttpParams().set('limit', limit).set('offset', offset);
}
