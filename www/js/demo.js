// Demo closet: studio "photos" of a faceless mannequin wearing real-world
// staples (moto leather jacket, corduroy trucker, wide-leg washed denim,
// cargo jeans, white sneakers). Every shot uses the same body + pose, exactly
// like a user shooting their own closet with the guided camera, so tops and
// bottoms splice cleanly at the waist.
import { FRAME_W as W, FRAME_H as H, makeCanvas, canvasToBlob } from './imaging.js';

export const DEMO_WAIST = 0.47;
const CX = W / 2;
const WY = Math.round(H * DEMO_WAIST); // waistline, px
const NECK_Y = 226;
const SH_Y = 250;
const CROTCH = 592;
const HEM = 962;
const FLOOR = 996;

export const BODY_TYPES = {
  her: {
    id: 'her', label: 'Her', note: 'Faceless studio mannequin · slim build · slick bun',
    sh: 94, wa: 60, hip: 80, neck: 20, arm: 30, head: { y: 150, rx: 44, ry: 56 }, skin: '#e2cdbd', gloss: 0,
  },
  him: {
    id: 'him', label: 'Him', note: 'Gloss-black mannequin · broad build · shades',
    sh: 118, wa: 82, hip: 88, neck: 27, arm: 38, head: { y: 146, rx: 48, ry: 59 }, skin: '#161616', gloss: 0.6,
  },
};

/* ---------------- helpers ---------------- */
function rng(seed) {
  let s = seed % 2147483647 || 1;
  return () => (s = (s * 16807) % 2147483647) / 2147483647;
}

const tiles = {};
function tile(name) {
  if (tiles[name]) return tiles[name];
  let c;
  if (name === 'noise') {
    c = makeCanvas(160, 160);
    const x = c.getContext('2d');
    const d = x.createImageData(160, 160);
    const r = rng(11);
    for (let i = 0; i < d.data.length; i += 4) {
      const v = r() * 255;
      d.data[i] = d.data[i + 1] = d.data[i + 2] = v;
      d.data[i + 3] = 255;
    }
    x.putImageData(d, 0, 0);
  } else if (name === 'twill') {
    c = makeCanvas(12, 12);
    const x = c.getContext('2d');
    x.strokeStyle = 'rgba(255,255,255,0.55)';
    x.lineWidth = 1.2;
    for (let i = -12; i < 24; i += 4) { x.beginPath(); x.moveTo(i, 12); x.lineTo(i + 12, 0); x.stroke(); }
  } else if (name === 'cord') {
    c = makeCanvas(7, 7);
    const x = c.getContext('2d');
    x.fillStyle = 'rgba(255,255,255,0.25)'; x.fillRect(0, 0, 3, 7);
    x.fillStyle = 'rgba(0,0,0,0.4)'; x.fillRect(4, 0, 2, 7);
  } else if (name === 'rib') {
    c = makeCanvas(4, 4);
    const x = c.getContext('2d');
    x.fillStyle = 'rgba(255,255,255,0.18)'; x.fillRect(0, 0, 2, 4);
  }
  return (tiles[name] = c);
}

function texture(ctx, name, alpha, mode = 'overlay') {
  ctx.save();
  ctx.globalAlpha = alpha;
  ctx.globalCompositeOperation = mode;
  ctx.fillStyle = ctx.createPattern(tile(name), 'repeat');
  ctx.fillRect(0, 0, W, H);
  ctx.restore();
}

function clipTo(ctx, path, fn) {
  ctx.save();
  ctx.beginPath();
  path();
  ctx.clip();
  fn();
  ctx.restore();
}

function soft(ctx, blur, fn) {
  ctx.save();
  ctx.filter = `blur(${blur}px)`;
  fn();
  ctx.restore();
}

function shadeStops(g, k, gloss) {
  g.addColorStop(0, `rgba(0,0,0,${0.5 * k})`);
  g.addColorStop(0.18, `rgba(0,0,0,${0.1 * k})`);
  g.addColorStop(0.3, `rgba(255,255,255,${0.07 * k})`);
  if (gloss) {
    g.addColorStop(0.33, `rgba(255,255,255,${gloss})`);
    g.addColorStop(0.38, 'rgba(255,255,255,0.04)');
  }
  g.addColorStop(0.62, 'rgba(0,0,0,0)');
  g.addColorStop(0.86, `rgba(0,0,0,${0.22 * k})`);
  g.addColorStop(1, `rgba(0,0,0,${0.55 * k})`);
}

/** Horizontal cylindrical shading across [x0, x1]. */
function cyl(ctx, x0, x1, k = 1, gloss = 0) {
  const g = ctx.createLinearGradient(Math.min(x0, x1), 0, Math.max(x0, x1), 0);
  shadeStops(g, k, gloss);
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, W, H);
}

const lerp = (a, b, t) => ({ x: a.x + (b.x - a.x) * t, y: a.y + (b.y - a.y) * t });

function segPath(ctx, a, b, wa, wb) {
  const dx = b.x - a.x, dy = b.y - a.y, L = Math.hypot(dx, dy) || 1;
  const nx = -dy / L, ny = dx / L, an = Math.atan2(ny, nx);
  ctx.moveTo(a.x + (nx * wa) / 2, a.y + (ny * wa) / 2);
  ctx.lineTo(b.x + (nx * wb) / 2, b.y + (ny * wb) / 2);
  ctx.arc(b.x, b.y, wb / 2, an, an + Math.PI, true);
  ctx.lineTo(a.x - (nx * wa) / 2, a.y - (ny * wa) / 2);
  ctx.arc(a.x, a.y, wa / 2, an + Math.PI, an, true);
  ctx.closePath();
}

/** A tapered, shaded limb (arm, sleeve, neck). */
function limb(ctx, a, b, wa, wb, color, { gloss = 0, k = 1, tex, texAlpha = 0.2 } = {}) {
  const dx = b.x - a.x, dy = b.y - a.y, L = Math.hypot(dx, dy) || 1;
  const nx = -dy / L, ny = dx / L, w = Math.max(wa, wb) / 2;
  clipTo(ctx, () => segPath(ctx, a, b, wa, wb), () => {
    ctx.fillStyle = color;
    ctx.fillRect(0, 0, W, H);
    if (tex) texture(ctx, tex, texAlpha);
    const m = lerp(a, b, 0.5);
    let p0 = { x: m.x - nx * w, y: m.y - ny * w }, p1 = { x: m.x + nx * w, y: m.y + ny * w };
    if (p0.x > p1.x) [p0, p1] = [p1, p0];
    const g = ctx.createLinearGradient(p0.x, p0.y, p1.x, p1.y);
    shadeStops(g, k, gloss);
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, W, H);
  });
}

