import {BASELINE_CACHE_KEY, compareMood, Mood, moodFromFeatures, readCachedBaseline, writeCachedBaseline} from './mood';
import {features} from '../testing/test-providers';

function mood(energy: number, positivity: number, dance: number, acoustic: number): Mood {
  return moodFromFeatures([features({
    energy: energy / 100, valence: positivity / 100, danceability: dance / 100, acousticness: acoustic / 100
  })])!;
}

describe('moodFromFeatures', () => {
  it('averages each feature to 0..100', () => {
    const result = moodFromFeatures([
      features({energy: 0.2, valence: 0.4, danceability: 0.6, acousticness: 0.8}),
      features({energy: 0.4, valence: 0.6, danceability: 0.8, acousticness: 1.0})
    ])!;
    expect(result.bars.map(b => b.value)).toEqual([30, 50, 70, 90]);
    expect(result.bars.map(b => b.label)).toEqual(['Energy', 'Positivity', 'Danceability', 'Acousticness']);
  });

  it('ignores tracks without a value for a feature', () => {
    const result = moodFromFeatures([features({energy: 0.8}), features({energy: null})])!;
    expect(result.bars[0].value).toBe(80);
  });

  it('returns null without usable data', () => {
    expect(moodFromFeatures([])).toBeNull();
    expect(moodFromFeatures([features({energy: null})])).toBeNull();
  });

  it('picks a label from energy, positivity, groove and acoustics', () => {
    expect(mood(80, 70, 40, 10).label).toBe('Energetic and upbeat');
    expect(mood(80, 20, 40, 10).label).toBe('Intense and dark');
    expect(mood(30, 70, 80, 10).label).toBe('Relaxed and positive, with a groove');
    expect(mood(30, 20, 40, 60).label).toBe('Calm, slightly melancholic, mostly acoustic');
  });
});

describe('compareMood', () => {
  it('names the two biggest differences to the baseline', () => {
    const result = compareMood(mood(40, 50, 50, 80), mood(60, 52, 50, 60));
    expect(result.summary).toBe('A lot less energy, and a lot more acousticness than your 6-month average.');
  });

  it('says "a lot" only from 15 points on and ignores differences below 5', () => {
    const result = compareMood(mood(50, 58, 53, 50), mood(50, 50, 50, 50));
    expect(result.summary).toBe('More positivity than your 6-month average.');
  });

  it('handles no difference and no baseline', () => {
    expect(compareMood(mood(50, 50, 50, 50), mood(52, 50, 50, 50)).summary)
      .toBe('Pretty much in line with your 6-month average.');
    expect(compareMood(mood(50, 50, 50, 50), null).summary)
      .toBe('No 6-month average available to compare with.');
  });

  it('calculates the calm index and a ring segment per bar', () => {
    const result = compareMood(mood(20, 50, 50, 80), null);
    expect(result.index).toBe(80); // ((100 - 20) + 80) / 2
    expect(result.ring).toMatch(/^conic-gradient\(/);
    expect(result.ring.split('%,').length).toBe(4);
  });
});

describe('baseline cache', () => {
  afterEach(() => localStorage.removeItem(BASELINE_CACHE_KEY));

  it('returns the cached mood for a day', () => {
    const baseline = mood(50, 50, 50, 50);
    writeCachedBaseline(baseline, 1_000);
    expect(readCachedBaseline(1_000 + 60 * 60 * 1000)).toEqual(baseline);
    expect(readCachedBaseline(1_000 + 25 * 60 * 60 * 1000)).toBeNull();
  });

  it('ignores broken entries', () => {
    localStorage.setItem(BASELINE_CACHE_KEY, '{not json');
    expect(readCachedBaseline()).toBeNull();
  });
});
