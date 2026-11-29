// Generates a demo closet: stylised "photos" of the same figure wearing
// different tops and bottoms, all shot in the same pose — exactly what a real
// user would produce with the guided camera.
import { FRAME_W, FRAME_H, makeCanvas, canvasToBlob } from './imaging.js';

export const DEMO_WAIST = 0.52;
const SKIN = '#c99677';
const SKIN_SHADE = '#b07f62';
const CX = FRAME_W / 2;
const WY = FRAME_H * DEMO_WAIST;

function backdrop(ctx) {
  const g = ctx.createLinearGradient(0, 0, 0, FRAME_H);
  g.addColorStop(0, '#2a2a2a');
  g.addColorStop(0.75, '#141414');
  g.addColorStop(1, '#0c0c0c');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, FRAME_W, FRAME_H);
  const r = ctx.createRadialGradient(CX, 320, 40, CX, 320, 520);
  r.addColorStop(0, 'rgba(255,255,255,0.07)');
  r.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = r;
  ctx.fillRect(0, 0, FRAME_W, FRAME_H);
  ctx.fillStyle = 'rgba(0,0,0,0.45)';
  ctx.beginPath();
  ctx.ellipse(CX, 968, 150, 22, 0, 0, Math.PI * 2);
  ctx.fill();
}

function shade(hex, amt) {
  const n = parseInt(hex.slice(1), 16);
  const c = [n >> 16, (n >> 8) & 255, n & 255].map((v) => Math.max(0, Math.min(255, Math.round(v + amt))));
  return '#' + c.map((v) => v.toString(16).padStart(2, '0')).join('');
}

function legPath(ctx, side, { top = WY, bottom = 935, width = 66, flare = 0 }) {
  const s = side === 'L' ? -1 : 1;
  const inner = CX + s * 4;
  const outer = CX + s * (width + 14);
  ctx.beginPath();
  ctx.moveTo(inner, top);
  ctx.lineTo(outer, top);
  ctx.lineTo(CX + s * (width + 6 + flare), bottom);
  ctx.lineTo(CX + s * (12 - flare * 0.3), bottom);
  ctx.closePath();
}

function plaid(ctx, base, a, b) {
  ctx.fillStyle = base;
  ctx.fillRect(0, 0, FRAME_W, FRAME_H);
  for (let x = -40; x < FRAME_W; x += 56) {
    ctx.fillStyle = a; ctx.globalAlpha = 0.85; ctx.fillRect(x, 0, 22, FRAME_H);
    ctx.fillStyle = b; ctx.globalAlpha = 0.9; ctx.fillRect(x + 30, 0, 4, FRAME_H);
  }
  for (let y = 0; y < FRAME_H; y += 56) {
    ctx.fillStyle = a; ctx.globalAlpha = 0.55; ctx.fillRect(0, y, FRAME_W, 22);
    ctx.fillStyle = b; ctx.globalAlpha = 0.8; ctx.fillRect(0, y + 30, FRAME_W, 4);
  }
  ctx.globalAlpha = 1;
}