function armPts(b, s) {
  return {
    sh: { x: CX + s * (b.sh - 18), y: SH_Y + 16 },
    el: { x: CX + s * (b.sh + 6), y: 418 },
    wr: { x: CX + s * (b.hip - 4), y: WY + 18 },
  };
}

/* ---------------- scene ---------------- */
function backdrop(ctx, white = false) {
  if (white) {
    ctx.fillStyle = '#f6f6f6';
    ctx.fillRect(0, 0, W, H);
    return;
  }
  const g = ctx.createLinearGradient(0, 0, 0, H);
  g.addColorStop(0, '#d0d0d0');
  g.addColorStop(0.72, '#bfbfbf');
  g.addColorStop(1, '#b1b1b1');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, W, H);
  const r = ctx.createRadialGradient(CX, 380, 60, CX, 420, 640);
  r.addColorStop(0, 'rgba(255,255,255,0.22)');
  r.addColorStop(1, 'rgba(0,0,0,0.12)');
  ctx.fillStyle = r;
  ctx.fillRect(0, 0, W, H);
  soft(ctx, 14, () => {
    ctx.fillStyle = 'rgba(0,0,0,0.32)';
    ctx.beginPath();
    ctx.ellipse(CX, FLOOR - 2, 180, 16, 0, 0, Math.PI * 2);
    ctx.fill();
  });
}

function shoes(ctx, b, flare) {
  const spread = (12 + b.hip + flare) / 2;
  for (const s of [-1, 1]) {
    const x = CX + s * spread;
    const path = () => {
      ctx.moveTo(x - 50, FLOOR - 2);
      ctx.lineTo(x - 53, FLOOR - 30);
      ctx.bezierCurveTo(x - 50, FLOOR - 66, x + 50, FLOOR - 66, x + 53, FLOOR - 30);
      ctx.lineTo(x + 50, FLOOR - 2);
      ctx.quadraticCurveTo(x, FLOOR + 5, x - 50, FLOOR - 2);
    };
    clipTo(ctx, path, () => {
      ctx.fillStyle = '#f3f3f3';
      ctx.fillRect(0, 0, W, H);
      cyl(ctx, x - 53, x + 53, 0.35);
      ctx.fillStyle = '#e4e4e4';
      ctx.fillRect(x - 60, FLOOR - 21, 120, 26);
      ctx.strokeStyle = 'rgba(0,0,0,0.22)';
      ctx.lineWidth = 1.5;
      ctx.beginPath(); ctx.moveTo(x - 60, FLOOR - 21); ctx.lineTo(x + 60, FLOOR - 21); ctx.stroke();
      ctx.strokeStyle = 'rgba(0,0,0,0.1)';
      ctx.beginPath(); ctx.ellipse(x, FLOOR - 22, 36, 22, 0, Math.PI, Math.PI * 2); ctx.stroke();
    });
  }
}

/* ---------------- bottoms ---------------- */
function legPath(ctx, b, s, flare) {
  const top = WY - 8;
  ctx.moveTo(CX, top);
  ctx.lineTo(CX + s * (b.wa + 16), top);
  ctx.bezierCurveTo(CX + s * (b.hip + 6), WY + 30, CX + s * (b.hip + 10), WY + 100, CX + s * (b.hip + flare * 0.5 + 8), 720);
  ctx.lineTo(CX + s * (b.hip + flare), HEM);
  ctx.quadraticCurveTo(CX + s * ((b.hip + flare + 10) / 2), HEM + 16, CX + s * 10, HEM - 2);
  ctx.lineTo(CX + s * 3, CROTCH);
  ctx.lineTo(CX, CROTCH - 14);
  ctx.closePath();
}

function stitch(ctx, color, fn) {
  ctx.save();
  ctx.strokeStyle = color;
  ctx.lineWidth = 1.6;
  ctx.setLineDash([5, 4]);
  ctx.beginPath();
  fn();
  ctx.stroke();
  ctx.restore();
}

function cargoPocket(ctx, x, y, w, h, base, stitchColor) {
  const path = () => { ctx.roundRect(x - w / 2, y, w, h, 6); };
  soft(ctx, 4, () => { ctx.fillStyle = 'rgba(0,0,0,0.35)'; ctx.beginPath(); ctx.roundRect(x - w / 2 + 3, y + 4, w, h, 6); ctx.fill(); });
  clipTo(ctx, path, () => {
    ctx.fillStyle = base; ctx.fillRect(0, 0, W, H);
    texture(ctx, 'twill', 0.18);
    cyl(ctx, x - w / 2, x + w / 2, 0.6);
    ctx.fillStyle = 'rgba(255,255,255,0.08)'; ctx.fillRect(x - w / 2, y, w, 22);
    soft(ctx, 2, () => { ctx.fillStyle = 'rgba(0,0,0,0.35)'; ctx.fillRect(x - w / 2, y + 22, w, 3); });
  });
  stitch(ctx, stitchColor, () => { ctx.roundRect(x - w / 2 + 4, y + 4, w - 8, h - 8, 4); });
  ctx.fillStyle = '#9a9a9a';
  ctx.beginPath(); ctx.arc(x, y + 12, 3.5, 0, Math.PI * 2); ctx.fill();
}

