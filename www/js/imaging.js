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

/**
 * Fit any image/video source into the standard frame.
 * fit 'cover' crops (live camera, already 3:4); 'contain' keeps the whole
 * photo (uploads — so heads and feet are never cut off) and fills the
 * margins with the photo's own backdrop colour.
 */
export function normalise(source, { mirror = false, fit = 'cover' } = {}) {
  const sw = source.videoWidth || source.naturalWidth || source.width;
  const sh = source.videoHeight || source.naturalHeight || source.height;
  const c = makeCanvas();
  const ctx = c.getContext('2d');
  if (fit === 'contain') {
    const probe = makeCanvas(32, 32);
    const p = probe.getContext('2d', { willReadFrequently: true });
    p.drawImage(source, 0, 0, 32, 32);
    const d = p.getImageData(0, 0, 32, 32).data;
    const edge = [];
    for (let i = 0; i < 32; i++) edge.push(i, 31 * 32 + i, i * 32, i * 32 + 31);
    const med = (ch) => { const v = edge.map((q) => d[q * 4 + ch]).sort((a, b) => a - b); return v[v.length >> 1]; };
    ctx.fillStyle = `rgb(${med(0)},${med(1)},${med(2)})`;
    ctx.fillRect(0, 0, FRAME_W, FRAME_H);
  }
  const scale = (fit === 'contain' ? Math.min : Math.max)(FRAME_W / sw, FRAME_H / sh);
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

/* ------------------------------------------------------------------
   Person analysis. The person mask comes from an on-device segmentation
   model (MediaPipe, stored per item at save time); when that isn't
   available it falls back to region-growing the backdrop by colour.
   Stats are computed at low resolution and cached per image + mask.
   ------------------------------------------------------------------ */
const AW = 240;
const AH = 320;
const analysisCache = new WeakMap();
const lum = ([r, g, b]) => 0.2126 * r + 0.7152 * g + 0.0722 * b;

function pixels(src, w = AW, h = AH) {
  const c = makeCanvas(w, h);
  const cx = c.getContext('2d', { willReadFrequently: true });
  cx.drawImage(src, 0, 0, w, h);
  return cx.getImageData(0, 0, w, h).data;
}

function borderOf() {
  const border = [];
  for (let x = 0; x < AW; x++) border.push(x, (AH - 1) * AW + x);
  for (let y = 0; y < AH; y++) border.push(y * AW, y * AW + AW - 1);
  return border;
}

/** Colour fallback: region-grow the backdrop from the border. Returns isBg. */
function colourBackdrop(px, bg) {
  const N = AW * AH;
  const LOCAL = 13 * 13 * 3, GLOBAL = 75 * 75 * 3;
  const isBg = new Uint8Array(N);
  const d2 = (p, q) => { const a = p * 4, b = q * 4; const r = px[a] - px[b], g = px[a + 1] - px[b + 1], bl = px[a + 2] - px[b + 2]; return r * r + g * g + bl * bl; };
  const dbg = (p) => { const a = p * 4; const r = px[a] - bg[0], g = px[a + 1] - bg[1], b = px[a + 2] - bg[2]; return r * r + g * g + b * b; };
  const stack = [];
  for (const p of borderOf()) if (!isBg[p] && dbg(p) < GLOBAL) { isBg[p] = 1; stack.push(p); }
  while (stack.length) {
    const p = stack.pop();
    const x = p % AW;
    const nb = [x > 0 ? p - 1 : -1, x < AW - 1 ? p + 1 : -1, p >= AW ? p - AW : -1, p < N - AW ? p + AW : -1];
    for (const q of nb) {
      if (q < 0 || isBg[q]) continue;
      if (d2(p, q) < LOCAL && dbg(q) < GLOBAL) { isBg[q] = 1; stack.push(q); }
    }
  }
  return isBg;
}

/** Row/column statistics for a foreground map (1 = background). */
function maskInfo(isBg) {
  const N = AW * AH;
  let fg = 0, top = -1, bottom = -1;
  for (let y = 0; y < AH; y++) {
    let row = 0;
    for (let x = 0; x < AW; x++) if (!isBg[y * AW + x]) row++;
    fg += row;
    if (row > 2) { if (top < 0) top = y; bottom = y; }
  }
  const ratio = fg / N;
  return {
    valid: ratio > 0.04 && ratio < 0.8 && top >= 0 && bottom - top > AH * 0.4,
    top: top / AH,
    bottom: (bottom + 1) / AH,
    /** Mean x (0..1) of the foreground between two heights (0..1). */
    centerBetween(y0, y1) {
      let sx = 0, n = 0;
      for (let y = Math.max(0, Math.floor(y0 * AH)); y < Math.min(AH, Math.ceil(y1 * AH)); y++) {
        for (let x = 0; x < AW; x++) if (!isBg[y * AW + x]) { sx += x; n++; }
      }
      return n ? sx / n / AW : 0.5;
    },
    /** Horizontal extent (0..1) of the foreground between two heights. */
    extent(y0, y1) {
      let a = AW, b = -1;
      for (let y = Math.max(0, Math.floor(y0 * AH)); y < Math.min(AH, Math.ceil(y1 * AH)); y++) {
        for (let x = 0; x < AW; x++) if (!isBg[y * AW + x]) { if (x < a) a = x; if (x > b) b = x; }
      }
      return b < 0 ? [0, 1] : [a / AW, (b + 1) / AW];
    },
  };
}

function alphaToBg(maskSrc) {
  const a = pixels(maskSrc);
  const isBg = new Uint8Array(AW * AH);
  for (let i = 0; i < isBg.length; i++) isBg[i] = a[i * 4 + 3] < 128 ? 1 : 0;
  return isBg;
}

/**
 * Analyse a closet photo. `mask` (optional) is a stored person mask (alpha);
 * without it the backdrop is found by colour.
 */
export function analyze(img, mask = null) {
  const cached = analysisCache.get(img);
  if (cached && cached.maskSrc === mask) return cached.result;
  const px = pixels(img);
  const border = borderOf();
  const med = (ch) => { const v = border.map((p) => px[p * 4 + ch]).sort((a, b) => a - b); return v[v.length >> 1]; };
  const bg = [med(0), med(1), med(2)];
  let isBg, maskCanvas;
  if (mask) {
    isBg = alphaToBg(mask);
    maskCanvas = mask;
  } else {
    isBg = colourBackdrop(px, bg);
    maskCanvas = makeCanvas(AW, AH);
    const mx = maskCanvas.getContext('2d');
    const md = mx.createImageData(AW, AH);
    for (let i = 0; i < isBg.length; i++) if (!isBg[i]) md.data[i * 4 + 3] = 255;
    mx.putImageData(md, 0, 0);
  }
  const result = { ...maskInfo(isBg), bg, bgLum: lum(bg), mask: maskCanvas, learned: !!mask };
  analysisCache.set(img, { maskSrc: mask, result });
  return result;
}

/* ---------- on-device segmentation model (MediaPipe, bundled offline) ---------- */
let segmenterPromise = null;
function getSegmenter() {
  segmenterPromise ||= (async () => {
    const root = new URL('../', import.meta.url).href;
    const { FilesetResolver, ImageSegmenter } = await import('../vendor/mediapipe/vision_bundle.mjs');
    const files = await FilesetResolver.forVisionTasks(root + 'vendor/mediapipe/wasm');
    return ImageSegmenter.createFromOptions(files, {
      baseOptions: { modelAssetPath: root + 'models/selfie_multiclass_256x256.tflite', delegate: 'CPU' },
      runningMode: 'IMAGE',
      outputCategoryMask: false,
      outputConfidenceMasks: true,
    });
  })().catch((e) => { segmenterPromise = null; throw e; });
  return segmenterPromise;
}

function probsToAlpha(probs, w, h) {
  const c = makeCanvas(w, h);
  const x = c.getContext('2d');
  const d = x.createImageData(w, h);
  for (let i = 0; i < w * h; i++) {
    // sharpen the soft model output a little: 0.35..0.65 → 0..1
    const v = Math.min(1, Math.max(0, (probs[i] - 0.35) / 0.3));
    d.data[i * 4 + 3] = Math.round(v * 255);
  }
  x.putImageData(d, 0, 0);
  return c;
}

/**
 * Run the segmentation model on a photo. Resolves to { person, clothes }
 * alpha canvases, or null if the model can't run on this device.
 * Classes: 0 background, 1 hair, 2 body skin, 3 face skin, 4 clothes, 5 accessories.
 */
export async function segment(img) {
  let seg;
  try { seg = await getSegmenter(); } catch { return null; }
  const res = seg.segment(img);
  const masks = res.confidenceMasks || [];
  if (masks.length < 5) { masks.forEach((m) => m.close()); return null; }
  const w = masks[0].width, h = masks[0].height;
  const bg = masks[0].getAsFloat32Array();
  const clothes = masks[4].getAsFloat32Array();
  const person = new Float32Array(bg.length);
  for (let i = 0; i < bg.length; i++) person[i] = 1 - bg[i];
  const out = { person: probsToAlpha(person, w, h), clothes: probsToAlpha(clothes, w, h) };
  masks.forEach((m) => m.close());
  return out;
}

/** Draw `mask` (soft-edged) over a layer with destination-in at the given rect. */
function applyMask(l, mask, x, y, w, h) {
  l.save();
  l.globalCompositeOperation = 'destination-in';
  l.imageSmoothingEnabled = true;
  l.filter = `blur(${Math.max(0.6, w / 700)}px)`;
  l.drawImage(mask, x, y, w, h);
  l.restore();
}

function fade(l, from, to) {
  const W = l.canvas.width, H = l.canvas.height;
  const g = l.createLinearGradient(0, from, 0, to);
  g.addColorStop(0, 'rgba(0,0,0,1)');
  g.addColorStop(1, 'rgba(0,0,0,0)');
  l.save();
  l.globalCompositeOperation = 'destination-in';
  l.fillStyle = g;
  l.fillRect(0, 0, W, H);
  l.restore();
}

export function studioBackdrop(ctx, base = [200, 200, 200]) {
  const W = ctx.canvas.width, H = ctx.canvas.height;
  const shade = (k) => `rgb(${base.map((v) => Math.round(Math.min(255, v * k))).join(',')})`;
  const g = ctx.createLinearGradient(0, 0, 0, H);
  g.addColorStop(0, shade(1.06));
  g.addColorStop(0.7, shade(0.97));
  g.addColorStop(1, shade(0.88));
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, W, H);
  const r = ctx.createRadialGradient(W / 2, H * 0.38, W * 0.08, W / 2, H * 0.42, W * 0.85);
  r.addColorStop(0, 'rgba(255,255,255,0.18)');
  r.addColorStop(1, 'rgba(0,0,0,0.1)');
  ctx.fillStyle = r;
  ctx.fillRect(0, 0, W, H);
}

