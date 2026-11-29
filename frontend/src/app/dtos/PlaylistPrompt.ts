export type Familiarity = 'KNOWN' | 'MIX' | 'NEW';

export interface TrackHint {
  name: string;
  artist: string;
}

export interface SuggestionRequest {
  prompt: string;
  refinements: string[];
  useTaste: boolean;
  familiarity: Familiarity;
  count: number;
  /** tracks in the playlist: not repeated, style is continued */
  current: TrackHint[];
  /** tracks the user removed: never suggested again */
  removed: TrackHint[];
}

export interface SuggestedTrack {
  id: string;
  uri: string;
  name: string;
  artist: string;
  imageUrl: string | null;
  durationMs: number | null;
  /** the user already listens to it */
  known: boolean;
}

export interface Suggestions {
  name: string;
  detected: { label: string; value: string }[];
  tracks: SuggestedTrack[];
  /** how long each backend step took (for debugging) */
  timings?: SuggestionTimings;
}

export interface SuggestionTimings {
  /** loading top tracks / artists / recently played from Spotify */
  tasteMs: number;
  /** Gemini call including retries while it is overloaded */
  geminiMs: number;
  /** looking up all suggested songs on Spotify */
  searchMs: number;
  totalMs: number;
  /** Gemini model that answered (a fallback model when the first one was busy) */
  model: string;
  suggestedByAi: number;
  foundOnSpotify: number;
}

export interface SavedPlaylist {
  id: string;
  url: string;
}