function pants(ctx, b, look) {
  const flare = look.flare ?? 36;
  const denim = look.kind !== 'trousers';
  const base = look.color;
  const stitchColor = look.stitch || (denim ? 'rgba(225,215,195,0.55)' : 'rgba(0,0,0,0)');
  shoes(ctx, b, flare);

  for (const s of [-1, 1]) {
    const xIn = CX + s * 2, xOut = CX + s * (b.hip + flare + 4);
    clipTo(ctx, () => legPath(ctx, b, s, flare), () => {
      ctx.fillStyle = base;
      ctx.fillRect(0, 0, W, H);
      if (denim) texture(ctx, 'twill', 0.2);
      texture(ctx, 'noise', denim ? 0.1 : 0.05);
      if (denim && look.fade) {
        for (const [y, r, a] of [[660, 120, look.fade], [800, 80, look.fade * 0.7], [560, 60, look.fade * 0.5]]) {
          const g = ctx.createRadialGradient(CX + s * (b.hip * 0.5 + 14), y, 4, CX + s * (b.hip * 0.5 + 14), y, r);
          g.addColorStop(0, `rgba(255,255,255,${a})`);
          g.addColorStop(1, 'rgba(255,255,255,0)');
          ctx.fillStyle = g;
          ctx.fillRect(0, 0, W, H);
        }
      }
      soft(ctx, 4, () => {
        ctx.lineCap = 'round';
        if (denim) { // whiskers
          ctx.strokeStyle = 'rgba(255,255,255,0.22)';
          ctx.lineWidth = 4;
          for (let i = 0; i < 4; i++) {
            ctx.beginPath();
            ctx.moveTo(CX + s * 14, CROTCH - 30 + i * 14);
            ctx.lineTo(CX + s * (58 + i * 6), CROTCH - 48 + i * 18);
            ctx.stroke();
          }
        }
        // stacked hem folds
        const r = rng(look.seed || 5);
        for (let i = 0; i < 5; i++) {
          const y = HEM - 16 - i * 30 - r() * 8;
          ctx.strokeStyle = i % 2 ? 'rgba(255,255,255,0.16)' : 'rgba(0,0,0,0.3)';
          ctx.lineWidth = 7;
          ctx.beginPath();
          ctx.moveTo(CX + s * 12, y + 10);
          ctx.quadraticCurveTo(CX + s * (b.hip * 0.6), y - 14 + r() * 10, CX + s * (b.hip + flare), y + 6);
          ctx.stroke();
        }
        // long drape line
        ctx.strokeStyle = 'rgba(0,0,0,0.22)';
        ctx.lineWidth = 8;
        ctx.beginPath();
        ctx.moveTo(CX + s * (b.hip * 0.55), WY + 140);
        ctx.quadraticCurveTo(CX + s * (b.hip * 0.7), 760, CX + s * (b.hip * 0.6 + flare * 0.4), HEM - 40);
        ctx.stroke();
      });
      if (!denim) { // pressed crease
        soft(ctx, 1.5, () => {
          ctx.strokeStyle = 'rgba(255,255,255,0.2)';
          ctx.lineWidth = 2;
          ctx.beginPath();
          ctx.moveTo(CX + s * (b.hip * 0.5), WY + 70);
          ctx.lineTo(CX + s * ((b.hip + flare + 10) / 2), HEM - 4);
          ctx.stroke();
        });
      }
      cyl(ctx, xIn, xOut, 0.9);
      // inner-leg shadow
      const gi = ctx.createLinearGradient(CX, 0, CX + s * 40, 0);
      gi.addColorStop(0, 'rgba(0,0,0,0.35)');
      gi.addColorStop(1, 'rgba(0,0,0,0)');
      ctx.fillStyle = gi;
      ctx.fillRect(0, 0, W, H);
      stitch(ctx, stitchColor, () => {
        ctx.moveTo(CX + s * (b.hip + 4), WY + 80);
        ctx.lineTo(CX + s * (b.hip + flare - 3), HEM - 6);
      });
    });
    // separation line between legs
    soft(ctx, 1, () => {
      ctx.strokeStyle = 'rgba(0,0,0,0.45)';
      ctx.lineWidth = 2;
      ctx.beginPath(); ctx.moveTo(CX + s * 3, CROTCH); ctx.lineTo(CX + s * 10, HEM - 2); ctx.stroke();
    });
  }

  // waistband
  const wb = () => ctx.rect(CX - b.wa - 16, WY - 8, (b.wa + 16) * 2, 22);
  clipTo(ctx, wb, () => {
    ctx.fillStyle = base; ctx.fillRect(0, 0, W, H);
    if (denim) texture(ctx, 'twill', 0.2);
    ctx.fillStyle = 'rgba(0,0,0,0.12)'; ctx.fillRect(0, 0, W, H);
    cyl(ctx, CX - b.wa - 16, CX + b.wa + 16, 0.8);
  });
  stitch(ctx, stitchColor, () => { ctx.moveTo(CX - b.wa - 14, WY + 10); ctx.lineTo(CX + b.wa + 14, WY + 10); });
  for (const x of [-b.wa - 2, -b.wa * 0.45, b.wa * 0.45, b.wa + 2]) { // belt loops
    ctx.fillStyle = 'rgba(0,0,0,0.25)';
    ctx.fillRect(CX + x - 4, WY - 10, 8, 24);
    ctx.fillStyle = base;
    ctx.fillRect(CX + x - 3, WY - 10, 6, 22);
  }
  ctx.fillStyle = denim ? '#b9b9b9' : '#222';
  ctx.beginPath(); ctx.arc(CX, WY + 3, 5, 0, Math.PI * 2); ctx.fill();
  // fly
  ctx.strokeStyle = 'rgba(0,0,0,0.35)'; ctx.lineWidth = 2;
  ctx.beginPath(); ctx.moveTo(CX, WY + 14); ctx.lineTo(CX, CROTCH - 26); ctx.stroke();
  stitch(ctx, stitchColor, () => {
    ctx.moveTo(CX + 12, WY + 16);
    ctx.lineTo(CX + 12, CROTCH - 50);
    ctx.quadraticCurveTo(CX + 12, CROTCH - 28, CX + 1, CROTCH - 24);
  });
  // front pockets
  for (const s of [-1, 1]) {
    soft(ctx, 2, () => {
      ctx.strokeStyle = 'rgba(0,0,0,0.45)'; ctx.lineWidth = 3;
      ctx.beginPath();
      ctx.moveTo(CX + s * (b.wa - 8), WY + 14);
      ctx.quadraticCurveTo(CX + s * (b.wa + 2), WY + 62, CX + s * (b.hip + 6), WY + 72);
      ctx.stroke();
    });
    stitch(ctx, stitchColor, () => {
      ctx.moveTo(CX + s * (b.wa - 16), WY + 14);
      ctx.quadraticCurveTo(CX + s * (b.wa - 6), WY + 70, CX + s * (b.hip + 6), WY + 82);
    });
  }
  if (look.kind === 'cargo') {
    for (const s of [-1, 1]) {
      cargoPocket(ctx, CX + s * (b.hip * 0.78 + 6), 632, 64, 112, base, stitchColor);
      cargoPocket(ctx, CX + s * (b.hip * 0.84 + flare * 0.42), 818, 60, 96, base, stitchColor);
    }
  }
}

