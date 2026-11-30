import {Image} from '../dtos/BaseDtos';

/** Smallest image that is still at least minSize px, so we don't load huge covers. */
export function imageUrl(images: Image[] | null | undefined, minSize = 0): string | null {
  if (!images || images.length === 0) {
    return null;
  }
  const sorted = [...images].sort((a, b) => (a.width ?? 0) - (b.width ?? 0));
  return (sorted.find(i => (i.width ?? 0) >= minSize) ?? sorted[sorted.length - 1]).url;
}

/** Top tracks analysed for genres; home, statistics and the backend's music profile use the same number. */
export const ANALYSED_TRACKS = 20;

/** Placeholder colours for items without a cover. */
export const COVER_COLORS = ['#E8B04B', '#4FD1C5', '#8C9AFF', '#FF9F43', '#F27B9B', '#C5F25A', '#B9A3F5', '#F5D547'];
