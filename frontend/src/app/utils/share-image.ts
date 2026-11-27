/** Size of the share image: 4:5 portrait, the format Instagram and most feeds show uncropped. */
export const SHARE_IMAGE_WIDTH = 1080;
export const SHARE_IMAGE_HEIGHT = 1350;

// Same tokens as styles.scss / the paper profile card
const BG = '#0F1014';
const ACCENT = '#C5F25A';
const PAPER = '#F1EEE7';
const PAPER_CHIP = '#E3DFD4';
const INK = '#15161A';
const EYEBROW = '#4E6A0E';
const TEXT = '#F1F1F3';
const MUTED = '#A0A4AE';

const DISPLAY = '"Space Grotesk", sans-serif';
const BODY = 'Inter, system-ui, sans-serif';

export interface ShareImageData {
  title: string;
  tags: string[];
  /** Spotify display name, empty if unknown */
  name: string;
}

/** Draws the share card (logo, name, listener type, traits) and returns it as PNG. */
export async function createShareImage(data: ShareImageData): Promise<Blob> {
  await loadFonts();
  const canvas = document.createElement('canvas');
  canvas.width = SHARE_IMAGE_WIDTH;
  canvas.height = SHARE_IMAGE_HEIGHT;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas not supported');
  draw(ctx, data);
  return new Promise((resolve, reject) =>
    canvas.toBlob(blob => blob ? resolve(blob) : reject(new Error('Could not create image')), 'image/png'));
}

/** Canvas doesn't wait for web fonts: without this the first image would use the fallback font. */
async function loadFonts() {
  if (!document.fonts) return;
  try {
    await Promise.all([
      document.fonts.load(`700 96px ${DISPLAY}`),
      document.fonts.load(`700 32px ${BODY}`),
      document.fonts.load(`600 32px ${BODY}`)
    ]);
  } catch {
    // fall back to system fonts
  }
}

function draw(ctx: CanvasRenderingContext2D, data: ShareImageData) {
  const W = SHARE_IMAGE_WIDTH, H = SHARE_IMAGE_HEIGHT, pad = 80;

  // Background with a soft lime glow
  ctx.fillStyle = BG;
  ctx.fillRect(0, 0, W, H);
  const glow = ctx.createRadialGradient(W * 0.85, H * 0.1, 0, W * 0.85, H * 0.1, W * 0.9);
  glow.addColorStop(0, 'rgba(197, 242, 90, 0.22)');
  glow.addColorStop(1, 'rgba(197, 242, 90, 0)');
  ctx.fillStyle = glow;
  ctx.fillRect(0, 0, W, H);

  // Logo: equalizer bars + wordmark (same shape as the navbar svg)
  drawLogo(ctx, pad, 96, 56);
  ctx.fillStyle = TEXT;
  ctx.font = `700 48px ${DISPLAY}`;
  ctx.textBaseline = 'middle';
  ctx.fillText('moodify', pad + 76, 96 + 28);

  // Paper card
  const cardX = pad, cardY = 230, cardW = W - 2 * pad, cardH = H - cardY - 200;
  ctx.fillStyle = PAPER;
  roundRect(ctx, cardX, cardY, cardW, cardH, 44);
  ctx.fill();

  const inner = cardX + 64, innerW = cardW - 128;
  let y = cardY + 96;

  ctx.textBaseline = 'alphabetic';
  ctx.fillStyle = EYEBROW;
  ctx.font = `700 28px ${BODY}`;
  const eyebrow = data.name ? `${data.name}'s listener type` : 'My listener type';
  ctx.fillText(spaced(fit(ctx, eyebrow.toUpperCase(), innerW, 0.14 * 28)), inner, y);
  y += 40;

  // Title: largest size at which it fits in at most 4 lines
  ctx.fillStyle = INK;
  let size = 104, lines: string[] = [];
  for (; ; size -= 4) {
    ctx.font = `700 ${size}px ${DISPLAY}`;
    lines = wrap(ctx, data.title, innerW);
    if (size <= 56 || (lines.length <= 4 && lines.every(l => ctx.measureText(l).width <= innerW))) break;
  }
  const lineHeight = size * 1.1;
  for (const line of lines.slice(0, 5)) {
    y += lineHeight;
    ctx.fillText(line, inner, y);
  }

  // Traits as chips, as many rows as fit
  if (data.tags.length) {
    y += 64;
    drawChips(ctx, data.tags, inner, y, innerW, cardY + cardH - 64);
  }

  // Footer
  ctx.fillStyle = MUTED;
  ctx.font = `500 28px ${BODY}`;
  ctx.textBaseline = 'middle';
  ctx.fillText('Discover yours on moodify', pad, H - 100);
  ctx.fillStyle = ACCENT;
  ctx.textAlign = 'right';
  ctx.font = `700 28px ${BODY}`;
  ctx.fillText('AI music profile', W - pad, H - 100);
  ctx.textAlign = 'left';
}

function drawLogo(ctx: CanvasRenderingContext2D, x: number, y: number, size: number) {
  const s = size / 28;
  ctx.fillStyle = ACCENT;
  for (const [bx, by, bh] of [[2, 12, 8], [9, 6, 16], [16, 9, 10], [23, 4, 20]]) {
    roundRect(ctx, x + bx * s, y + by * s, 4 * s, bh * s, 2 * s);
    ctx.fill();
  }
}

function drawChips(ctx: CanvasRenderingContext2D, tags: string[], x: number, y: number, maxW: number, maxY: number) {
  const h = 64, gap = 16, padX = 28;
  ctx.font = `600 28px ${BODY}`;
  ctx.textBaseline = 'middle';
  let cx = x, cy = y;
  for (const tag of tags) {
    const label = fit(ctx, tag, maxW - 2 * padX);
    const w = ctx.measureText(label).width + 2 * padX;
    if (cx + w > x + maxW) {
      cx = x;
      cy += h + gap;
    }
    if (cy + h > maxY) break;
    ctx.fillStyle = PAPER_CHIP;
    roundRect(ctx, cx, cy, w, h, h / 2);
    ctx.fill();
    ctx.fillStyle = INK;
    ctx.fillText(label, cx + padX, cy + h / 2 + 1);
    cx += w + gap;
  }
  ctx.textBaseline = 'alphabetic';
}

/** Greedy word wrap. */
function wrap(ctx: CanvasRenderingContext2D, text: string, maxW: number): string[] {
  const lines: string[] = [];
  let line = '';
  for (const word of text.split(/\s+/).filter(Boolean)) {
    const next = line ? `${line} ${word}` : word;
    if (line && ctx.measureText(next).width > maxW) {
      lines.push(line);
      line = word;
    } else {
      line = next;
    }
  }
  if (line) lines.push(line);
  return lines;
}

/** Shortens the text with an ellipsis until it fits. {@code extra}: added width per character. */
function fit(ctx: CanvasRenderingContext2D, text: string, maxW: number, extra = 0): string {
  const width = (t: string) => ctx.measureText(t).width + extra * t.length;
  if (width(text) <= maxW) return text;
  let t = text;
  while (t.length > 1 && width(t + '…') > maxW) t = t.slice(0, -1);
  return t.trimEnd() + '…';
}

/** Letter spacing for the uppercase labels (ctx.letterSpacing isn't in every browser). */
function spaced(text: string): string {
  return text.split('').join(' ');
}

function roundRect(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}