/* ---------------- tops ---------------- */
function torsoPath(ctx, b, { hem, boxy = 0, neck = 0, dip = 14 }) {
  const sw = b.sh + boxy * 0.3;
  const side = boxy ? sw - 12 : b.wa + 10;
  const mid = boxy ? sw - 8 : b.wa + 6;
  ctx.moveTo(CX - b.neck - neck, NECK_Y);
  ctx.quadraticCurveTo(CX - sw + 14, NECK_Y + 2, CX - sw, SH_Y + 14);
  ctx.lineTo(CX - sw + 6, 338);
  ctx.bezierCurveTo(CX - mid, 390, CX - mid, 440, CX - side, hem);
  ctx.lineTo(CX + side, hem);
  ctx.bezierCurveTo(CX + mid, 440, CX + mid, 390, CX + sw - 6, 338);
  ctx.lineTo(CX + sw, SH_Y + 14);
  ctx.quadraticCurveTo(CX + sw - 14, NECK_Y + 2, CX + b.neck + neck, NECK_Y);
  ctx.quadraticCurveTo(CX, NECK_Y + dip + neck * 0.5, CX - b.neck - neck, NECK_Y);
  ctx.closePath();
}

function drapeFolds(ctx, b, hem, dark = 0.22, light = 0.1) {
  soft(ctx, 6, () => {
    ctx.lineCap = 'round';
    for (const s of [-1, 1]) {
      ctx.strokeStyle = `rgba(0,0,0,${dark})`; ctx.lineWidth = 9;
      ctx.beginPath(); ctx.moveTo(CX + s * (b.sh - 16), 344); ctx.quadraticCurveTo(CX + s * 40, 380, CX + s * 18, 438); ctx.stroke();
      ctx.strokeStyle = `rgba(255,255,255,${light})`; ctx.lineWidth = 7;
      ctx.beginPath(); ctx.moveTo(CX + s * (b.sh - 30), 300); ctx.quadraticCurveTo(CX + s * 52, 330, CX + s * 30, 380); ctx.stroke();
    }
    ctx.strokeStyle = `rgba(0,0,0,${dark})`; ctx.lineWidth = 8;
    ctx.beginPath(); ctx.moveTo(CX - b.wa, hem - 16); ctx.quadraticCurveTo(CX, hem - 30, CX + b.wa, hem - 14); ctx.stroke();
  });
}

function shadeGarment(ctx, b, opts, color, { tex, texAlpha = 0.25, gloss = 0, k = 1, folds = true } = {}) {
  clipTo(ctx, () => torsoPath(ctx, b, opts), () => {
    ctx.fillStyle = color;
    ctx.fillRect(0, 0, W, H);
    if (tex) texture(ctx, tex, texAlpha);
    texture(ctx, 'noise', 0.05);
    if (folds) drapeFolds(ctx, b, opts.hem);
    cyl(ctx, CX - b.sh - 6, CX + b.sh + 6, k, gloss);
  });
}

function sleeves(ctx, b, color, { length = 'long', extra = 8, gloss = 0, tex, texAlpha, k = 0.95 } = {}) {
  for (const s of [-1, 1]) {
    const p = armPts(b, s);
    const w0 = b.arm + extra + 10, w1 = b.arm * 0.85 + extra, w2 = b.arm * 0.7 + extra;
    if (length === 'short') {
      const sw = b.arm + 12 + (extra > 8 ? 6 : 0);
      limb(ctx, lerp(p.sh, p.el, 0.08), lerp(p.sh, p.el, 0.42), sw, sw - 2, color, { gloss, tex, texAlpha, k });
      continue;
    }
    limb(ctx, p.el, p.wr, w1, w2, color, { gloss, tex, texAlpha, k });
    limb(ctx, p.sh, p.el, w0, w1, color, { gloss, tex, texAlpha, k });
    soft(ctx, 3, () => { // elbow crease
      ctx.strokeStyle = 'rgba(0,0,0,0.35)'; ctx.lineWidth = 4;
      ctx.beginPath(); ctx.moveTo(p.el.x - 12, p.el.y - 6); ctx.quadraticCurveTo(p.el.x, p.el.y + 6, p.el.x + 12, p.el.y - 6); ctx.stroke();
    });
  }
}

function skinArms(ctx, b) {
  for (const s of [-1, 1]) {
    const p = armPts(b, s);
    limb(ctx, p.el, p.wr, b.arm * 0.85, b.arm * 0.7, b.skin, { gloss: b.gloss, k: b.gloss ? 1 : 0.55 });
    limb(ctx, p.sh, p.el, b.arm, b.arm * 0.85, b.skin, { gloss: b.gloss, k: b.gloss ? 1 : 0.55 });
  }
}

/** The pocket lip drawn over each wrist so the hands read as "in pockets". */
function pocketLips(ctx, b, pantsColor) {
  for (const s of [-1, 1]) {
    const p = armPts(b, s).wr;
    ctx.save();
    ctx.lineCap = 'round';
    ctx.strokeStyle = pantsColor;
    ctx.lineWidth = 16;
    ctx.beginPath(); ctx.moveTo(p.x - s * 20, p.y + 6); ctx.lineTo(p.x + s * 6, p.y + 14); ctx.stroke();
    ctx.globalAlpha = 0.45;
    ctx.strokeStyle = '#000';
    ctx.lineWidth = 2.5;
    ctx.beginPath(); ctx.moveTo(p.x - s * 22, p.y - 2); ctx.lineTo(p.x + s * 8, p.y + 6); ctx.stroke();
    ctx.restore();
  }
}

function chain(ctx, b) {
  ctx.save();
  ctx.strokeStyle = '#d6d6d6';
  ctx.lineWidth = 2.2;
  ctx.beginPath();
  ctx.moveTo(CX - b.neck - 2, NECK_Y - 2);
  ctx.quadraticCurveTo(CX - 6, 322, CX, 326);
  ctx.quadraticCurveTo(CX + 6, 322, CX + b.neck + 2, NECK_Y - 2);
  ctx.stroke();
  ctx.fillStyle = '#e5e5e5';
  ctx.beginPath(); ctx.roundRect(CX - 6, 326, 12, 20, 3); ctx.fill();
  ctx.fillStyle = 'rgba(0,0,0,0.25)';
  ctx.fillRect(CX + 1, 329, 4, 15);
  ctx.restore();
}