function drawBottom(ctx, { style, color, accent }) {
  // bare legs underneath (visible for shorts/skirts)
  ctx.fillStyle = SKIN;
  for (const s of ['L', 'R']) { legPath(ctx, s, { width: 54 }); ctx.fill(); }

  const paint = () => {
    if (style === 'plaid') plaid(ctx, color, accent, '#ffffff');
    else { ctx.fillStyle = color; ctx.fillRect(0, 0, FRAME_W, FRAME_H); }
  };

  ctx.save();
  ctx.beginPath();
  if (style === 'skirt') {
    ctx.moveTo(CX - 82, WY - 6); ctx.lineTo(CX + 82, WY - 6);
    ctx.lineTo(CX + 128, 760); ctx.lineTo(CX - 128, 760); ctx.closePath();
  } else {
    const opts = {
      jeans: { width: 64 }, cargo: { width: 74, flare: 8 }, plaid: { width: 72, flare: 10 },
      sweats: { width: 70, flare: -4 }, shorts: { width: 70, bottom: 700, flare: 6 },
    }[style] || { width: 66 };
    for (const s of ['L', 'R']) {
      legPath(ctx, s, { top: WY - 8, ...opts });
      ctx.rect(CX - opts.width - 14, WY - 8, (opts.width + 14) * 2, 70);
    }
  }
  ctx.clip();
  paint();
  // folds / seams
  ctx.strokeStyle = shade(color, -30); ctx.lineWidth = 3;
  if (style === 'jeans') {
    ctx.strokeStyle = accent || '#c8a25a'; ctx.setLineDash([6, 6]);
    for (const s of [-1, 1]) { ctx.beginPath(); ctx.moveTo(CX + s * 40, WY + 30); ctx.lineTo(CX + s * 42, 930); ctx.stroke(); }
    ctx.setLineDash([]);
  }
  if (style === 'cargo') {
    ctx.fillStyle = shade(color, 14);
    for (const s of [-1, 1]) ctx.fillRect(CX + s * 62 - 22, 640, 44, 72);
  }
  if (style === 'sweats') {
    ctx.fillStyle = shade(color, -18);
    for (const s of [-1, 1]) ctx.fillRect(CX + s * 46 - 30, 905, 60, 30);
  }
  ctx.fillStyle = 'rgba(0,0,0,0.18)';
  ctx.fillRect(CX - 4, WY + 40, 8, 900);
  ctx.restore();

  // waistband
  if (style !== 'skirt') { ctx.fillStyle = shade(color, -22); ctx.fillRect(CX - 86, WY - 8, 172, 14); }

  // shoes
  ctx.fillStyle = '#efefef';
  for (const s of [-1, 1]) { ctx.beginPath(); ctx.ellipse(CX + s * 44, 948, 44, 18, 0, 0, Math.PI * 2); ctx.fill(); }
  ctx.fillStyle = '#bdbdbd';
  for (const s of [-1, 1]) ctx.fillRect(CX + s * 44 - 42, 954, 84, 8);
}

function torsoPath(ctx, hem) {
  ctx.beginPath();
  ctx.moveTo(CX - 52, 232);
  ctx.quadraticCurveTo(CX - 100, 236, CX - 104, 266);
  ctx.lineTo(CX - 90, hem);
  ctx.lineTo(CX + 90, hem);
  ctx.lineTo(CX + 104, 266);
  ctx.quadraticCurveTo(CX + 100, 236, CX + 52, 232);
  ctx.closePath();
}

function arm(ctx, s, sleeveTo, color) {
  const x0 = CX + s * 100, y0 = 272, x1 = CX + s * 126, y1 = 552;
  ctx.lineCap = 'round';
  ctx.strokeStyle = SKIN; ctx.lineWidth = 36;
  ctx.beginPath(); ctx.moveTo(x0, y0); ctx.lineTo(x1, y1); ctx.stroke();
  ctx.fillStyle = SKIN_SHADE; ctx.beginPath(); ctx.arc(x1, y1 + 14, 20, 0, Math.PI * 2); ctx.fill();
  if (sleeveTo > 0) {
    const t = sleeveTo;
    ctx.strokeStyle = color; ctx.lineWidth = 46;
    ctx.beginPath(); ctx.moveTo(x0, y0); ctx.lineTo(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t); ctx.stroke();
  }
}

