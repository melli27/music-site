export interface FreqblogTrack {
  // identity
  track_name: string;
  artist_name: string;
  album_name: string | null;
  itunes_track_id: string | null;
  isrc: string | null;
  mbid: string | null;

  // remix info
  is_remix: boolean | null;
  remixer: string | null;
  mix_name: string | null;
  remix_of_isrc: string | null;

  // release
  release_date: string | null;
  duration_ms: number | null;
  explicit: boolean | null;

  // tempo
  bpm: number | null;
  bpm_alt: number | null;
  bpm_confidence: number | null;
  bpm_snapped: number | null;

  // key
  key: string | null;           // e.g. "C-Major"
  key_confidence: number | null;
  mode: number | null;          // 1 = major, 0 = minor
  key_int: number | null;       // 0 = C, 1 = C#, ...
  camelot: string | null;       // e.g. "8B"
  open_key: string | null;      // e.g. "1d"

  // audio features (0..1 unless noted)
  energy: number | null;
  loudness_db: number | null;
  danceability: number | null;
  valence: number | null;
  speechiness: number | null;
  instrumentalness: number | null;
  liveness: number | null;
  acousticness: number | null;
  time_signature: number | null;

  // mood / genre
  mood: string | null;
  mood_vector: MoodVector | null;
  genre: string | null;
  extended: Extended | null;

  // low-level analysis
  onset_rate: number | null;
  dynamic_complexity: number | null;
  tuning_frequency: number | null;
  average_loudness: number | null;

  // meta
  feature_source: string | null;
  backfill_status: string | null;
  backfill_notification_id: string | null;
  preview_loudness: PreviewLoudness | null;
  chart_peak: number | null;
}

export interface MoodVector {
  happy: number;
  sad: number;
  aggressive: number;
  relaxed: number;
  party: number;
}

export interface Extended {
  gender: string | null;
  timbre: string | null;
  tonal_atonal: string | null;
}

export interface PreviewLoudness {
  integrated_lufs: number | null;
  measured_on: string | null;
}
