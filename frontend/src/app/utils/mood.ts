import {FreqblogTrack} from '../dtos/FreqblogTrack';

export interface MoodBar {
  label: string;
  /** 0..100 */
  value: number;
  color: string;
}

export interface Mood {
  label: string;
  bars: MoodBar[];
}

export const BARS: { label: string; color: string; value: (t: FreqblogTrack) => number | null }[] = [
  {label: 'Energy', color: '#FF9F43', value: t => t.energy},
  {label: 'Positivity', color: '#F5D547', value: t => t.valence},
  {label: 'Danceability', color: '#8C9AFF', value: t => t.danceability},
  {label: 'Acousticness', color: '#4FD1C5', value: t => t.acousticness}
];

/** Average (0..100) of a feature over all tracks that have it, null if none has it. */
function average(tracks: FreqblogTrack[], value: (t: FreqblogTrack) => number | null): number | null {
  const values = tracks.map(value).filter((v): v is number => v != null);
  if (values.length === 0) return null;
  return Math.round(values.reduce((a, b) => a + b, 0) / values.length * 100);
}

function label(energy: number, positivity: number, dance: number, acoustic: number): string {
  let base: string;
  if (energy >= 60) base = positivity >= 50 ? 'Energetic and upbeat' : 'Intense and dark';
  else base = positivity >= 50 ? 'Relaxed and positive' : 'Calm, slightly melancholic';

  if (dance >= 70) return `${base}, with a groove`;
  if (acoustic >= 50) return `${base}, mostly acoustic`;
  return base;
}

/** Builds the mood analysis from FreqBlog audio features, null if there is no usable data. */
export function moodFromFeatures(tracks: FreqblogTrack[]): Mood | null {
  const bars: MoodBar[] = [];
  for (const bar of BARS) {
    const value = average(tracks, bar.value);
    if (value == null) return null;
    bars.push({label: bar.label, color: bar.color, value});
  }
  return {label: label(bars[0].value, bars[1].value, bars[2].value, bars[3].value), bars};
}

/** Recent mood compared with a baseline (e.g. the 6-month average). */
export interface ComparedMood extends Mood {
  summary: string;
  /** 0..100, high = calm (low energy, acoustic) */
  index: number;
  /** conic-gradient for the ring, one segment per bar weighted by its value */
  ring: string;
}

/** Differences smaller than this count as "about the same". */
const DELTA_THRESHOLD = 5;

function summarize(bars: MoodBar[], deltas: number[]): string {
  const changes = bars
    .map((bar, i) => ({name: bar.label.toLowerCase(), delta: deltas[i]}))
    .filter(c => Math.abs(c.delta) >= DELTA_THRESHOLD)
    .sort((a, b) => Math.abs(b.delta) - Math.abs(a.delta))
    .slice(0, 2);

  if (changes.length === 0) return 'Pretty much in line with your 6-month average.';

  const text = changes
    .map(c => `${Math.abs(c.delta) >= 15 ? 'a lot ' : ''}${c.delta > 0 ? 'more' : 'less'} ${c.name}`)
    .join(', and ');
  return `${text.charAt(0).toUpperCase()}${text.slice(1)} than your 6-month average.`;
}

function ringGradient(bars: MoodBar[]): string {
  const total = bars.reduce((sum, b) => sum + b.value, 0) || 1;
  let start = 0;
  const stops = bars.map(b => {
    const end = start + b.value / total * 100;
    const stop = `${b.color} ${start.toFixed(1)}% ${end.toFixed(1)}%`;
    start = end;
    return stop;
  });
  return `conic-gradient(${stops.join(', ')})`;
}

/** Compares the recent mood with a baseline mood; the difference shows up in the summary. */
export function compareMood(recent: Mood, baseline: Mood | null): ComparedMood {
  const deltas = recent.bars.map((bar, i) => baseline ? bar.value - baseline.bars[i].value : 0);
  const [energy, , , acoustic] = recent.bars.map(b => b.value);
  return {
    label: recent.label,
    bars: recent.bars,
    summary: baseline ? summarize(recent.bars, deltas) : 'No 6-month average available to compare with.',
    index: Math.round(((100 - energy) + acoustic) / 2),
    ring: ringGradient(recent.bars)
  };
}

/** localStorage key of the cached 6-month mood (cleared on logout). */
export const BASELINE_CACHE_KEY = 'moodify.baselineMood';
const BASELINE_MAX_AGE_MS = 24 * 60 * 60 * 1000;

/** Cached 6-month mood if it is younger than a day, null otherwise or if storage is unavailable. */
export function readCachedBaseline(now = Date.now()): Mood | null {
  try {
    const raw = localStorage.getItem(BASELINE_CACHE_KEY);
    if (!raw) return null;
    const {savedAt, mood} = JSON.parse(raw) as { savedAt: number; mood: Mood };
    return now - savedAt < BASELINE_MAX_AGE_MS ? mood : null;
  } catch {
    return null;
  }
}

export function writeCachedBaseline(mood: Mood, now = Date.now()): void {
  try {
    localStorage.setItem(BASELINE_CACHE_KEY, JSON.stringify({savedAt: now, mood}));
  } catch {
    // storage unavailable (private mode etc.) -> just don't cache
  }
}
