import {FreqblogTrack} from './FreqblogTrack';

/** One item for POST /freqblog/bulk. Needs `track` or `isrc` (ISRC is exact and tried first). */
export interface BulkLookupItem {
  track?: string;
  artist?: string;
  isrc?: string;
}

export interface BulkTrackResult {
  track: string | null;
  artist: string | null;
  isrc: string | null;
  found: boolean;
  result: FreqblogTrack | null;
  /** queued | processing | deferred -> retry later; unavailable -> give up for retry_after_days */
  backfill_status: string | null;
  terminal: boolean | null;
  reason: string | null;
  retry_after_days: number | null;
}

/** One genre of the looked-up tracks. */
export interface GenreShare {
  name: string;
  percent: number;
}

export interface BulkLookupResponse {
  results: BulkTrackResult[]; // same order as the request items
  /** genres of the found tracks, most common first (calculated by the backend) */
  top_genres: GenreShare[];
  found: number;
  not_found: number;
  requests_used: number;
  skipped: number;
  hint: string | null;
}