function drawTop(ctx, { style, color, accent }) {
  const sleeve = { tee: 0.32, crop: 0.25, hoodie: 1, jacket: 1, longsleeve: 0.97 }[style] ?? 0.32;
  const hem = style === 'crop' ? WY - 70 : style === 'jacket' ? WY + 26 : WY + 14;
  for (const s of [-1, 1]) arm(ctx, s, sleeve, shade(color, -10));

  if (style === 'crop') { // midriff
    ctx.fillStyle = SKIN; ctx.fillRect(CX - 88, hem - 4, 176, WY - hem + 10);
  }
  if (style === 'hoodie') { // hood behind neck
    ctx.fillStyle = shade(color, -25);
    ctx.beginPath(); ctx.ellipse(CX, 236, 74, 34, 0, 0, Math.PI * 2); ctx.fill();
  }
  ctx.fillStyle = color;
  torsoPath(ctx, hem); ctx.fill();

  ctx.save(); torsoPath(ctx, hem); ctx.clip();
  // side shading
  const g = ctx.createLinearGradient(CX - 104, 0, CX + 104, 0);
  g.addColorStop(0, 'rgba(0,0,0,0.28)'); g.addColorStop(0.5, 'rgba(0,0,0,0)'); g.addColorStop(1, 'rgba(0,0,0,0.28)');
  ctx.fillStyle = g; ctx.fillRect(0, 0, FRAME_W, FRAME_H);
  if (style === 'hoodie') {
    ctx.fillStyle = shade(color, -18);
    ctx.beginPath(); ctx.moveTo(CX - 60, 440); ctx.lineTo(CX + 60, 440); ctx.lineTo(CX + 72, 510); ctx.lineTo(CX - 72, 510); ctx.closePath(); ctx.fill();
    ctx.strokeStyle = accent || '#ffffff'; ctx.lineWidth = 4;
    for (const s of [-1, 1]) { ctx.beginPath(); ctx.moveTo(CX + s * 16, 250); ctx.lineTo(CX + s * 18, 330); ctx.stroke(); }
  }
  if (style === 'jacket') {
    ctx.strokeStyle = shade(color, -40); ctx.lineWidth = 5;
    ctx.beginPath(); ctx.moveTo(CX, 240); ctx.lineTo(CX, hem); ctx.stroke();
    ctx.fillStyle = shade(color, -20);
    for (const s of [-1, 1]) ctx.fillRect(CX + s * 50 - 28, 420, 56, 60);
    ctx.fillStyle = accent || '#fff'; ctx.fillRect(CX + 62, 300, 10, 14);
  }
  if (style === 'tee' || style === 'crop' || style === 'longsleeve') {
    ctx.fillStyle = shade(color, -16); ctx.fillRect(0, hem - 12, FRAME_W, 12);
  }
  ctx.restore();

  // neckline
  if (style !== 'jacket') {
    ctx.fillStyle = SKIN;
    ctx.beginPath(); ctx.ellipse(CX, 236, 34, 18, 0, 0, Math.PI); ctx.fill();
  } else {
    ctx.fillStyle = shade(color, -30);
    ctx.fillRect(CX - 40, 214, 80, 30);
  }
}

function drawHead(ctx) {
  ctx.fillStyle = SKIN_SHADE; ctx.fillRect(CX - 22, 190, 44, 50);
  ctx.fillStyle = SKIN; ctx.beginPath(); ctx.ellipse(CX, 148, 50, 60, 0, 0, Math.PI * 2); ctx.fill();
  ctx.fillStyle = '#2b1d14';
  ctx.beginPath(); ctx.ellipse(CX, 112, 58, 40, 0, Math.PI, Math.PI * 2); ctx.fill();
  ctx.beginPath(); ctx.ellipse(CX - 46, 160, 16, 60, 0.1, 0, Math.PI * 2); ctx.fill();
  ctx.beginPath(); ctx.ellipse(CX + 46, 160, 16, 60, -0.1, 0, Math.PI * 2); ctx.fill();
}

export async function renderFigure(top, bottom) {
  const c = makeCanvas();
  const ctx = c.getContext('2d');
  backdrop(ctx);
  drawBottom(ctx, bottom);
  drawTop(ctx, top);
  drawHead(ctx);
  return canvasToBlob(c);
}