function crewNeck(ctx, b, color, dip = 14) {
  ctx.save();
  ctx.strokeStyle = color;
  ctx.lineWidth = 9;
  ctx.beginPath();
  ctx.moveTo(CX - b.neck - 1, NECK_Y + 1);
  ctx.quadraticCurveTo(CX, NECK_Y + dip + 2, CX + b.neck + 1, NECK_Y + 1);
  ctx.stroke();
  ctx.globalAlpha = 0.35;
  ctx.strokeStyle = '#000';
  ctx.lineWidth = 2;
  ctx.beginPath();
  ctx.moveTo(CX - b.neck - 4, NECK_Y + 5);
  ctx.quadraticCurveTo(CX, NECK_Y + dip + 7, CX + b.neck + 4, NECK_Y + 5);
  ctx.stroke();
  ctx.restore();
}

function mockNeck(ctx, b, color) {
  const path = () => ctx.roundRect(CX - b.neck - 5, NECK_Y - 36, (b.neck + 5) * 2, 44, [10, 10, 2, 2]);
  clipTo(ctx, path, () => {
    ctx.fillStyle = color; ctx.fillRect(0, 0, W, H);
    texture(ctx, 'rib', 0.5);
    cyl(ctx, CX - b.neck - 5, CX + b.neck + 5, 1);
  });
}

function innerTop(ctx, b, look) {
  // tees, bodysuits, knits
  const boxy = look.fit === 'boxy' ? 16 : 0;
  const hem = WY + 16;
  const isLong = look.kind !== 'tee';
  shadeGarment(ctx, b, { hem, boxy, dip: look.kind === 'tee' ? 14 : 4 }, look.color, { tex: look.kind === 'knit' ? 'rib' : null, texAlpha: 0.35 });
  return { isLong, boxy };
}

function drawInnerWithArms(ctx, b, look) {
  const { isLong } = innerTop(ctx, b, look);
  if (look.kind === 'tee') crewNeck(ctx, b, look.color);
  if (look.kind === 'bodysuit') mockNeck(ctx, b, look.color);
  if (look.kind === 'knit') crewNeck(ctx, b, look.color, 6);
  skinArms(ctx, b);
  sleeves(ctx, b, look.color, { length: isLong ? 'long' : 'short', extra: look.fit === 'boxy' ? 14 : 4, tex: look.kind === 'knit' ? 'rib' : null, texAlpha: 0.35 });
  if (look.chain) chain(ctx, b);
}

function openPanels(ctx, b, opts, gapL, gapR, paint) {
  for (const [s, gap] of [[-1, gapL], [1, gapR]]) {
    ctx.save();
    ctx.beginPath(); torsoPath(ctx, b, opts); ctx.clip();
    ctx.beginPath();
    if (s < 0) ctx.rect(0, 0, CX - gap, H); else ctx.rect(CX + gap, 0, W, H);
    ctx.clip();
    paint(s);
    ctx.restore();
  }
}

function motoJacket(ctx, b, look, { ghost = false } = {}) {
  const opts = { hem: WY - 22, neck: 8, dip: 40, boxy: 2 };
  const color = look.color;
  // shadow cast onto the layer beneath along the opening
  soft(ctx, 7, () => {
    ctx.fillStyle = 'rgba(0,0,0,0.5)';
    ctx.fillRect(CX - 32, NECK_Y + 10, 12, opts.hem - NECK_Y);
    ctx.fillRect(CX + 34, NECK_Y + 10, 12, opts.hem - NECK_Y);
  });
  openPanels(ctx, b, opts, 24, 40, (s) => {
    ctx.fillStyle = color; ctx.fillRect(0, 0, W, H);
    texture(ctx, 'noise', 0.06);
    cyl(ctx, CX - b.sh - 6, CX + b.sh + 6, 1.1);
    soft(ctx, 6, () => { // leather shine
      ctx.lineCap = 'round';
      ctx.strokeStyle = 'rgba(255,255,255,0.5)'; ctx.lineWidth = 6;
      ctx.beginPath(); ctx.moveTo(CX + s * (b.sh * 0.6), 290); ctx.quadraticCurveTo(CX + s * (b.sh * 0.5), 360, CX + s * (b.sh * 0.56), opts.hem - 14); ctx.stroke();
      ctx.strokeStyle = 'rgba(255,255,255,0.35)'; ctx.lineWidth = 10;
      ctx.beginPath(); ctx.moveTo(CX + s * (b.neck + 30), NECK_Y + 16); ctx.quadraticCurveTo(CX + s * (b.sh - 20), SH_Y, CX + s * (b.sh - 6), SH_Y + 24); ctx.stroke();
    });
    ctx.strokeStyle = 'rgba(255,255,255,0.14)'; ctx.lineWidth = 1.5; // princess seam
    ctx.beginPath(); ctx.moveTo(CX + s * (b.sh * 0.42), SH_Y + 30); ctx.quadraticCurveTo(CX + s * (b.sh * 0.36), 380, CX + s * (b.sh * 0.42), opts.hem); ctx.stroke();
    ctx.fillStyle = 'rgba(0,0,0,0.4)'; ctx.fillRect(0, opts.hem - 20, W, 20); // hem band
    ctx.fillStyle = 'rgba(255,255,255,0.08)'; ctx.fillRect(0, opts.hem - 20, W, 2);
  });
  // asymmetric zip
  ctx.save();
  ctx.strokeStyle = '#cfcfcf'; ctx.lineWidth = 3; ctx.setLineDash([2, 2]);
  ctx.beginPath(); ctx.moveTo(CX - 26, NECK_Y + 22); ctx.lineTo(CX - 26, opts.hem - 2); ctx.stroke();
  ctx.restore();
  ctx.fillStyle = '#e0e0e0'; ctx.fillRect(CX - 30, opts.hem - 30, 8, 18);
  // stand collar with snaps
  for (const s of [-1, 1]) {
    const path = () => {
      ctx.moveTo(CX + s * (b.neck + 4), NECK_Y - 24);
      ctx.quadraticCurveTo(CX + s * (b.neck + 22), NECK_Y - 22, CX + s * (b.neck + 34), NECK_Y + 4);
      ctx.lineTo(CX + s * (b.neck + 26), NECK_Y + 22);
      ctx.quadraticCurveTo(CX + s * (b.neck + 10), NECK_Y + 4, CX + s * (b.neck + 4), NECK_Y - 4);
      ctx.closePath();
    };
    clipTo(ctx, path, () => {
      ctx.fillStyle = color; ctx.fillRect(0, 0, W, H);
      cyl(ctx, CX + s * (b.neck + 2), CX + s * (b.neck + 36), 1, 0.4);
    });
    ctx.fillStyle = '#d9d9d9';
    ctx.beginPath(); ctx.arc(CX + s * (b.neck + 16), NECK_Y - 8, 3.5, 0, Math.PI * 2); ctx.fill();
  }
  if (!ghost) skinArms(ctx, b);
  sleeves(ctx, b, color, { extra: 12, gloss: 0.55, k: 1.1 });
  for (const s of [-1, 1]) { // cuff zips
    const p = armPts(b, s).wr;
    ctx.strokeStyle = '#cfcfcf'; ctx.lineWidth = 2; ctx.setLineDash([2, 2]);
    ctx.beginPath(); ctx.moveTo(p.x - s * 6, p.y - 40); ctx.lineTo(p.x + s * 2, p.y - 6); ctx.stroke();
    ctx.setLineDash([]);
  }
}

