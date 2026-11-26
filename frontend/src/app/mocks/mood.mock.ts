import {BARS, Mood} from '../utils/mood';

/** Example mood for the landing page (users there are not logged in, so there is no real data). */
export const SAMPLE_MOOD: Mood = {
  label: 'Calm, slightly melancholic',
  bars: [38, 31, 54, 72].map((value, i) => ({label: BARS[i].label, color: BARS[i].color, value}))
};
