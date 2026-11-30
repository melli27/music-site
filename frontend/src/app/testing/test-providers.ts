import {provideHttpClient, withInterceptors} from '@angular/common/http';
import {provideHttpClientTesting} from '@angular/common/http/testing';
import {provideRouter} from '@angular/router';
import {apiInterceptor} from '../services/api.interceptor';
import {FreqblogTrack} from '../dtos/FreqblogTrack';
import {Track} from '../dtos/Track';
import {BulkLookupResponse, GenreShare} from '../dtos/FreqblogBulk';

/** HttpClient with the real interceptor, backed by HttpTestingController, plus an empty router. */
export const TEST_PROVIDERS = [
  provideHttpClient(withInterceptors([apiInterceptor])),
  provideHttpClientTesting(),
  provideRouter([])
];

export function track(id: string, overrides: Partial<Track> = {}): Track {
  return {
    id, name: `Song ${id}`, uri: `spotify:track:${id}`,
    artists: [{name: 'Artist'} as Track['artists'][number]],
    external_ids: {isrc: `ISRC${id}`, ean: null, upc: null},
    album: {images: []} as unknown as Track['album'],
    ...overrides
  } as Track;
}

export function features(values: Partial<FreqblogTrack>): FreqblogTrack {
  return {energy: 0.5, valence: 0.5, danceability: 0.5, acousticness: 0.5, ...values} as FreqblogTrack;
}

export function bulkResponse(results: (FreqblogTrack | null)[], topGenres: GenreShare[] = []): BulkLookupResponse {
  return {
    results: results.map(r => ({
      track: null, artist: null, isrc: null, found: !!r, result: r,
      backfill_status: null, terminal: null, reason: null, retry_after_days: null
    })),
    top_genres: topGenres,
    found: results.filter(r => r).length,
    not_found: results.filter(r => !r).length,
    requests_used: 0, skipped: 0, hint: null
  };
}
