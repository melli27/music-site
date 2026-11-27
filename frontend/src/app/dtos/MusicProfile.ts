/** AI-written listener profile plus the data it was built from. */
export interface MusicProfile {
  title: string;
  paragraphs: string[];
  tags: string[];
  /** first few top artists (avatars) */
  topArtists: { name: string; imageUrl: string | null }[];
  /** number of top artists the profile is based on */
  artistCount: number;
  topGenres: string[];
  signatureTrack: { name: string; artist: string; imageUrl: string | null } | null;
  /** ISO timestamp */
  createdAt: string;
}
