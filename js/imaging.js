// Image helpers: normalising photos, splicing outfits, cutting out shop products.

// Every closet photo is normalised to the same 3:4 frame so that tops and
// bottoms from different photos line up when spliced together.
export const FRAME_W = 768;
export const FRAME_H = 1024;

export function loadImage(src) {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = reject;
    img.src = src instanceof Blob ? URL.createObjectURL(src) : src;
  });
}

export function canvasToBlob(canvas, type = 'image/jpeg', quality = 0.88) {
  return new Promise((resolve) => canvas.toBlob(resolve, type, quality));
}

export function makeCanvas(w = FRAME_W, h = FRAME_H) {
  const c = document.createElement('canvas');
  c.width = w;
  c.height = h;
  return c;
}

/** Cover-crop any image/video source into the standard frame. */
export function normalise(source, { mirror = false } = {}) {
  const sw = source.videoWidth || source.naturalWidth || source.width;
  const sh = source.videoHeight || source.naturalHeight || source.height;
  const c = makeCanvas();
  const ctx = c.getContext('2d');
  const scale = Math.max(FRAME_W / sw, FRAME_H / sh);
  const dw = sw * scale;
  const dh = sh * scale;
  ctx.save();
  if (mirror) {
    ctx.translate(FRAME_W, 0);
    ctx.scale(-1, 1);
  }
  ctx.drawImage(source, (FRAME_W - dw) / 2, (FRAME_H - dh) / 2, dw, dh);
  ctx.restore();
  return c;
}

/**
 * Splice an outfit: the bottom photo is the base, the top photo is laid over it
 * above the waist with a soft feathered seam. Waists are stored as 0..1 ratios
 * of the frame height, so the top photo is shifted until both waists meet.
 *
 * adjust = { dx, dy, scale } nudges the top layer (px in frame space, scale ratio).
 */
export function compose(ctx, topImg, bottomImg, { topWaist = 0.5, bottomWaist = 0.5, adjust = {}, feather = 28 } = {}) {
  const W = ctx.canvas.width;
  const H = ctx.canvas.height;
  const k = W / FRAME_W;
  const { dx = 0, dy = 0, scale = 1 } = adjust || {};
  ctx.clearRect(0, 0, W, H);

  if (bottomImg) ctx.drawImage(bottomImg, 0, 0, W, H);
  if (!topImg) return;
  if (!bottomImg) {
    ctx.drawImage(topImg, 0, 0, W, H);
    return;
  }

  const seam = bottomWaist * H;
  const layer = makeCanvas(W, H);
  const l = layer.getContext('2d');

  // Place top photo so its waist sits on the bottom photo's waist, scaling
  // around that waist point.
  const tw = W * scale;
  const th = H * scale;
  const tx = (W - tw) / 2 + dx * k;
  const ty = seam - topWaist * th + dy * k;
  l.drawImage(topImg, tx, ty, tw, th);

  // Fade out across the seam (gradient clamps: opaque above, clear below).
  const f = feather * k;
  const g = l.createLinearGradient(0, seam - f, 0, seam + f);
  g.addColorStop(0, 'rgba(0,0,0,1)');
  g.addColorStop(1, 'rgba(0,0,0,0)');
  l.globalCompositeOperation = 'destination-in';
  l.fillStyle = g;
  l.fillRect(0, 0, W, H);

  ctx.drawImage(layer, 0, 0);
}

/**
 * Rough background removal for product shots (store photos are usually on a
 * flat white/grey backdrop). Flood-fills from the edges, clearing pixels close
 * to the sampled background colour.
 */
export function cutout(img, tolerance = 42) {
  const maxSide = 900;
  const s = Math.min(1, maxSide / Math.max(img.naturalWidth, img.naturalHeight));
  const w = Math.round(img.naturalWidth * s);
  const h = Math.round(img.naturalHeight * s);
  const c = makeCanvas(w, h);
  const ctx = c.getContext('2d', { willReadFrequently: true });
  ctx.drawImage(img, 0, 0, w, h);
  const data = ctx.getImageData(0, 0, w, h);
  const px = data.data;

  // If the image already has transparency, keep it as is.
  for (let i = 3; i < px.length; i += 4 * 97) if (px[i] < 250) return c;

  const corners = [0, w - 1, (h - 1) * w, h * w - 1].map((p) => [px[p * 4], px[p * 4 + 1], px[p * 4 + 2]]);
  const bg = corners[0].map((_, ch) => corners.reduce((a, cc) => a + cc[ch], 0) / 4);
  const tol2 = tolerance * tolerance;
  const near = (p) => {
    const i = p * 4;
    const r = px[i] - bg[0], g = px[i + 1] - bg[1], b = px[i + 2] - bg[2];
    return r * r + g * g + b * b < tol2;
  };

  const seen = new Uint8Array(w * h);
  const stack = [];
  for (let x = 0; x < w; x++) stack.push(x, (h - 1) * w + x);
  for (let y = 0; y < h; y++) stack.push(y * w, y * w + w - 1);
  while (stack.length) {
    const p = stack.pop();
    if (seen[p]) continue;
    seen[p] = 1;
    if (!near(p)) continue;
    px[p * 4 + 3] = 0;
    const x = p % w;
    if (x > 0) stack.push(p - 1);
    if (x < w - 1) stack.push(p + 1);
    if (p >= w) stack.push(p - w);
    if (p < w * (h - 1)) stack.push(p + w);
  }
  // Soften the edge: semi-transparent pixels next to cleared ones.
  for (let p = w; p < w * (h - 1); p++) {
    if (px[p * 4 + 3] === 0) continue;
    if (!px[(p - 1) * 4 + 3] || !px[(p + 1) * 4 + 3] || !px[(p - w) * 4 + 3] || !px[(p + w) * 4 + 3]) {
      px[p * 4 + 3] = 150;
    }
  }
  ctx.putImageData(data, 0, 0);
  return c;
}

/** Average colour of the middle of a zone, as a hex string — used to auto-tag colour. */
export function dominantColor(img, y0 = 0.2, y1 = 0.45) {
  const c = makeCanvas(32, 32);
  const ctx = c.getContext('2d', { willReadFrequently: true });
  const sw = img.naturalWidth || img.width;
  const sh = img.naturalHeight || img.height;
  ctx.drawImage(img, sw * 0.35, sh * y0, sw * 0.3, sh * (y1 - y0), 0, 0, 32, 32);
  const d = ctx.getImageData(0, 0, 32, 32).data;
  let r = 0, g = 0, b = 0;
  for (let i = 0; i < d.length; i += 4) { r += d[i]; g += d[i + 1]; b += d[i + 2]; }
  const n = d.length / 4;
  return '#' + [r, g, b].map((v) => Math.round(v / n).toString(16).padStart(2, '0')).join('');
}
