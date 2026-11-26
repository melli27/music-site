import {TimeRange} from '../dtos/TimeRange';

/**
 * Mock data until the mood analysis is implemented
 * (later: recent mood from the last x played tracks, stats mood from the top tracks).
 */
export interface MoodBar {
  label: string;
  value: number;
  color: string;
  delta?: string;
  up?: boolean;
}

export interface Mood {
  label: string;
  bars: MoodBar[];
}

const COLORS = ['#FF9F43', '#F5D547', '#8C9AFF', '#4FD1C5'];
const LABELS = ['Energy', 'Positivity', 'Danceability', 'Acousticness'];

const bars = (values: number[], deltas: string[] = []): MoodBar[] =>
  values.map((value, i) => ({
    label: LABELS[i], value, color: COLORS[i], delta: deltas[i], up: deltas[i]?.startsWith('+')
  }));

export const RECENT_MOOD = {
  label: 'Calm, slightly melancholic',
  summary: 'Less energy than your 6-month average, but a lot more acoustic tracks.',
  index: 72,
  ring: 'conic-gradient(#4FD1C5 0 34%, #8C9AFF 34% 62%, #FF9F43 62% 82%, #F5D547 82% 100%)',
  bars: bars([38, 31, 54, 72], ['−12 vs. avg', '−8 vs. avg', '±0', '+21 vs. avg'])
};

export const MOOD_BY_RANGE: Record<TimeRange, Mood> = {
  [TimeRange.SHORT_TERM]: {label: 'Calm, slightly melancholic', bars: bars([38, 31, 54, 72])},
  [TimeRange.MEDIUM_TERM]: {label: 'Balanced with a groove', bars: bars([56, 48, 66, 41])},
  [TimeRange.LONG_TERM]: {label: 'Dreamy and guitar-heavy', bars: bars([61, 44, 52, 38])}
};
