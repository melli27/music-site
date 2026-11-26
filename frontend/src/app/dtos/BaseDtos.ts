import {Track} from './Track';

export interface Image {
  url: string;
  height: number | null;
  width: number | null;
}

export interface ExternalIds {
  isrc: string | null;
  ean: string | null;
  upc: string | null;
}

export interface ExternalUrls {
  spotify: string;
}

export interface Followers {
  href: string | null;
  total: number;
}

export interface Cursors {
  after: string;
  before: string;
}

/** One entry of "recently played". */
export interface PlayHistoryItem {
  track: Track;
  /** ISO timestamp */
  played_at: string;
  /** Playlist / album the track was played from, null if none */
  context: Context | null;
}

export interface Context {
  type: string;
  href: string;
  external_urls: ExternalUrls;
  uri: string;
}