function truckerJacket(ctx, b, look, { ghost = false } = {}) {
  const opts = { hem: WY + 12, neck: 6, dip: 70, boxy: 22 };
  const color = look.color;
  soft(ctx, 8, () => {
    ctx.fillStyle = 'rgba(0,0,0,0.55)';
    ctx.fillRect(CX - b.neck - 22, NECK_Y + 30, 14, opts.hem - NECK_Y - 30);
    ctx.fillRect(CX + b.neck + 8, NECK_Y + 30, 14, opts.hem - NECK_Y - 30);
  });
  openPanels(ctx, b, opts, b.neck + 10, b.neck + 10, (s) => {
    ctx.fillStyle = color; ctx.fillRect(0, 0, W, H);
    texture(ctx, 'cord', 0.45);
    texture(ctx, 'noise', 0.05);
    drapeFolds(ctx, b, opts.hem, 0.3, 0.06);
    cyl(ctx, CX - b.sh - 12, CX + b.sh + 12, 1);
    // chest pocket
    const px = CX + s * (b.sh * 0.5);
    ctx.fillStyle = 'rgba(0,0,0,0.35)'; ctx.fillRect(px - 30, 302, 60, 4);
    ctx.fillStyle = 'rgba(255,255,255,0.06)'; ctx.fillRect(px - 30, 280, 60, 22);
    stitch(ctx, 'rgba(255,255,255,0.18)', () => { ctx.rect(px - 27, 283, 54, 54); });
    ctx.fillStyle = '#2c2c2c'; ctx.beginPath(); ctx.arc(px, 294, 4, 0, Math.PI * 2); ctx.fill();
    // yoke seam
    stitch(ctx, 'rgba(255,255,255,0.15)', () => { ctx.moveTo(CX + s * (b.neck + 12), 272); ctx.lineTo(CX + s * (b.sh + 4), 268); });
    // waistband
    ctx.fillStyle = 'rgba(0,0,0,0.3)'; ctx.fillRect(0, opts.hem - 30, W, 30);
    ctx.fillStyle = 'rgba(255,255,255,0.06)'; ctx.fillRect(0, opts.hem - 30, W, 2);
  });
  for (const y of [300, 352, 404, 456]) {
    ctx.fillStyle = '#2a2a2a'; ctx.beginPath(); ctx.arc(CX + b.neck + 20, y, 4.5, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = 'rgba(255,255,255,0.25)'; ctx.beginPath(); ctx.arc(CX + b.neck + 19, y - 1, 1.5, 0, Math.PI * 2); ctx.fill();
  }
  // spread collar
  for (const s of [-1, 1]) {
    const path = () => {
      ctx.moveTo(CX + s * (b.neck - 2), NECK_Y - 12);
      ctx.lineTo(CX + s * (b.neck + 48), NECK_Y + 2);
      ctx.lineTo(CX + s * (b.neck + 12), NECK_Y + 74);
      ctx.lineTo(CX + s * (b.neck + 4), NECK_Y + 30);
      ctx.closePath();
    };
    soft(ctx, 4, () => { ctx.fillStyle = 'rgba(0,0,0,0.5)'; ctx.beginPath(); ctx.moveTo(CX + s * (b.neck + 48), NECK_Y + 8); ctx.lineTo(CX + s * (b.neck + 14), NECK_Y + 80); ctx.lineTo(CX + s * (b.neck + 4), NECK_Y + 36); ctx.fill(); });
    clipTo(ctx, path, () => {
      ctx.fillStyle = color; ctx.fillRect(0, 0, W, H);
      texture(ctx, 'cord', 0.4);
      cyl(ctx, CX + s * (b.neck - 2), CX + s * (b.neck + 48), 0.9);
    });
  }
  if (!ghost) skinArms(ctx, b);
  sleeves(ctx, b, color, { extra: 22, tex: 'cord', texAlpha: 0.45, k: 1 });
}

function drawTop(ctx, b, look, pantsColor) {
  if (look.kind === 'moto' || look.kind === 'trucker') {
    if (look.under) {
      innerTop(ctx, b, look.under);
      if (look.under.kind === 'bodysuit') mockNeck(ctx, b, look.under.color);
      if (look.under.kind === 'tee') crewNeck(ctx, b, look.under.color);
      if (look.under.chain) chain(ctx, b);
    }
    (look.kind === 'moto' ? motoJacket : truckerJacket)(ctx, b, look);
  } else {
    drawInnerWithArms(ctx, b, look);
  }
  pocketLips(ctx, b, pantsColor);
}

/* ---------------- head ---------------- */
function head(ctx, b) {
  const { y, rx, ry } = b.head;
  limb(ctx, { x: CX, y: y + ry - 20 }, { x: CX, y: NECK_Y + 4 }, b.neck * 2, b.neck * 2 + 4, b.skin, { gloss: b.gloss * 0.7, k: b.gloss ? 1 : 0.6 });
  if (b.id === 'her') { // bun + back hair behind the head
    ctx.fillStyle = '#121212';
    ctx.beginPath(); ctx.ellipse(CX, y - ry - 14, 26, 22, 0, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = 'rgba(255,255,255,0.12)';
    ctx.beginPath(); ctx.ellipse(CX - 8, y - ry - 22, 10, 6, -0.4, 0, Math.PI * 2); ctx.fill();
  }
  const face = () => ctx.ellipse(CX, y, rx, ry, 0, 0, Math.PI * 2);
  clipTo(ctx, face, () => {
    ctx.fillStyle = b.skin; ctx.fillRect(0, 0, W, H);
    const g = ctx.createRadialGradient(CX - rx * 0.3, y - ry * 0.3, 4, CX, y, ry * 1.1);
    g.addColorStop(0, b.gloss ? 'rgba(255,255,255,0.18)' : 'rgba(255,255,255,0.35)');
    g.addColorStop(0.55, 'rgba(0,0,0,0)');
    g.addColorStop(1, b.gloss ? 'rgba(0,0,0,0.6)' : 'rgba(80,50,30,0.35)');
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
    if (b.gloss) soft(ctx, 5, () => {
      ctx.fillStyle = 'rgba(255,255,255,0.55)';
      ctx.beginPath(); ctx.ellipse(CX - rx * 0.35, y - ry * 0.25, 7, 16, 0.3, 0, Math.PI * 2); ctx.fill();
      ctx.beginPath(); ctx.ellipse(CX + rx * 0.05, y + ry * 0.45, 10, 4, 0, 0, Math.PI * 2); ctx.fill();
    });
    else soft(ctx, 8, () => { // soft nose bridge / brow plane
      ctx.fillStyle = 'rgba(0,0,0,0.06)';
      ctx.beginPath(); ctx.ellipse(CX, y + 6, 8, 22, 0, 0, Math.PI * 2); ctx.fill();
    });
  });
  if (b.id === 'her') { // slicked-back hair with centre part, framing strands
    const hair = () => {
      ctx.moveTo(CX - rx - 3, y + 10);
      ctx.bezierCurveTo(CX - rx - 6, y - ry - 6, CX + rx + 6, y - ry - 6, CX + rx + 3, y + 10);
      ctx.quadraticCurveTo(CX + rx - 6, y - ry * 0.5, CX, y - ry + 8);
      ctx.quadraticCurveTo(CX - rx + 6, y - ry * 0.5, CX - rx - 3, y + 10);
    };
    clipTo(ctx, hair, () => {
      ctx.fillStyle = '#111'; ctx.fillRect(0, 0, W, H);
      soft(ctx, 3, () => {
        ctx.strokeStyle = 'rgba(255,255,255,0.18)'; ctx.lineWidth = 3;
        for (const s of [-1, 1]) for (let i = 0; i < 3; i++) {
          ctx.beginPath(); ctx.moveTo(CX + s * 4, y - ry + 6); ctx.quadraticCurveTo(CX + s * (18 + i * 8), y - ry + 4, CX + s * (rx - 2 - i * 4), y - 6 + i * 6); ctx.stroke();
        }
      });
    });
    ctx.strokeStyle = '#111'; ctx.lineWidth = 4;
    for (const s of [-1, 1]) { ctx.beginPath(); ctx.moveTo(CX + s * (rx - 2), y - 4); ctx.quadraticCurveTo(CX + s * (rx + 4), y + 30, CX + s * (rx - 6), y + 52); ctx.stroke(); }
  } else { // short crop + shades
    const hair = () => {
      ctx.moveTo(CX - rx - 1, y - 6);
      ctx.bezierCurveTo(CX - rx - 4, y - ry - 12, CX + rx + 4, y - ry - 12, CX + rx + 1, y - 6);
      ctx.quadraticCurveTo(CX, y - ry + 2, CX - rx - 1, y - 6);
    };
    clipTo(ctx, hair, () => { ctx.fillStyle = '#0b0b0b'; ctx.fillRect(0, 0, W, H); texture(ctx, 'noise', 0.25); });
    for (const s of [-1, 1]) { // ears
      ctx.fillStyle = b.skin;
      ctx.beginPath(); ctx.ellipse(CX + s * (rx + 2), y + 4, 7, 14, 0, 0, Math.PI * 2); ctx.fill();
    }
    const lens = (s) => ctx.roundRect(CX + s * 4 + (s < 0 ? -36 : 0), y - 10, 36, 22, [4, 4, 10, 10]);
    ctx.fillStyle = '#050505';
    ctx.beginPath(); lens(-1); lens(1); ctx.fill();
    ctx.fillRect(CX - 6, y - 8, 12, 4);
    ctx.fillRect(CX - rx - 2, y - 8, 10, 4);
    ctx.fillRect(CX + rx - 8, y - 8, 10, 4);
    ctx.fillStyle = 'rgba(255,255,255,0.3)';
    ctx.beginPath(); ctx.ellipse(CX - 28, y - 4, 8, 3, -0.3, 0, Math.PI * 2); ctx.ellipse(CX + 14, y - 4, 8, 3, -0.3, 0, Math.PI * 2); ctx.fill();
  }
}

/* ---------------- public API ---------------- */
function render(bodyId, top, bottom, { maskOnly = false } = {}) {
  const b = BODY_TYPES[bodyId] || BODY_TYPES.her;
  const c = makeCanvas();
  const ctx = c.getContext('2d');
  if (!maskOnly) backdrop(ctx);
  pants(ctx, b, bottom);
  drawTop(ctx, b, top, bottom.color);
  head(ctx, b);
  if (!maskOnly) texture(ctx, 'noise', 0.045); // film grain
  return c;
}

/** Exact person mask for a demo photo: the figure drawn without a backdrop. */
function renderMask(bodyId, top, bottom) {
  const c = render(bodyId, top, bottom, { maskOnly: true });
  const x = c.getContext('2d');
  const d = x.getImageData(0, 0, W, H);
  for (let i = 3; i < d.data.length; i += 4) d.data[i] = d.data[i] > 140 ? 255 : 0;
  x.putImageData(d, 0, 0);
  return canvasToBlob(c, 'image/png');
}

export const renderFigure = (bodyId, top, bottom) => canvasToBlob(render(bodyId, top, bottom));

const FILL = {
  her: { top: { kind: 'tee', color: '#efefef' }, bottom: { kind: 'trousers', color: '#9c9c9c', flare: 26 } },
  him: { top: { kind: 'tee', color: '#efefef', fit: 'boxy' }, bottom: { kind: 'trousers', color: '#9c9c9c', flare: 30 } },
};

export const topPhoto = (bodyId, look) => renderFigure(bodyId, look, FILL[bodyId].bottom);
export const bottomPhoto = (bodyId, look) => renderFigure(bodyId, FILL[bodyId].top, look);
export const topMask = (bodyId, look) => renderMask(bodyId, look, FILL[bodyId].bottom);
export const bottomMask = (bodyId, look) => renderMask(bodyId, FILL[bodyId].top, look);
export const basePhoto = (bodyId) => renderFigure(bodyId,
  { kind: 'tee', color: '#ececec', fit: bodyId === 'him' ? 'boxy' : 'fitted' },
  { kind: 'trousers', color: '#3a3a3a', flare: 28 });

/**
 * A flat "ghost mannequin" product shot of a jacket on white — what you'd
 * screenshot from a store. Cropped so that at Shop's default placement it lands
 * at the right size on the demo base photo.
 */
export async function productPhoto(bodyId) {
  const b = BODY_TYPES[bodyId] || BODY_TYPES.her;
  const c = makeCanvas();
  const ctx = c.getContext('2d');
  backdrop(ctx, true);
  const look = bodyId === 'him' ? CLOSETS.him.tops[0].look : CLOSETS.her.tops[0].look;
  const opts = look.kind === 'moto' ? { hem: WY - 22, neck: 8, dip: 40 } : { hem: WY + 12, neck: 6, dip: 70, boxy: 22 };
  ctx.beginPath(); torsoPath(ctx, b, { ...opts, dip: 0 }); ctx.fillStyle = '#0c0c0c'; ctx.fill(); // inside back
  (look.kind === 'moto' ? motoJacket : truckerJacket)(ctx, b, look, { ghost: true });
  const crop = makeCanvas(430, 334);
  const cx = crop.getContext('2d');
  cx.fillStyle = '#f6f6f6';
  cx.fillRect(0, 0, 430, 334);
  cx.drawImage(c, CX - 215, 186, 430, 334, 0, 0, 430, 334);
  return canvasToBlob(crop, 'image/png');
}

/* ---------------- closets ---------------- */
const denim = {
  grey: { kind: 'jeans', color: '#7b7b7d', fade: 0.22, flare: 38 },
  light: { kind: 'jeans', color: '#a2a8b0', fade: 0.2, flare: 34 },
  black: { kind: 'jeans', color: '#2c2c2e', fade: 0.1, flare: 36, stitch: 'rgba(160,160,160,0.45)' },
};

export const CLOSETS = {
  her: {
    tops: [
      { name: 'Moto Leather Jacket', category: 'Outerwear', look: { kind: 'moto', color: '#121212', under: { kind: 'bodysuit', color: '#0e0e0e' } } },
      { name: 'Mock Neck Body', category: 'Longsleeves', look: { kind: 'bodysuit', color: '#101010' } },
      { name: 'White Baby Tee', category: 'T-Shirts', look: { kind: 'tee', color: '#f0f0f0' } },
      { name: 'Charcoal Rib Knit', category: 'Sweaters', look: { kind: 'knit', color: '#4a4a4c' } },
    ],
    bottoms: [
      { name: 'Grey Cargo Wide Jeans', category: 'Jeans', look: { ...denim.grey, kind: 'cargo', flare: 40, seed: 9 } },
      { name: 'Light Wash Baggy Jeans', category: 'Jeans', look: { ...denim.light, seed: 4 } },
      { name: 'Black Wide Trousers', category: 'Pants', look: { kind: 'trousers', color: '#1c1c1c', flare: 34, seed: 2 } },
      { name: 'Washed Black Cargo', category: 'Jeans', look: { ...denim.black, kind: 'cargo', seed: 7 } },
    ],
    fits: [
      ['Date Night', 'Moto Leather Jacket', 'Grey Cargo Wide Jeans', 'Going Out'],
      ['Sunday Service', 'Mock Neck Body', 'Black Wide Trousers', 'Church'],
      ['Campus', 'White Baby Tee', 'Light Wash Baggy Jeans', 'School'],
      ['Studio Day', 'Charcoal Rib Knit', 'Washed Black Cargo', 'School'],
      ['Gym Run', 'White Baby Tee', 'Black Wide Trousers', 'Gym'],
    ],
  },
  him: {
    tops: [
      { name: 'Cord Trucker Jacket', category: 'Outerwear', look: { kind: 'trucker', color: '#161616', under: { kind: 'tee', color: '#0f0f0f', fit: 'boxy', chain: true } } },
      { name: 'Black Tee + Chain', category: 'T-Shirts', look: { kind: 'tee', color: '#121212', fit: 'boxy', chain: true } },
      { name: 'Charcoal Heavy Tee', category: 'T-Shirts', look: { kind: 'tee', color: '#5a5a5c', fit: 'boxy', chain: true } },
      { name: 'White Box Tee', category: 'T-Shirts', look: { kind: 'tee', color: '#efefef', fit: 'boxy' } },
    ],
    bottoms: [
      { name: 'Wide Grey Jeans', category: 'Jeans', look: { ...denim.grey, flare: 44, seed: 3 } },
      { name: 'Light Wash Baggy Jeans', category: 'Jeans', look: { ...denim.light, flare: 40, seed: 8 } },
      { name: 'Black Pleated Trousers', category: 'Pants', look: { kind: 'trousers', color: '#1c1c1c', flare: 36, seed: 6 } },
      { name: 'Grey Cargo Jeans', category: 'Jeans', look: { ...denim.grey, kind: 'cargo', flare: 40, seed: 12 } },
    ],
    fits: [
      ['Couple Fit', 'Cord Trucker Jacket', 'Wide Grey Jeans', 'Going Out'],
      ['Everyday', 'Charcoal Heavy Tee', 'Light Wash Baggy Jeans', 'School'],
      ['Sunday Best', 'White Box Tee', 'Black Pleated Trousers', 'Church'],
      ['Leg Day', 'Black Tee + Chain', 'Grey Cargo Jeans', 'Gym'],
    ],
  },
};
