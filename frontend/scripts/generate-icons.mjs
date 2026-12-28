// Generates the PWA PNG icons from the same geometry as public/icon.svg.
// Pure Node (no image dependencies): draws into an RGBA buffer and encodes PNG with zlib.
import { deflateSync } from 'node:zlib';
import { writeFileSync, mkdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const outDir = join(dirname(fileURLToPath(import.meta.url)), '..', 'public');
mkdirSync(outDir, { recursive: true });

const COLORS = {
  bg: [17, 25, 24, 255],
  sage: [168, 184, 175, 255],
  ivory: [243, 240, 231, 255],
  mist: [213, 227, 223, 255],
  copper: [186, 89, 56, 255],
  amber: [229, 181, 47, 255],
};

function hexToRgb([r, g, b]) {
  return [r, g, b];
}

// Shapes defined in a 512x512 coordinate space (matching icon.svg).
const shapes = [
  { type: 'rect', x: 120, y: 300, w: 272, h: 66, r: 14, color: COLORS.sage },
  { type: 'rect', x: 144, y: 232, w: 224, h: 64, r: 14, color: COLORS.ivory },
  { type: 'rect', x: 168, y: 164, w: 176, h: 62, r: 14, color: COLORS.mist },
  { type: 'rect', x: 230, y: 150, w: 52, h: 18, r: 6, color: COLORS.copper },
  { type: 'circle', cx: 362, cy: 160, r: 26, color: COLORS.amber },
];

function insideRoundedRect(px, py, x, y, w, h, r) {
  const rx = Math.max(x, Math.min(px, x + w));
  const ry = Math.max(y, Math.min(py, y + h));
  if (px >= x + r && px <= x + w - r) return py >= y && py <= y + h;
  if (py >= y + r && py <= y + h - r) return px >= x && px <= x + w;
  const cx = px < x + r ? x + r : x + w - r;
  const cy = py < y + r ? y + r : y + h - r;
  return (px - cx) ** 2 + (py - cy) ** 2 <= r ** 2;
}

function insideShape(shape, px, py) {
  if (shape.type === 'circle') {
    return (px - shape.cx) ** 2 + (py - shape.cy) ** 2 <= shape.r ** 2;
  }
  return insideRoundedRect(px, py, shape.x, shape.y, shape.w, shape.h, shape.r);
}

function blend(buf, idx, color, alpha) {
  if (alpha <= 0) return;
  const a = alpha;
  const ia = 1 - a;
  buf[idx] = Math.round(color[0] * a + buf[idx] * ia);
  buf[idx + 1] = Math.round(color[1] * a + buf[idx + 1] * ia);
  buf[idx + 2] = Math.round(color[2] * a + buf[idx + 2] * ia);
  buf[idx + 3] = Math.round(255 * a + buf[idx + 3] * ia);
}

function drawIcon(size, { maskable = false } = {}) {
  const buf = Buffer.alloc(size * size * 4, 0);
  const scale = size / 512;
  const contentScale = maskable ? 0.72 : 1;
  const offset = maskable ? (512 * (1 - contentScale)) / 2 : 0;

  // Sample 4x4 subpixels for anti-aliasing.
  const SS = 4;
  const tryPaint = (shape, px, py, r, g, b, color, isBg) => {
    let hits = 0;
    for (let sy = 0; sy < SS; sy++) {
      for (let sx = 0; sx < SS; sx++) {
        const x = px + (sx + 0.5) / SS;
        const y = py + (sy + 0.5) / SS;
        // Convert pixel sample back to 512-space.
        let ux = x / scale;
        let uy = y / scale;
        if (!isBg) {
          ux = (ux - offset) / contentScale;
          uy = (uy - offset) / contentScale;
        }
        if (isBg) {
          if (maskable) hits++;
          else if (insideRoundedRect(ux, uy, 0, 0, 512, 512, 112)) hits++;
        } else if (insideShape(shape, ux, uy)) {
          hits++;
        }
      }
    }
    if (hits === 0) return;
    const alpha = hits / (SS * SS);
    blend(buf, (py * size + px) * 4, [r, g, b], isBg ? alpha : alpha);
  };

  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      // Background first.
      const bgShape = { type: 'bg' };
      tryPaint(bgShape, x, y, COLORS.bg[0], COLORS.bg[1], COLORS.bg[2], COLORS.bg, true);
      // Then foreground shapes in order.
      for (const shape of shapes) {
        tryPaint(shape, x, y, shape.color[0], shape.color[1], shape.color[2], shape.color, false);
      }
    }
  }

  return buf;
}

// --- Minimal PNG encoder ---
const crcTable = (() => {
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    table[n] = c >>> 0;
  }
  return table;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = crcTable[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length, 0);
  const typeBuf = Buffer.from(type, 'ascii');
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
  return Buffer.concat([len, typeBuf, data, crc]);
}

function encodePng(width, height, rgba) {
  const sig = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = 6; // RGBA
  ihdr[10] = 0;
  ihdr[11] = 0;
  ihdr[12] = 0;

  const stride = width * 4;
  const raw = Buffer.alloc((stride + 1) * height);
  for (let y = 0; y < height; y++) {
    raw[y * (stride + 1)] = 0; // filter: none
    rgba.copy(raw, y * (stride + 1) + 1, y * stride, (y + 1) * stride);
  }
  const idat = deflateSync(raw, { level: 9 });

  return Buffer.concat([
    sig,
    chunk('IHDR', ihdr),
    chunk('IDAT', idat),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

const outputs = [
  ['icon-192.png', 192, { maskable: false }],
  ['icon-512.png', 512, { maskable: false }],
  ['icon-maskable-512.png', 512, { maskable: true }],
];

for (const [file, size, opts] of outputs) {
  const buf = drawIcon(size, opts);
  const png = encodePng(size, size, buf);
  writeFileSync(join(outDir, file), png);
  console.log(`wrote public/${file} (${size}x${size})`);
}
