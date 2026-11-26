import {Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {Observable} from 'rxjs';
import {API_URL} from '../../config';
import {BulkLookupItem, BulkLookupResponse} from '../../dtos/FreqblogBulk';
import {Track} from '../../dtos/Track';

/** Audio features from FreqBlog, via the backend (which caches them in the database). */
@Injectable({
  providedIn: 'root'
})
export class FreqblogService {

  constructor(private http: HttpClient) {
  }

  /** Up to 200 items; the backend splits them into FreqBlog calls of 50. */
  bulkLookup(items: BulkLookupItem[]): Observable<BulkLookupResponse> {
    return this.http.post<BulkLookupResponse>(`${API_URL}/freqblog/bulk`, items);
  }

  /** Looks up Spotify tracks (ISRC first, name + artist as fallback). */
  bulkLookupSpotifyTracks(tracks: Track[]): Observable<BulkLookupResponse> {
    return this.bulkLookup(tracks.map(t => ({
      track: t.name,
      artist: t.artists?.[0]?.name,
      isrc: t.external_ids?.isrc || undefined
    })));
  }
}
