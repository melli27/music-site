import {imageUrl} from './spotify';

describe('imageUrl', () => {
  const images = [
    {url: 'large', width: 640, height: 640},
    {url: 'small', width: 64, height: 64},
    {url: 'medium', width: 300, height: 300}
  ];

  it('picks the smallest image that is still big enough', () => {
    expect(imageUrl(images, 100)).toBe('medium');
    expect(imageUrl(images, 64)).toBe('small');
  });

  it('falls back to the largest image if none is big enough', () => {
    expect(imageUrl(images, 1000)).toBe('large');
  });

  it('returns null without images', () => {
    expect(imageUrl(null)).toBeNull();
    expect(imageUrl([])).toBeNull();
  });
});