/**
 * Splice an outfit from two photos.
 *  1. Find the person in each photo (backdrop removal).
 *  2. Auto-align: scale the top photo so head→waist length matches the
 *     bottom photo's, and centre the torso over the hips.
 *  3. Match exposure of the top photo to the bottom photo.
 *  4. Put both halves on one clean studio backdrop, joined at the waist.
 * Falls back to a plain feathered splice if the person can't be separated
 * (busy backgrounds). `adjust = { dx, dy, scale }` nudges on top of auto.
 */
export function compose(ctx, topImg, bottomImg, { topWaist = 0.5, bottomWaist = 0.5, topMask = null, bottomMask = null, adjust = {}, feather = 10, clean = true, auto = true } = {}) {
  const W = ctx.canvas.width;
  const H = ctx.canvas.height;
  const k = W / FRAME_W;
  const { dx = 0, dy = 0, scale = 1 } = adjust || {};
  ctx.clearRect(0, 0, W, H);
  if (!topImg || !bottomImg) {
    const only = topImg || bottomImg;
    if (only) ctx.drawImage(only, 0, 0, W, H);
    return;
  }

  const A = analyze(topImg, topMask);
  const B = analyze(bottomImg, bottomMask);
  const both = A.valid && B.valid;
  const seam = bottomWaist * H;
  const f = feather * k;

  // Auto alignment.
  let s = 1, cT = 0.5, cB = 0.5;
  if (auto && both) {
    const hT = topWaist - A.top, hB = bottomWaist - B.top;
    if (hT > 0.12 && hB > 0.12) s = Math.min(1.6, Math.max(0.6, hB / hT));
    cT = A.centerBetween(A.top + (topWaist - A.top) * 0.4, topWaist);
    cB = B.centerBetween(bottomWaist, Math.min(B.bottom, bottomWaist + 0.12));
  }
  const S = s * scale;
  const tw = W * S, th = H * S;
  const tx = cB * W - cT * tw + dx * k;
  const ty = seam - topWaist * th + dy * k;
  const exposure = both ? Math.min(1.35, Math.max(0.75, B.bgLum / Math.max(1, A.bgLum))) : 1;

  const useClean = clean && both;
  if (useClean) {
    studioBackdrop(ctx, B.bg);
    // floor shadow under the feet
    ctx.save();
    ctx.filter = `blur(${12 * k}px)`;
    ctx.fillStyle = 'rgba(0,0,0,0.28)';
    ctx.beginPath();
    const [fx0, fx1] = B.extent(B.bottom - 0.04, B.bottom);
    ctx.ellipse(((fx0 + fx1) / 2) * W, B.bottom * H - 4 * k, Math.max(60 * k, ((fx1 - fx0) / 2) * W * 1.2), 14 * k, 0, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();
  }

  // Bottom half.
  const bl = makeCanvas(W, H).getContext('2d');
  bl.drawImage(bottomImg, 0, 0, W, H);
  if (useClean) {
    applyMask(bl, B.mask, 0, 0, W, H);
    // keep only what's below the seam (fade in across it)
    const g = bl.createLinearGradient(0, seam - f, 0, seam + f);
    g.addColorStop(0, 'rgba(0,0,0,0)');
    g.addColorStop(1, 'rgba(0,0,0,1)');
    bl.save(); bl.globalCompositeOperation = 'destination-in'; bl.fillStyle = g; bl.fillRect(0, 0, W, H); bl.restore();
  }
  ctx.drawImage(bl.canvas, 0, 0);

  // Top half.
  const tl = makeCanvas(W, H).getContext('2d');
  if (exposure !== 1) tl.filter = `brightness(${exposure.toFixed(3)})`;
  tl.drawImage(topImg, tx, ty, tw, th);
  tl.filter = 'none';
  if (useClean) applyMask(tl, A.mask, tx, ty, tw, th);
  fade(tl, seam - f, seam + f);
  ctx.drawImage(tl.canvas, 0, 0);
}

/**
 * Product-style cut-out of just the garment zone of a closet photo (no head,
 * no backdrop) — used for cards, rails and the item page.
 */
export function garmentCutout(img, type, waist, { mask = null, clothes = null, size = 512 } = {}) {
  const A = analyze(img, mask);
  if (!A.valid) return null;
  const sw = img.naturalWidth || img.width;
  const sh = img.naturalHeight || img.height;
  // With a clothes mask (model) we can cut the garment itself; otherwise
  // crop the zone of the person and soften the neck cut.
  const C = clothes ? maskInfo(alphaToBg(clothes)) : null;
  let y0, y1;
  if (type === 'top') { y0 = C ? A.top : A.top + (waist - A.top) * 0.36; y1 = Math.min(1, waist + 0.03); }
  else { y0 = Math.max(0, waist - 0.015); y1 = A.bottom; }
  if (y1 - y0 < 0.08) return null;
  let [x0, x1] = (C || A).extent(y0, y1);
  if (C) { // tighten vertically to where the garment actually is
    const rows = [];
    for (let y = y0; y < y1; y += 0.005) { const [a, b] = C.extent(y, y + 0.005); if (b - a < 0.999) rows.push(y); }
    if (rows.length > 10) { y0 = Math.max(y0, rows[0] - 0.01); y1 = Math.min(y1, rows[rows.length - 1] + 0.015); }
  }
  const padX = (x1 - x0) * 0.06;
  x0 = Math.max(0, x0 - padX); x1 = Math.min(1, x1 + padX);

  const full = makeCanvas(sw, sh);
  const fx = full.getContext('2d');
  fx.drawImage(img, 0, 0, sw, sh);
  applyMask(fx, clothes || A.mask, 0, 0, sw, sh);
  // clear outside the zone, with a soft edge at the cut
  const g = fx.createLinearGradient(0, y0 * sh, 0, y1 * sh);
  const e = Math.min(0.08, 0.02 / Math.max(0.05, y1 - y0));
  g.addColorStop(0, type === 'top' && !C ? 'rgba(0,0,0,0)' : 'rgba(0,0,0,1)');
  g.addColorStop(e, 'rgba(0,0,0,1)');
  g.addColorStop(1 - e, 'rgba(0,0,0,1)');
  g.addColorStop(1, type === 'top' ? 'rgba(0,0,0,0)' : 'rgba(0,0,0,1)');
  fx.save(); fx.globalCompositeOperation = 'destination-in'; fx.fillStyle = g; fx.fillRect(0, y0 * sh, sw, (y1 - y0) * sh); fx.restore();
  const cw = (x1 - x0) * sw, ch = (y1 - y0) * sh;
  const out = makeCanvas(size, size);
  const ox = out.getContext('2d');
  const fit = Math.min((size * 0.86) / cw, (size * 0.86) / ch);
  ox.imageSmoothingQuality = 'high';
  ox.drawImage(full, x0 * sw, y0 * sh, cw, ch, (size - cw * fit) / 2, (size - ch * fit) / 2, cw * fit, ch * fit);
  return out;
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

/** Average colour of the opaque pixels of a cut-out, as a hex string. */
export function averageColor(img) {
  const c = makeCanvas(64, 64);
  const ctx = c.getContext('2d', { willReadFrequently: true });
  ctx.drawImage(img, 0, 0, 64, 64);
  const d = ctx.getImageData(0, 0, 64, 64).data;
  let r = 0, g = 0, b = 0, n = 0;
  for (let i = 0; i < d.length; i += 4) {
    if (d[i + 3] < 220) continue;
    r += d[i]; g += d[i + 1]; b += d[i + 2]; n++;
  }
  if (!n) return '#808080';
  return '#' + [r, g, b].map((v) => Math.round(v / n).toString(16).padStart(2, '0')).join('');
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