/** An orange hoodie product shot on a white backdrop, for the Shop try-on demo. */
export async function renderProduct() {
  const c = makeCanvas(600, 700);
  const ctx = c.getContext('2d');
  ctx.fillStyle = '#f4f4f4'; ctx.fillRect(0, 0, 600, 700);
  ctx.translate(300 - CX, 60 - 210);
  for (const s of [-1, 1]) {
    ctx.lineCap = 'round'; ctx.strokeStyle = '#e04a12'; ctx.lineWidth = 46;
    ctx.beginPath(); ctx.moveTo(CX + s * 100, 272); ctx.lineTo(CX + s * 126, 552); ctx.stroke();
  }
  ctx.fillStyle = '#c63f0c'; ctx.beginPath(); ctx.ellipse(CX, 236, 74, 34, 0, 0, Math.PI * 2); ctx.fill();
  ctx.fillStyle = '#ff5a1f'; torsoPath(ctx, WY + 14); ctx.fill();
  ctx.fillStyle = '#111';
  ctx.save(); ctx.translate(CX - 40, 330); ctx.rotate(-0.4); ctx.fillRect(-60, -16, 150, 32); ctx.restore();
  ctx.save(); ctx.translate(CX - 40, 330); ctx.rotate(0.5); ctx.fillRect(-60, -16, 150, 32); ctx.restore();
  ctx.fillStyle = '#fff'; ctx.font = 'bold 22px monospace'; ctx.textAlign = 'center';
  ctx.save(); ctx.translate(CX - 40, 330); ctx.rotate(-0.4); ctx.fillText('GUILT', 15, 8); ctx.restore();
  ctx.fillStyle = '#d24810';
  ctx.beginPath(); ctx.moveTo(CX - 60, 440); ctx.lineTo(CX + 60, 440); ctx.lineTo(CX + 72, 510); ctx.lineTo(CX - 72, 510); ctx.closePath(); ctx.fill();
  return canvasToBlob(c, 'image/png');
}

const FILL_TOP = { style: 'tee', color: '#e9e9e9' };
const FILL_BOTTOM = { style: 'sweats', color: '#6d6d6d' };

export const DEMO_TOPS = [
  { name: 'Essential Tee', category: 'T-Shirts', look: { style: 'tee', color: '#eeeeee' } },
  { name: 'ARC Anorak', category: 'Outerwear', look: { style: 'jacket', color: '#6b4a2f', accent: '#ffffff' } },
  { name: 'Void Hoodie', category: 'Hoodies', look: { style: 'hoodie', color: '#1c1c1c', accent: '#9a9a9a' } },
  { name: 'Ember Hoodie', category: 'Hoodies', look: { style: 'hoodie', color: '#ff5a1f', accent: '#ffffff' } },
  { name: 'Sky Baby Tee', category: 'T-Shirts', look: { style: 'crop', color: '#9cc9f0' } },
  { name: 'Ash Longsleeve', category: 'Longsleeves', look: { style: 'longsleeve', color: '#7d7f84' } },
];

export const DEMO_BOTTOMS = [
  { name: 'Plaid Lounge Pants', category: 'Pants', look: { style: 'plaid', color: '#1f2a4a', accent: '#e9c12c' } },
  { name: 'Utility Cargo', category: 'Pants', look: { style: 'cargo', color: '#1b1b1b' } },
  { name: 'Indigo Denim', category: 'Jeans', look: { style: 'jeans', color: '#34507a', accent: '#c8a25a' } },
  { name: 'Sand Shorts', category: 'Shorts', look: { style: 'shorts', color: '#b9a27e' } },
  { name: 'Pleat Skirt', category: 'Skirts', look: { style: 'skirt', color: '#2a2a2a' } },
  { name: 'Grey Sweats', category: 'Sweats', look: { style: 'sweats', color: '#6d6d6d' } },
];

export async function demoTopPhoto(look) { return renderFigure(look, FILL_BOTTOM); }
export async function demoBottomPhoto(look) { return renderFigure(FILL_TOP, look); }
export async function demoBasePhoto() { return renderFigure({ style: 'tee', color: '#e9e9e9' }, { style: 'shorts', color: '#4a4a4a' }); }
