import { db, uid } from './db.js';
import { icon } from './icons.js';
import * as im from './imaging.js';

/* ============================================================
   Basics
   ============================================================ */
const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const money = (n) => (n || n === 0 ? `$${Number(n).toFixed(Number(n) % 1 ? 2 : 0)}` : '');
const pad2 = (n) => String(n).padStart(2, '0');

const TOP_CATS = ['T-Shirts', 'Shirts', 'Hoodies', 'Sweaters', 'Longsleeves', 'Outerwear', 'Tanks'];
const BOTTOM_CATS = ['Jeans', 'Pants', 'Shorts', 'Skirts', 'Sweats', 'Leggings'];
const DEFAULT_FOLDERS = ['School', 'Gym', 'Church', 'Going Out'];
const COLORS = [
  ['Black', '#111111'], ['Charcoal', '#3a3a3a'], ['Grey', '#808080'], ['White', '#efefef'], ['Cream', '#efe6d2'],
  ['Beige', '#c8b48f'], ['Khaki', '#b9a27e'], ['Brown', '#6b4a2f'], ['Red', '#c0282d'], ['Orange', '#ff5a1f'],
  ['Yellow', '#e9c12c'], ['Olive', '#6b6b3a'], ['Green', '#2f7d4a'], ['Teal', '#1f7a7a'], ['Sky', '#9cc9f0'],
  ['Blue', '#2f5fb3'], ['Denim', '#34507a'], ['Navy', '#1f2a4a'], ['Purple', '#6a3fa0'], ['Pink', '#f2a6c0'],
];
function colorName(hex) {
  const rgb = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
  const [r, g, b] = rgb(hex);
  // Near-neutral colours (real-photo greys are slightly warm or cool) are
  // named by lightness, not snapped to the nearest hue.
  const sat = Math.max(r, g, b) - Math.min(r, g, b);
  const L = 0.2126 * r + 0.7152 * g + 0.0722 * b;
  if (sat < 22) return L < 42 ? 'Black' : L < 88 ? 'Charcoal' : L < 168 ? 'Grey' : L < 214 ? 'Light Grey' : 'White';
  let best = COLORS[0], bd = Infinity;
  for (const c of COLORS) {
    const [R, G, B] = rgb(c[1]);
    const d = (r - R) ** 2 * 0.3 + (g - G) ** 2 * 0.59 + (b - B) ** 2 * 0.11;
    if (d < bd) { bd = d; best = c; }
  }
  return best[0];
}

const state = {
  items: [], fits: [], folders: [],
  closetTab: 'all', closetCat: 'All', fitsTab: 'folders',
  cleanup: null,
};

async function load() {
  const [items, fits, folders] = await Promise.all([db.all('items'), db.all('fits'), db.all('folders')]);
  const byNew = (a, b) => (b.createdAt || 0) - (a.createdAt || 0);
  state.items = items.sort(byNew);
  state.fits = fits.sort(byNew);
  state.folders = folders.sort((a, b) => (a.order ?? a.createdAt) - (b.order ?? b.createdAt));
  await ensureCuts();
}

/**
 * Run the on-device segmentation model once per item and store the result:
 * a person mask (for clean mixing/auto-align) and a product-style cut-out.
 */
const SEG_VERSION = 2;
async function ensureCuts() {
  const todo = state.items.filter((i) => i.segV !== SEG_VERSION);
  if (!todo.length) return;
  if (todo.length > 1) toast(`Preparing ${todo.length} photos…`);
  for (const item of todo) {
    await addCut(item);
    await db.put('items', item);
  }
}
async function addCut(item) {
  item.segV = SEG_VERSION;
  try {
    const img = await imgFor(item);
    let clothes = null;
    if (!item.mask) {
      const seg = await im.segment(img);
      if (seg) {
        item.mask = await im.canvasToBlob(seg.person, 'image/png');
        clothes = seg.clothes;
      }
    }
    const mask = item.mask ? await im.loadImage(item.mask) : null;
    const c = im.garmentCutout(img, item.type, item.waist ?? 0.5, { mask, clothes });
    if (c) item.cut = await im.canvasToBlob(c, 'image/png');
    item.updatedAt = Date.now();
  } catch (e) { console.warn('segmentation failed', e); }
}
const maskFor = (item) => (item?.mask ? imgFor(item, 'mask') : null);

const itemById = (id) => state.items.find((i) => i.id === id);
const tops = () => state.items.filter((i) => i.type === 'top');
const bottoms = () => state.items.filter((i) => i.type === 'bottom');

/* ---------- blob → url / image caches (records are immutable per version) ---------- */
const urlCache = new Map();
const imgCache = new Map();
const verKey = (rec, field) => `${rec.id}:${field}:${rec.updatedAt || rec.createdAt}`;
function urlFor(rec, field = 'img') {
  const blob = rec?.[field];
  if (!blob) return '';
  const k = verKey(rec, field);
  if (!urlCache.has(k)) urlCache.set(k, URL.createObjectURL(blob));
  return urlCache.get(k);
}
function imgFor(rec, field = 'img') {
  const k = verKey(rec, field);
  if (!imgCache.has(k)) imgCache.set(k, im.loadImage(urlFor(rec, field)));
  return imgCache.get(k);
}

/** Background style that crops a full-body photo to the item's zone. */
function zoneStyle(item) {
  if (!item) return '';
  if (item.cut) return `background-image:url('${urlFor(item, 'cut')}'),var(--product-bg);background-size:contain,cover;background-position:center;background-repeat:no-repeat`;
  const w = item.waist ?? 0.5;
  const vis = 0.5; // visible fraction of height at background-size 150% in a square
  const center = item.type === 'top' ? w * 0.66 : w + (1 - w) * 0.42;
  const start = Math.min(1 - vis, Math.max(0, center - vis / 2));
  return `background-image:url('${urlFor(item)}');background-position:50% ${((start / (1 - vis)) * 100).toFixed(1)}%`;
}

async function renderFit(top, bottom, adjust, w = 480) {
  const c = im.makeCanvas(w, Math.round((w * im.FRAME_H) / im.FRAME_W));
  const [ti, bi, tm, bm] = await Promise.all([top ? imgFor(top) : null, bottom ? imgFor(bottom) : null, maskFor(top), maskFor(bottom)]);
  im.compose(c.getContext('2d'), ti, bi, { topWaist: top?.waist, bottomWaist: bottom?.waist, topMask: tm, bottomMask: bm, adjust });
  return c;
}

/* ---------- ui helpers ---------- */
function toast(msg) {
  $$('.toast').forEach((t) => t.remove());
  const t = document.createElement('div');
  t.className = 'toast';
  t.textContent = msg;
  document.body.appendChild(t);
  setTimeout(() => t.remove(), 2200);
}

function sheet(html) {
  const scrim = document.createElement('div');
  scrim.className = 'scrim';
  const el = document.createElement('div');
  el.className = 'sheet';
  el.innerHTML = `<div class="grab"></div>${html}`;
  const close = () => { scrim.remove(); el.remove(); };
  scrim.onclick = close;
  document.body.append(scrim, el);
  return { el, close };
}

function pickFile(accept = 'image/*') {
  return new Promise((resolve) => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = accept;
    input.onchange = () => resolve(input.files?.[0] || null);
    input.click();
  });
}

const go = (hash) => { location.hash = hash; };

/* ============================================================
   Router
   ============================================================ */
const NAV = [
  ['#/', 'Closet', 'closet'],
  ['#/studio', 'Studio', 'studio'],
  ['#/fits', 'Fits', 'folder'],
  ['#/shop', 'Shop', 'bag'],
  ['#/me', 'Me', 'user'],
];

const routes = [
  [/^\/?$/, closetView, '#/'],
  [/^\/add$/, addView, null],
  [/^\/item\/([\w-]+)$/, itemView, '#/'],
  [/^\/studio$/, studioView, '#/studio'],
  [/^\/fits$/, fitsView, '#/fits'],
  [/^\/folder\/([\w-]+)$/, folderView, '#/fits'],
  [/^\/shop$/, shopView, '#/shop'],
  [/^\/me$/, meView, '#/me'],
];

async function render() {
  state.cleanup?.();
  state.cleanup = null;
  $$('.sheet, .scrim, .capture').forEach((e) => e.remove());
  document.body.classList.remove('nav-hidden');

  const raw = location.hash.replace(/^#/, '') || '/';
  const [path, qs] = raw.split('?');
  const query = Object.fromEntries(new URLSearchParams(qs || ''));
  const view = $('#view');
  for (const [re, fn, navKey] of routes) {
    const m = path.match(re);
    if (!m) continue;
    $('#nav').innerHTML = NAV.map(([h, label, ic]) =>
      `<a href="${h}" class="${h === navKey ? 'on' : ''}">${icon[ic](22)}<span>${label}</span></a>`).join('');
    view.className = 'view';
    view.innerHTML = '';
    await fn(view, query, ...m.slice(1));
    window.scrollTo(0, 0);
    return;
  }
  go('#/');
}

/* ============================================================
   Closet (home)
   ============================================================ */
function itemCard(item) {
  return `<a class="card product" href="#/item/${item.id}">
    <div class="ph" style="${zoneStyle(item)}"></div>
    ${item.owned === false ? '<span class="badge accent">Wishlist</span>' : ''}
    <div class="meta">
      <div class="name">${esc(item.name)}</div>
      <div class="sub"><span>${esc(item.category)}</span>${item.price ? `<b>${money(item.price)}</b>` : `<span class="dot-sw" style="background:${item.color || '#555'}"></span>`}</div>
    </div>
  </a>`;
}

function fitPoster(f) {
  return `<button class="poster" data-fit="${f.id}">
    <img src="${urlFor(f, 'thumb')}" alt="" loading="lazy" />
    <span>${esc(f.name)}</span>
  </button>`;
}

function emptyCloset() {
  return `<div class="empty">
    <h2 class="h-lg">Your closet,<br/>on you.</h2>
    <p>Take one photo of yourself in each top and each pair of bottoms. StyleMe mixes them into every possible outfit — no trying on.</p>
    <ol class="steps">
      <li>Prop your phone up and stand in the outline.</li>
      <li>Snap every top, then every bottom — same spot, same pose.</li>
      <li>Swipe tops and bottoms in Studio. Save fits to folders.</li>
    </ol>
    <div class="btn-row"><a class="btn primary" href="#/add?type=top">${icon.camera(18)} Add top</a><a class="btn ghost" href="#/add?type=bottom">Add bottom</a></div>
    <button class="btn dark block" id="demo" style="margin-top:10px">${icon.spark(18)} Load demo closet</button>
  </div>`;
}

async function closetView(view) {
  const tab = state.closetTab;
  const inTab = state.items.filter((i) => tab === 'all' || i.type === tab);
  const cats = ['All', ...new Set(inTab.map((i) => i.category))];
  if (!cats.includes(state.closetCat)) state.closetCat = 'All';
  const shown = state.closetCat === 'All' ? inTab : inTab.filter((i) => i.category === state.closetCat);
  const latestFit = state.fits[0];
  const combos = tops().length * bottoms().length;

  view.innerHTML = `
    <div class="topbar">
      <div class="tabs">${['all', 'top', 'bottom'].map((t) => `<button data-tab="${t}" class="${tab === t ? 'on' : ''}">${t === 'all' ? 'All' : t + 's'}</button>`).join('')}</div>
      <button class="icon-btn" id="add" aria-label="Add item">${icon.plus(22)}</button>
    </div>
    ${state.items.length ? `
      <div class="rail">${cats.map((c) => {
        const sample = inTab.find((i) => i.category === c);
        return `<button class="cat ${state.closetCat === c ? 'on' : ''}" data-cat="${esc(c)}">
          ${c === 'All' ? `<div class="thumb all">${inTab.length}</div>` : `<div class="thumb" style="${zoneStyle(sample)}"></div>`}
          <span>${esc(c)}</span></button>`;
      }).join('')}</div>
      <a class="hero" href="#/studio${latestFit ? `?fit=${latestFit.id}` : ''}">
        <div class="hero-media" id="heroMedia">${latestFit ? `<img alt="" src="${urlFor(latestFit, 'thumb')}" />` : ''}</div>
        <div class="hero-copy">
          <div class="kicker"><span>${latestFit ? esc(latestFit.name) : 'Studio'}</span><span>${combos} fits possible</span></div>
          <h1 class="hero-title">Today's fit</h1>
        </div>
      </a>
      ${state.fits.length ? `<div class="section">
        <div class="section-head"><h2 class="h-md">Saved fits</h2><a class="link" href="#/fits">View all</a></div>
        <div class="rail posters">${state.fits.slice(0, 10).map(fitPoster).join('')}</div>
      </div>` : ''}
      <div class="section">
        <div class="section-head"><h2 class="h-md">${state.closetCat === 'All' ? 'Just added' : esc(state.closetCat)}</h2><span class="link">${shown.length} pieces</span></div>
        <div class="grid">${shown.map(itemCard).join('')}</div>
      </div>` : emptyCloset()}
  `;
  if (state.items.length && !latestFit && tops().length && bottoms().length) {
    renderFit(tops()[0], bottoms()[0], null, 720).then((c) => $('#heroMedia', view)?.appendChild(c));
  }
  bindFitCards(view);

  $$('[data-tab]', view).forEach((b) => (b.onclick = () => { state.closetTab = b.dataset.tab; state.closetCat = 'All'; closetView(view); }));
  $$('[data-cat]', view).forEach((b) => (b.onclick = () => { state.closetCat = b.dataset.cat; closetView(view); }));
  $('#add', view).onclick = addSheet;
  $('#demo', view)?.addEventListener('click', loadDemo);
}

function addSheet() {
  const { el, close } = sheet(`
    <h3 class="h-md">Add to closet</h3>
    <p class="muted small" style="margin:6px 0 16px">Wear the piece and take a full-body photo. We'll use the part you mark.</p>
    <div class="options">
      <button class="option" data-type="top"><div class="t">Top</div><div class="d">Tees, hoodies, jackets — we keep everything above your waist.</div></button>
      <button class="option" data-type="bottom"><div class="t">Bottom</div><div class="d">Jeans, pants, shorts, skirts — we keep everything below.</div></button>
    </div>
    <div class="spacer"></div>
    <a class="btn ghost block" href="#/shop">${icon.bag(18)} Try on something from a store</a>`);
  $$('[data-type]', el).forEach((b) => (b.onclick = () => { close(); go(`#/add?type=${b.dataset.type}`); }));
  $('a', el).onclick = close;
}

/* ============================================================
   Add — guided capture → mark waist → details
   ============================================================ */
const GUIDE_SVG = `<svg class="guide" viewBox="0 0 768 1024" preserveAspectRatio="xMidYMid slice">
  <g fill="none" stroke="rgba(255,255,255,0.55)" stroke-width="3" stroke-dasharray="10 9">
    <ellipse cx="384" cy="148" rx="54" ry="64"/>
    <path d="M330 232 Q280 236 276 268 L250 560 M438 232 Q488 236 492 268 L518 560 M330 232 L294 266 L300 532 L316 940 L372 940 L384 600 L396 940 L452 940 L468 532 L474 266 L438 232"/>
  </g>
</svg>`;

async function addView(view, query) {
  let type = ['top', 'bottom', 'base'].includes(query.type) ? query.type : 'top';
  const lastWaist = state.items[0]?.waist ?? (await db.setting('base'))?.waist ?? 0.45;
  const ghostItem = state.items[0];
  let stream = null, facing = 'environment', timer = 10, ghost = false;
  let frame = null; // normalised canvas
  let waist = lastWaist;

  document.body.classList.add('nav-hidden');
  const stopCam = () => { stream?.getTracks().forEach((t) => t.stop()); stream = null; };
  state.cleanup = stopCam;

  const cap = document.createElement('div');
  cap.className = 'capture';
  document.body.appendChild(cap);
  const exit = () => { stopCam(); history.length > 1 ? history.back() : go('#/'); };

  /* ---- step 1: camera ---- */
  async function stepCamera() {
    cap.innerHTML = `
      <div class="viewport">
        <video playsinline muted autoplay></video>
        ${ghostItem ? `<img class="still hidden" id="ghost" style="opacity:.3" src="${urlFor(ghostItem)}" alt="" />` : ''}
        ${GUIDE_SVG}
        <div class="dim-above hidden"></div>
        <div class="top">
          <button class="icon-btn glass" id="x" aria-label="Close">${icon.close(20)}</button>
          ${type === 'base' ? '<span class="eyebrow" style="color:#fff">Base photo</span>' : `<div class="seg"><button data-t="top" class="${type === 'top' ? 'on' : ''}">Top</button><button data-t="bottom" class="${type === 'bottom' ? 'on' : ''}">Bottom</button></div>`}
          <button class="icon-btn glass" id="flip" aria-label="Flip camera">${icon.flip(20)}</button>
        </div>
        <div class="hint" id="hint">Stand inside the outline · same spot every time</div>
      </div>
      <div class="controls">
        <div style="display:flex;gap:6px">
          <button class="icon-btn glass" id="upload" aria-label="Upload photo">${icon.image(20)}</button>
          ${ghostItem ? `<button class="icon-btn glass" id="ghostBtn" aria-label="Show last photo">${icon.user(20)}</button>` : ''}
        </div>
        <button class="shutter" id="shoot" aria-label="Take photo"><span></span></button>
        <div style="display:flex;justify-content:flex-end"><button class="btn sm dark" id="timer">${icon.timer(16)} ${timer ? timer + 's' : 'Off'}</button></div>
      </div>`;
    const video = $('video', cap);
    $('#x', cap).onclick = exit;
    $$('[data-t]', cap).forEach((b) => (b.onclick = () => { type = b.dataset.t; $$('[data-t]', cap).forEach((x) => x.classList.toggle('on', x === b)); }));
    $('#upload', cap).onclick = async () => {
      const f = await pickFile();
      if (!f) return;
      const img = await im.loadImage(f);
      frame = im.normalise(img, { fit: 'contain' });
      stopCam();
      stepWaist();
    };
    $('#ghostBtn', cap)?.addEventListener('click', (e) => {
      ghost = !ghost;
      $('#ghost', cap).classList.toggle('hidden', !ghost);
      e.currentTarget.style.background = ghost ? '#fff' : '';
      e.currentTarget.style.color = ghost ? '#000' : '';
    });
    $('#timer', cap).onclick = (e) => {
      timer = timer === 10 ? 3 : timer === 3 ? 0 : 10;
      e.currentTarget.innerHTML = `${icon.timer(16)} ${timer ? timer + 's' : 'Off'}`;
    };

    async function startCam() {
      stopCam();
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: facing, width: { ideal: 1440 }, height: { ideal: 1920 } }, audio: false });
        video.srcObject = stream;
        video.style.transform = facing === 'user' ? 'scaleX(-1)' : '';
        $('#shoot', cap).disabled = false;
      } catch {
        $('#hint', cap).innerHTML = 'Camera unavailable here — upload a full-body photo instead.';
        $('#shoot', cap).disabled = true;
        $('#shoot', cap).style.opacity = 0.3;
      }
    }
    $('#flip', cap).onclick = () => { facing = facing === 'user' ? 'environment' : 'user'; startCam(); };
    $('#shoot', cap).onclick = async () => {
      if (!stream) return;
      for (let n = timer; n > 0; n--) {
        const cd = document.createElement('div');
        cd.className = 'countdown';
        cd.textContent = n;
        $('.viewport', cap).appendChild(cd);
        await new Promise((r) => setTimeout(r, 1000));
        cd.remove();
      }
      frame = im.normalise(video, { mirror: facing === 'user' });
      stopCam();
      stepWaist();
    };
    if (navigator.mediaDevices?.getUserMedia) startCam();
    else $('#hint', cap).textContent = 'Camera unavailable — upload a full-body photo instead.';
  }

  /* ---- step 2: mark the waist ---- */
  function stepWaist() {
    const src = frame.toDataURL('image/jpeg', 0.9);
    cap.innerHTML = `
      <div class="viewport">
        <img class="still" src="${src}" alt="" />
        <div class="dim-above" id="dimA"></div><div class="dim-below" id="dimB"></div>
        <div class="waist" id="line"><span>WAIST</span></div>
        <div class="top"><button class="icon-btn glass" id="x">${icon.close(20)}</button><span class="eyebrow" style="color:#fff">Mark your waist</span><span style="width:40px"></span></div>
        <div class="hint" style="top:auto;bottom:16px">Drag the line to where your top meets your bottoms</div>
      </div>
      <div class="controls" style="grid-template-columns:1fr 1fr;gap:10px">
        <button class="btn ghost" id="retake">Retake</button>
        <button class="btn primary" id="next">${type === 'base' ? 'Save' : 'Next'}</button>
      </div>`;
    const vp = $('.viewport', cap), line = $('#line', cap);
    const place = () => {
      line.style.top = `${waist * 100}%`;
      const keep = type === 'bottom';
      $('#dimA', cap).style.cssText = `top:0;height:${waist * 100}%;${keep ? '' : 'display:none'}`;
      $('#dimB', cap).style.cssText = `top:${waist * 100}%;bottom:0;${keep || type === 'base' ? 'display:none' : ''}`;
    };
    place();
    const move = (e) => {
      const r = vp.getBoundingClientRect();
      waist = Math.min(0.8, Math.max(0.25, (e.clientY - r.top) / r.height));
      place();
    };
    line.onpointerdown = (e) => { line.setPointerCapture(e.pointerId); line.onpointermove = move; };
    line.onpointerup = () => { line.onpointermove = null; };
    $('#x', cap).onclick = exit;
    $('#retake', cap).onclick = stepCamera;
    $('#next', cap).onclick = async () => {
      if (type === 'base') {
        await db.setting('base', { img: await im.canvasToBlob(frame), waist, createdAt: Date.now() });
        toast('Base photo saved');
        stopCam();
        go('#/me');
        return;
      }
      stepDetails();
    };
  }

  /* ---- step 3: details ---- */
  async function stepDetails() {
    cap.remove();
    document.body.classList.remove('nav-hidden');
    const blob = await im.canvasToBlob(frame);
    const preview = { id: `preview-${uid()}`, img: blob, waist, type, createdAt: Date.now() };
    const pimg = await imgFor(preview);
    let color = type === 'top' ? im.dominantColor(pimg, waist * 0.45, waist * 0.85) : im.dominantColor(pimg, waist + 0.08, waist + 0.3);
    const cats = type === 'top' ? TOP_CATS : BOTTOM_CATS;
    let category = cats[0];

    view.innerHTML = `
      <div class="topbar"><button class="icon-btn" id="back">${icon.back(22)}</button><span class="eyebrow">New ${type}</span><span style="width:40px"></span></div>
      <div style="display:grid;grid-template-columns:120px 1fr;gap:16px;align-items:center;margin-top:10px">
        <div class="card"><div class="ph" style="${zoneStyle(preview)}"></div></div>
        <div><div class="eyebrow">Detected colour</div>
          <div style="display:flex;align-items:center;gap:10px;margin-top:10px"><input type="color" id="color" value="${color}" style="width:38px;height:38px;border:0;background:none;padding:0" /><span class="h-md" id="cname">${colorName(color)}</span></div>
        </div>
      </div>
      <div class="field"><label>Name</label><input class="input" id="name" placeholder="e.g. ${colorName(color)} ${category.replace(/s$/, '')}" /></div>
      <div class="field"><label>Category</label><div class="chips">${cats.map((c, i) => `<button class="chip ${i ? '' : 'on'}" data-c="${c}">${c}</button>`).join('')}</div></div>
      <div class="field"><label>Notes (optional)</label><input class="input" id="notes" placeholder="Fits loose, needs a belt…" /></div>
      <div class="spacer"></div>
      <button class="btn primary block" id="save">${icon.check(18)} Save to closet</button>`;
    $('#back', view).onclick = () => { document.body.classList.add('nav-hidden'); view.innerHTML = ''; document.body.appendChild(cap); stepWaist(); };
    let colorTouched = false;
    $('#color', view).oninput = (e) => { colorTouched = true; color = e.target.value; $('#cname', view).textContent = colorName(color); };
    // Cut the garment out right away: shows a product-shot preview and reads
    // the colour from the garment itself (not the arms or background).
    const thumb = $('.ph', view);
    thumb.classList.add('loading');
    const prep = addCut(preview).then(async () => {
      thumb.classList.remove('loading');
      if (!preview.cut) return;
      thumb.style.cssText = zoneStyle(preview);
      if (colorTouched) return;
      color = im.averageColor(await im.loadImage(preview.cut));
      $('#color', view).value = color;
      $('#cname', view).textContent = colorName(color);
      $('#name', view).placeholder = `e.g. ${colorName(color)} ${category.replace(/s$/, '')}`;
    });
    $$('[data-c]', view).forEach((b) => (b.onclick = () => {
      category = b.dataset.c;
      $$('[data-c]', view).forEach((x) => x.classList.toggle('on', x === b));
      $('#name', view).placeholder = `e.g. ${colorName(color)} ${category.replace(/s$/, '')}`;
    }));
    $('#save', view).onclick = async (e) => {
      const btn = e.currentTarget;
      btn.disabled = true;
      btn.innerHTML = `${icon.spark(18)} Cutting out your photo…`;
      await prep;
      const item = {
        id: uid(), type, category, waist, img: blob, owned: true, createdAt: Date.now(),
        mask: preview.mask, cut: preview.cut, segV: preview.segV,
        color, colorName: colorName(color),
        name: $('#name', view).value.trim() || `${colorName(color)} ${category.replace(/s$/, '')}`,
        notes: $('#notes', view).value.trim(),
      };
      await db.put('items', item);
      await load();
      toast(`Added to ${type}s`);
      go(`#/item/${item.id}`);
    };
  }

  stepCamera();
}

/* ============================================================
   Item detail
   ============================================================ */
async function itemView(view, _q, id) {
  const item = itemById(id);
  if (!item) return go('#/');
  view.className = 'view bleed';
  const others = item.type === 'top' ? bottoms() : tops();
  const inFits = state.fits.filter((f) => f.topId === id || f.bottomId === id);
  const zoomY = item.type === 'top' ? item.waist * 0.6 : item.waist + (1 - item.waist) * 0.4;

  view.innerHTML = `
    <div class="pd-media ${item.cut ? 'product' : ''}">
      ${item.cut ? `<img id="cut" class="pd-cut" src="${urlFor(item, 'cut')}" alt="${esc(item.name)}" />` : ''}
      <img id="photo" class="${item.cut ? 'hidden' : ''}" src="${urlFor(item)}" alt="${esc(item.name)} worn" style="transform-origin:50% ${zoomY * 100}%" />
      <div class="pd-bar">
        <button class="icon-btn glass" id="back" aria-label="Back">${icon.back(20)}</button>
        <button class="icon-btn glass" id="fav" aria-label="Favourite" style="${item.fav ? 'background:#fff;color:#000' : ''}">${icon.heart(20)}</button>
      </div>
      <div class="dots"><button class="on" data-z="0" aria-label="${item.cut ? 'Product' : 'Full photo'}"></button><button data-z="1" aria-label="${item.cut ? 'On you' : 'Zoom'}"></button></div>
    </div>
    <div style="padding:0 16px">
      <div class="pd-head">
        <h1 class="h-lg">${esc(item.name)}</h1>
        <div class="price">${item.price ? money(item.price) : ''}</div>
      </div>
      <div class="muted">${esc(item.category)}${item.store ? ` · ${esc(item.store)}` : ''}${item.owned === false ? ' · <span style="color:var(--accent)">Wishlist</span>' : ''}</div>
      ${item.notes ? `<p class="small muted" style="margin:10px 0 0">${esc(item.notes)}</p>` : ''}
      <div class="boxes" style="margin-top:20px">
        <div class="box"><span class="eyebrow">Type</span><div class="val">${item.type}</div></div>
        <div class="box"><span class="eyebrow">Colour</span><div class="val sm">${esc(item.colorName || '—')}<span class="swatch" style="background:${item.color || '#333'}"></span></div></div>
      </div>
      <div class="spacer"></div>
      <a class="btn primary block" href="#/studio?${item.type}=${item.id}">${icon.studio(18)} Style it</a>
      ${item.owned === false ? `<div class="btn-row" style="margin-top:10px">
        ${item.link ? `<a class="btn ghost" href="${esc(item.link)}" target="_blank" rel="noopener">${icon.link(16)} Store</a>` : ''}
        <button class="btn ghost" id="bought">${icon.check(16)} I bought it</button></div>` : ''}

      ${others.length ? `<div class="section">
        <div class="section-head"><h2 class="h-md">Pairs with</h2><span class="link">${others.length} fits</span></div>
        <div class="rail" id="pairs" style="gap:10px"></div></div>` : ''}

      ${inFits.length ? `<div class="section">
        <div class="section-head"><h2 class="h-md">In your fits</h2><span class="link">${inFits.length}</span></div>
        <div class="grid">${inFits.map(fitCard).join('')}</div></div>` : ''}

      <div class="divider"></div>
      <button class="btn ghost block" id="del" style="color:#ff6b6b;border-color:#3a2424">${icon.trash(16)} Remove from closet</button>
    </div>`;

  $('#back', view).onclick = () => (history.length > 1 ? history.back() : go('#/'));
  $$('[data-z]', view).forEach((b) => (b.onclick = () => {
    $$('[data-z]', view).forEach((x) => x.classList.toggle('on', x === b));
    const second = b.dataset.z === '1';
    if (item.cut) {
      $('#cut', view).classList.toggle('hidden', second);
      $('#photo', view).classList.toggle('hidden', !second);
      $('.pd-media', view).classList.toggle('product', !second);
    } else $('#photo', view).style.transform = second ? 'scale(1.9)' : '';
  }));
  $('#fav', view).onclick = async (e) => {
    item.fav = !item.fav;
    await db.put('items', item);
    e.currentTarget.style.cssText = item.fav ? 'background:#fff;color:#000' : '';
    toast(item.fav ? 'Added to favourites' : 'Removed from favourites');
  };
  $('#bought', view)?.addEventListener('click', async () => {
    item.owned = true;
    await db.put('items', item);
    await load();
    toast('Moved to your closet');
    itemView(view, _q, id);
  });
  $('#del', view).onclick = async () => {
    const msg = inFits.length ? `Remove "${item.name}" and the ${inFits.length} fit(s) that use it?` : `Remove "${item.name}"?`;
    if (!confirm(msg)) return;
    await db.del('items', id);
    for (const f of inFits) await db.del('fits', f.id);
    await load();
    toast('Removed');
    go('#/');
  };
  bindFitCards(view);

  // "Pairs with": live mini-composites with every opposite piece.
  const rail = $('#pairs', view);
  if (rail) {
    for (const o of others.slice(0, 12)) {
      const [t, b] = item.type === 'top' ? [item, o] : [o, item];
      const a = document.createElement('a');
      a.href = `#/studio?top=${t.id}&bottom=${b.id}`;
      a.style.cssText = 'flex:0 0 auto;width:108px';
      a.innerHTML = `<div style="border-radius:12px;overflow:hidden;background:var(--surface-2);aspect-ratio:3/4"></div><div class="small muted" style="margin-top:6px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(o.name)}</div>`;
      rail.appendChild(a);
      renderFit(t, b, null, 216).then((c) => { c.style.cssText = 'width:100%;height:100%;display:block'; a.firstChild.appendChild(c); });
    }
  }
}

/* ============================================================
   Studio — the mixer
   ============================================================ */
async function studioView(view, query) {
  view.className = 'view bleed';
  if (!tops().length || !bottoms().length) {
    view.className = 'view';
    view.innerHTML = `<div class="topbar"><h1 class="h-lg">Studio</h1></div>
      <div class="empty"><h2 class="h-md">Need one of each</h2>
      <p>Add at least one top and one bottom, and Studio will put them together on you.</p>
      <div class="btn-row"><a class="btn ${tops().length ? 'ghost' : 'primary'}" href="#/add?type=top">Add top</a><a class="btn ${bottoms().length ? 'ghost' : 'primary'}" href="#/add?type=bottom">Add bottom</a></div>
      <button class="btn dark block" id="demo" style="margin-top:10px">${icon.spark(18)} Load demo closet</button></div>`;
    $('#demo', view).onclick = loadDemo;
    return;
  }

  const editing = query.fit ? state.fits.find((f) => f.id === query.fit) : null;
  const last = (await db.setting('studio')) || {};
  const s = {
    topId: editing?.topId || query.top || last.topId,
    bottomId: editing?.bottomId || query.bottom || last.bottomId,
    adjust: { dx: 0, dy: 0, scale: 1, ...(editing?.adjust || {}) },
    showAdjust: false,
  };
  if (!itemById(s.topId)) s.topId = tops()[0].id;
  if (!itemById(s.bottomId)) s.bottomId = bottoms()[0].id;

  s.zone = query.bottom && !query.top ? 'bottom' : 'top';
  const pickRail = (list, key) => list.map((i) =>
    `<button class="pick ${i.id === s[key] ? 'on' : ''}" data-${key === 'topId' ? 'top-id' : 'bottom-id'}="${i.id}" style="${zoneStyle(i)}" aria-label="${esc(i.name)}">${i.owned === false ? '<i></i>' : ''}</button>`).join('');
  const outfitRow = (kind) => `<a class="row" id="row-${kind}"><div class="rthumb"></div><div class="rbody"><div class="rsub">${kind === 'top' ? 'Top' : 'Bottom'}</div><div class="rname"></div><div class="rsub cat"></div></div><span class="rarrow">${icon.right(18)}</span></a>`;

  view.innerHTML = `
    <div class="stage" id="stage">
      <canvas id="cv" width="768" height="1024"></canvas>
      <div class="stage-top">
        <div class="seg"><button data-zone="top" class="${s.zone === 'top' ? 'on' : ''}">Tops</button><button data-zone="bottom" class="${s.zone === 'bottom' ? 'on' : ''}">Bottoms</button></div>
      </div>
      <div class="stage-tools">
        <button class="icon-btn glass" id="shuffle" aria-label="Shuffle">${icon.shuffle(20)}</button>
        <button class="icon-btn glass" id="adj" aria-label="Adjust fit">${icon.sliders(20)}</button>
      </div>
      <div class="vrail" id="vrail"></div>
      <div class="stage-copy">
        <div class="eyebrow">${editing ? 'Editing · ' + esc(editing.name) : 'Today’s fit'}</div>
        <h1 id="tName"></h1>
        <p id="bName"></p>
      </div>
      <button class="btn primary stage-save" id="save">${icon.check(16)} ${editing ? 'Update fit' : 'Save fit'}</button>
    </div>
    <div style="padding:0 16px">
      <div class="adjust hidden" id="adjPanel">
        <div class="rowx"><span class="eyebrow">Up/Down</span><input type="range" min="-90" max="90" step="1" data-a="dy" /></div>
        <div class="rowx"><span class="eyebrow">Left/Rt</span><input type="range" min="-70" max="70" step="1" data-a="dx" /></div>
        <div class="rowx"><span class="eyebrow">Size</span><input type="range" min="0.85" max="1.15" step="0.005" data-a="scale" /></div>
        <button class="btn sm ghost" id="reset">Reset alignment</button>
      </div>
      <div class="section" style="margin-top:18px">
        <div class="section-head"><h2 class="h-md">The outfit</h2><span class="link">Swipe the photo to change</span></div>
        <div class="rows">${outfitRow('top')}${outfitRow('bottom')}</div>
      </div>
    </div>`;

  const renderRail = () => {
    $('#vrail', view).innerHTML = s.zone === 'top' ? pickRail(tops(), 'topId') : pickRail(bottoms(), 'bottomId');
    $$('[data-top-id]', view).forEach((b) => (b.onclick = () => { s.topId = b.dataset.topId; draw(); }));
    $$('[data-bottom-id]', view).forEach((b) => (b.onclick = () => { s.bottomId = b.dataset.bottomId; draw(); }));
  };
  const setZone = (z) => {
    if (s.zone === z) return;
    s.zone = z;
    $$('[data-zone]', view).forEach((x) => x.classList.toggle('on', x.dataset.zone === z));
    renderRail();
  };
  $$('[data-zone]', view).forEach((b) => (b.onclick = () => setZone(b.dataset.zone)));
  renderRail();

  const cv = $('#cv', view);
  const ctx = cv.getContext('2d');
  let drawToken = 0;
  async function draw() {
    const t = itemById(s.topId), b = itemById(s.bottomId);
    const token = ++drawToken;
    const [ti, bi, tm, bm] = await Promise.all([imgFor(t), imgFor(b), maskFor(t), maskFor(b)]);
    if (token !== drawToken) return;
    im.compose(ctx, ti, bi, { topWaist: t.waist, bottomWaist: b.waist, topMask: tm, bottomMask: bm, adjust: s.adjust });
    $('#tName', view).textContent = t.name;
    $('#bName', view).textContent = `with ${b.name}${t.owned === false || b.owned === false ? ' · incl. wishlist' : ''}`;
    for (const [kind, it] of [['top', t], ['bottom', b]]) {
      const row = $(`#row-${kind}`, view);
      row.href = `#/item/${it.id}`;
      $('.rthumb', row).style.cssText = zoneStyle(it);
      $('.rname', row).textContent = it.name;
      $('.cat', row).textContent = `${it.category} · ${it.colorName || ''}${it.price ? ' · ' + money(it.price) : ''}`;
    }
    $$('[data-top-id]', view).forEach((x) => x.classList.toggle('on', x.dataset.topId === s.topId));
    $$('[data-bottom-id]', view).forEach((x) => x.classList.toggle('on', x.dataset.bottomId === s.bottomId));
    $$('[data-a]', view).forEach((r) => (r.value = s.adjust[r.dataset.a]));
    db.setting('studio', { topId: s.topId, bottomId: s.bottomId });
  }
  const step = (kind, dir) => {
    const list = kind === 'top' ? tops() : bottoms();
    const key = kind + 'Id';
    const i = list.findIndex((x) => x.id === s[key]);
    s[key] = list[(i + dir + list.length) % list.length].id;
    setZone(kind);
    const chip = $(`[data-${kind}-id="${s[key]}"]`, view);
    chip?.parentElement.scrollTo({ top: chip.offsetTop - chip.parentElement.clientHeight / 2 + chip.clientHeight / 2, behavior: 'smooth' });
    draw();
  };
  $('#shuffle', view).onclick = () => {
    s.topId = tops()[Math.floor(Math.random() * tops().length)].id;
    s.bottomId = bottoms()[Math.floor(Math.random() * bottoms().length)].id;
    draw();
  };
  $('#adj', view).onclick = (e) => {
    s.showAdjust = !s.showAdjust;
    $('#adjPanel', view).classList.toggle('hidden', !s.showAdjust);
    e.currentTarget.style.cssText = s.showAdjust ? 'background:#fff;color:#000' : '';
  };
  $$('[data-a]', view).forEach((r) => (r.oninput = () => { s.adjust[r.dataset.a] = +r.value; draw(); }));
  $('#reset', view).onclick = () => { s.adjust = { dx: 0, dy: 0, scale: 1 }; draw(); };

  // swipe the upper/lower half of the stage
  const stage = $('#stage', view);
  let start = null;
  stage.addEventListener('pointerdown', (e) => { start = { x: e.clientX, y: e.clientY }; });
  stage.addEventListener('pointerup', (e) => {
    if (!start) return;
    const dx = e.clientX - start.x, dy = e.clientY - start.y;
    if (Math.abs(dx) > 40 && Math.abs(dx) > Math.abs(dy)) {
      const r = stage.getBoundingClientRect();
      const b = itemById(s.bottomId);
      step((start.y - r.top) / r.height < b.waist ? 'top' : 'bottom', dx < 0 ? 1 : -1);
    }
    start = null;
  });

  $('#save', view).onclick = () => saveFitSheet(s, editing);
  draw();
}

function saveFitSheet(s, editing) {
  let folderId = editing?.folderId ?? state.folders[0]?.id ?? null;
  const t = itemById(s.topId), b = itemById(s.bottomId);
  const { el, close } = sheet(`
    <h3 class="h-md">${editing ? 'Update fit' : 'Save fit'}</h3>
    <div class="field"><label>Name</label><input class="input" id="fname" value="${esc(editing?.name || '')}" placeholder="Fit ${pad2(state.fits.length + 1)}" /></div>
    <div class="field"><label>Folder</label><div class="chips" id="fchips"></div></div>
    <div class="spacer"></div>
    <div class="rows">
      <div class="row"><div class="rthumb" style="${zoneStyle(t)}"></div><div class="rbody"><div class="rname">${esc(t.name)}</div><div class="rsub">Top · ${esc(t.category)}</div></div></div>
      <div class="row"><div class="rthumb" style="${zoneStyle(b)}"></div><div class="rbody"><div class="rname">${esc(b.name)}</div><div class="rsub">Bottom · ${esc(b.category)}</div></div></div>
    </div>
    <div class="spacer"></div>
    <button class="btn primary block" id="ok">${icon.check(18)} ${editing ? 'Update' : 'Save'}</button>`);
  const chips = () => {
    $('#fchips', el).innerHTML = state.folders.map((f) => `<button class="chip ${f.id === folderId ? 'on' : ''}" data-f="${f.id}">${esc(f.name)}</button>`).join('') +
      `<button class="chip add" id="newf">+ New</button>`;
    $$('[data-f]', el).forEach((c) => (c.onclick = () => { folderId = c.dataset.f; chips(); }));
    $('#newf', el).onclick = async () => {
      const name = prompt('Folder name (e.g. Date night)');
      if (!name?.trim()) return;
      const f = await newFolder(name.trim());
      folderId = f.id;
      chips();
    };
  };
  chips();
  $('#ok', el).onclick = async () => {
    const thumb = await im.canvasToBlob(await renderFit(t, b, s.adjust, 600));
    const fit = {
      ...(editing || { id: uid(), createdAt: Date.now(), worn: [] }),
      name: $('#fname', el).value.trim() || `Fit ${pad2(state.fits.length + 1)}`,
      topId: t.id, bottomId: b.id, adjust: { ...s.adjust }, folderId, thumb, updatedAt: Date.now(),
    };
    await db.put('fits', fit);
    await load();
    close();
    const folder = state.folders.find((f) => f.id === folderId);
    toast(`Saved to ${folder ? folder.name : 'Fits'}`);
    if (editing) go(folderId ? `#/folder/${folderId}` : '#/fits');
  };
}

async function newFolder(name) {
  const f = { id: uid(), name, createdAt: Date.now(), order: Date.now() };
  await db.put('folders', f);
  await load();
  return f;
}

/* ============================================================
   Fits & folders
   ============================================================ */
function fitCard(f) {
  return `<button class="card" data-fit="${f.id}">
    <div class="ph full" style="background-image:url('${urlFor(f, 'thumb')}')"></div>
    ${f.worn?.length ? `<span class="badge">Worn ×${f.worn.length}</span>` : ''}
    <div class="meta"><div class="name">${esc(f.name)}</div><div class="sub">${esc(itemById(f.topId)?.name || '')}</div></div>
  </button>`;
}
function bindFitCards(root) {
  $$('[data-fit]', root).forEach((b) => (b.onclick = () => fitSheet(state.fits.find((f) => f.id === b.dataset.fit))));
}

function fitSheet(fit) {
  const t = itemById(fit.topId), b = itemById(fit.bottomId);
  const lastWorn = fit.worn?.length ? new Date(fit.worn[fit.worn.length - 1]).toLocaleDateString(undefined, { month: 'short', day: 'numeric' }) : null;
  const { el, close } = sheet(`
    <div style="display:grid;grid-template-columns:132px 1fr;gap:16px">
      <img src="${urlFor(fit, 'thumb')}" alt="" style="border-radius:14px;aspect-ratio:3/4;object-fit:cover;width:100%" />
      <div>
        <div class="eyebrow">${esc(state.folders.find((f) => f.id === fit.folderId)?.name || 'Unsorted')}</div>
        <h3 class="h-lg" style="font-size:22px;margin-top:8px">${esc(fit.name)}</h3>
        <p class="small muted">${fit.worn?.length ? `Worn ${fit.worn.length}× · last ${lastWorn}` : 'Not worn yet'}</p>
        <button class="btn sm primary" id="wear">${icon.check(14)} Wear today</button>
      </div>
    </div>
    <div class="rows" style="margin-top:14px">
      ${[['Top', t], ['Bottom', b]].map(([k, it]) => it ? `<a class="row" href="#/item/${it.id}"><div class="rthumb" style="${zoneStyle(it)}"></div><div class="rbody"><div class="rname">${esc(it.name)}</div><div class="rsub">${k} · ${esc(it.category)}${it.owned === false ? ' · Wishlist' : ''}</div>${it.price ? `<div class="rprice">${money(it.price)}</div>` : ''}</div>${icon.right(18)}</a>` : '').join('')}
    </div>
    <div class="field"><label>Move to folder</label><div class="chips">${state.folders.map((f) => `<button class="chip ${f.id === fit.folderId ? 'on' : ''}" data-mv="${f.id}">${esc(f.name)}</button>`).join('')}</div></div>
    <div class="spacer"></div>
    <div class="btn-row"><button class="btn ghost" id="del" style="color:#ff6b6b">${icon.trash(16)}</button><a class="btn dark" style="flex:3" href="#/studio?fit=${fit.id}">${icon.edit(16)} Edit in studio</a></div>`);
  $$('a', el).forEach((a) => a.addEventListener('click', close));
  $('#wear', el).onclick = async () => {
    fit.worn = [...(fit.worn || []), Date.now()];
    await db.put('fits', fit);
    await load();
    close();
    toast('Logged — looking good');
    render();
  };
  $$('[data-mv]', el).forEach((c) => (c.onclick = async () => {
    fit.folderId = c.dataset.mv;
    await db.put('fits', fit);
    await load();
    close();
    toast(`Moved to ${c.textContent}`);
    render();
  }));
  $('#del', el).onclick = async () => {
    if (!confirm(`Delete "${fit.name}"?`)) return;
    await db.del('fits', fit.id);
    await load();
    close();
    render();
  };
}

function folderCard(f, fits) {
  const thumbs = fits.slice(0, 4);
  return `<a class="folder" href="#/folder/${f.id}">
    <div class="collage">${thumbs.length ? thumbs.map((x) => `<div style="background-image:url('${urlFor(x, 'thumb')}')"></div>`).join('') : `<div style="display:grid;place-items:center;color:var(--dim)">${icon.folder(28)}</div>`}</div>
    <div class="fmeta"><span class="h-md">${esc(f.name)}</span><span class="small muted">${fits.length}</span></div>
  </a>`;
}

async function fitsView(view) {
  const tab = state.fitsTab;
  const unsorted = state.fits.filter((f) => !state.folders.some((x) => x.id === f.folderId));
  view.innerHTML = `
    <div class="topbar"><h1 class="h-lg">Fits</h1><a class="icon-btn" href="#/studio" aria-label="New fit">${icon.plus(22)}</a></div>
    <div class="seg full" style="margin-top:12px"><button data-ft="folders" class="${tab === 'folders' ? 'on' : ''}">Folders</button><button data-ft="all" class="${tab === 'all' ? 'on' : ''}">All fits · ${state.fits.length}</button></div>
    <div class="spacer"></div>
    ${tab === 'folders' ? `<div class="folders">
        ${state.folders.map((f) => folderCard(f, state.fits.filter((x) => x.folderId === f.id))).join('')}
        ${unsorted.length ? folderCard({ id: 'unsorted', name: 'Unsorted' }, unsorted) : ''}
        <button class="folder new" id="newf">${icon.plus(26)}<span class="h-md">New folder</span></button>
      </div>`
      : state.fits.length ? `<div class="grid">${state.fits.map(fitCard).join('')}</div>`
      : `<div class="empty"><h2 class="h-md">No fits yet</h2><p>Mix a top and bottom in Studio, then save it here.</p><a class="btn primary" href="#/studio">Open studio</a></div>`}`;
  $$('[data-ft]', view).forEach((b) => (b.onclick = () => { state.fitsTab = b.dataset.ft; fitsView(view); }));
  $('#newf', view)?.addEventListener('click', async () => {
    const name = prompt('Folder name (e.g. Church, Gym, Date night)');
    if (name?.trim()) { await newFolder(name.trim()); fitsView(view); }
  });
  bindFitCards(view);
}

async function folderView(view, _q, id) {
  const folder = id === 'unsorted' ? { id, name: 'Unsorted' } : state.folders.find((f) => f.id === id);
  if (!folder) return go('#/fits');
  const fits = id === 'unsorted' ? state.fits.filter((f) => !state.folders.some((x) => x.id === f.folderId)) : state.fits.filter((f) => f.folderId === id);
  view.innerHTML = `
    <div class="topbar"><a class="icon-btn" href="#/fits">${icon.back(22)}</a>${id !== 'unsorted' ? `<button class="icon-btn" id="menu" aria-label="Folder options">${icon.dots(22)}</button>` : ''}</div>
    <div class="eyebrow" style="margin-top:8px">Folder · ${fits.length} fits</div>
    <h1 class="h-xl" style="margin-top:8px">${esc(folder.name)}</h1>
    <div class="spacer"></div>
    ${fits.length ? `<div class="grid">${fits.map(fitCard).join('')}</div>`
      : `<div class="empty"><p>Nothing in ${esc(folder.name)} yet. Build a fit in Studio and save it here.</p><a class="btn primary" href="#/studio">Open studio</a></div>`}`;
  bindFitCards(view);
  $('#menu', view)?.addEventListener('click', () => {
    const { el, close } = sheet(`<h3 class="h-md">${esc(folder.name)}</h3><div class="spacer"></div>
      <div class="btn-row"><button class="btn ghost" id="ren">${icon.edit(16)} Rename</button><button class="btn ghost" id="rm" style="color:#ff6b6b">${icon.trash(16)} Delete</button></div>
      <p class="small muted">Deleting a folder keeps its fits — they move to Unsorted.</p>`);
    $('#ren', el).onclick = async () => {
      const name = prompt('Rename folder', folder.name);
      if (!name?.trim()) return;
      await db.put('folders', { ...folder, name: name.trim() });
      await load(); close(); render();
    };
    $('#rm', el).onclick = async () => {
      if (!confirm(`Delete folder "${folder.name}"?`)) return;
      await db.del('folders', folder.id);
      await load(); close(); go('#/fits');
    };
  });
}

/* ============================================================
   Shop — put store clothes on your body
   ============================================================ */
const shop = { product: null, baseKey: null, zone: 'top', pos: null, mode: 'wish', cat: null };
const shopCat = () => { const list = shop.zone === 'top' ? TOP_CATS : BOTTOM_CATS; return list.includes(shop.cat) ? shop.cat : list[0]; };

async function shopView(view) {
  const base = await db.setting('base');
  const bases = [
    ...(base ? [{ key: 'base', label: 'Base', rec: { id: 'base', ...base, type: 'base' } }] : []),
    ...state.items.filter((i) => i.owned !== false).map((i) => ({ key: i.id, label: i.name, rec: i })),
  ];
  if (!bases.some((b) => b.key === shop.baseKey)) shop.baseKey = bases[0]?.key || null;
  const wish = state.items.filter((i) => i.owned === false);
  const total = wish.reduce((a, i) => a + (Number(i.price) || 0), 0);

  view.innerHTML = `
    <div class="topbar"><h1 class="h-lg">Shop</h1><span class="eyebrow">Try before you buy</span></div>
    <div class="notice" style="margin-top:12px"><span class="dot"></span>Screenshot any piece from a store, drop it on your photo, then mix it with what you own.</div>
    <div class="spacer"></div>
    <div id="editor"></div>
    <div class="section">
      <div class="section-head"><h2 class="h-md">Wishlist</h2><span class="link">${wish.length} pieces</span></div>
      ${wish.length ? `<div class="rows">${wish.map((i) => `<a class="row" href="#/item/${i.id}"><div class="rthumb" style="${zoneStyle(i)}"></div><div class="rbody"><div class="rname">${esc(i.name)}</div><div class="rsub">${esc(i.store || i.category)}</div>${i.price ? `<div class="rprice">${money(i.price)}</div>` : ''}</div>${icon.dots(18)}</a>`).join('')}</div>
        <div class="totals"><div><span>Pieces</span><span>${wish.length}</span></div><div class="grand"><span>Total</span><b>${money(total)}</b></div></div>
        <div class="spacer"></div><a class="btn primary block" href="#/studio">Mix wishlist with my closet</a>`
      : '<p class="muted small">Pieces you try on and save land here, with a running total.</p>'}
    </div>`;

  const ed = $('#editor', view);
  if (!bases.length) {
    ed.innerHTML = `<div class="empty"><h2 class="h-md">First, a photo of you</h2><p>Take a base photo (plain fitted clothes) or add a closet item to try things on.</p>
      <a class="btn primary" href="#/add?type=base">${icon.camera(18)} Take base photo</a>
      <button class="btn dark block" id="demo" style="margin-top:10px">${icon.spark(18)} Load demo closet</button></div>`;
    $('#demo', ed).onclick = loadDemo;
    return;
  }
  if (!shop.product) {
    ed.innerHTML = `<button class="drop" id="drop">${icon.image(30)}<strong>Add a product photo</strong><span class="small">Screenshots on a plain background work best — we cut it out for you.</span></button>
      <button class="btn dark block" id="demoP" style="margin-top:10px">${icon.spark(18)} Try a demo product</button>`;
    const setProduct = async (blob) => {
      const img = await im.loadImage(blob);
      shop.product = im.cutout(img);
      shop.pos = null;
      shopView(view);
    };
    $('#drop', ed).onclick = async () => { const f = await pickFile(); if (f) setProduct(f); };
    $('#demoP', ed).onclick = async () => setProduct(await demoFile('product.jpg'));
    return;
  }

  const baseRec = bases.find((b) => b.key === shop.baseKey).rec;
  const baseImg = await imgFor(baseRec);
  const P = shop.product;
  const defaultPos = (zone) => {
    const w = baseRec.waist ?? 0.5;
    const width = zone === 'top' ? 0.56 : 0.5;
    const h = (width * im.FRAME_W * P.height) / P.width;
    const cy = zone === 'top' ? (w * im.FRAME_H + 0.2 * im.FRAME_H) / 2 + 10 : w * im.FRAME_H + h / 2 - 10;
    return { x: im.FRAME_W / 2, y: cy, s: width, r: 0 };
  };
  shop.pos ||= defaultPos(shop.zone);

  ed.innerHTML = `
    <div class="tryon" id="tryon"><canvas id="tc" width="${im.FRAME_W}" height="${im.FRAME_H}"></canvas>
      <div class="tip"><div class="seg"><button data-z="top" class="${shop.zone === 'top' ? 'on' : ''}">Top</button><button data-z="bottom" class="${shop.zone === 'bottom' ? 'on' : ''}">Bottom</button></div></div>
      <button class="icon-btn glass" id="clear" style="position:absolute;top:12px;right:12px" aria-label="Remove product">${icon.close(18)}</button>
    </div>
    <div class="adjust">
      <div class="rowx"><span class="eyebrow">Size</span><input type="range" id="sz" min="0.2" max="1.1" step="0.005" value="${shop.pos.s}" /></div>
      <div class="rowx"><span class="eyebrow">Rotate</span><input type="range" id="rot" min="-25" max="25" step="0.5" value="${shop.pos.r}" /></div>
      <p class="small muted" style="margin:0">Drag the piece to position it. Pinch or scroll to resize.</p>
    </div>
    <div class="picker"><span class="eyebrow">On photo</span><div class="rail">${bases.map((b) => `<button class="pick ${b.key === shop.baseKey ? 'on' : ''}" data-base="${b.key}" style="background-image:url('${urlFor(b.rec)}');background-size:cover;background-position:center" aria-label="${esc(b.label)}"></button>`).join('')}</div></div>
    <div class="field"><label>Category</label><div class="chips">${(shop.zone === 'top' ? TOP_CATS : BOTTOM_CATS).map((c) => `<button class="chip ${c === shopCat() ? 'on' : ''}" data-pc="${c}">${c}</button>`).join('')}</div></div>
    <div class="field"><label>Name</label><input class="input" id="pn" placeholder="${shop.zone === 'top' ? 'Orange Graphic Hoodie' : 'Wide Leg Trousers'}" /></div>
    <div class="btn-row"><div class="field"><label>Store</label><input class="input" id="ps" placeholder="Store" /></div><div class="field"><label>Price</label><input class="input" id="pp" inputmode="decimal" placeholder="$0" /></div></div>
    <div class="field"><label>Link (optional)</label><input class="input" id="pl" placeholder="https://" /></div>
    <div class="spacer"></div>
    <div class="options">
      <button class="option ${shop.mode === 'wish' ? 'on' : ''}" data-mode="wish"><span class="tick">${icon.check(12)}</span><div class="t">Wishlist</div><div class="d">Keep it separate. Mix it with your closet before you decide.</div></button>
      <button class="option ${shop.mode === 'own' ? 'on' : ''}" data-mode="own"><span class="tick">${icon.check(12)}</span><div class="t">Bought it</div><div class="d">Add straight to your closet as a ${shop.zone}.</div></button>
    </div>
    <div class="spacer"></div>
    <button class="btn primary block" id="psave">Save try-on</button>`;

  const tc = $('#tc', ed), tctx = tc.getContext('2d');
  const draw = () => {
    tctx.clearRect(0, 0, tc.width, tc.height);
    tctx.drawImage(baseImg, 0, 0, tc.width, tc.height);
    const { x, y, s, r } = shop.pos;
    const w = s * im.FRAME_W, h = (w * P.height) / P.width;
    tctx.save();
    tctx.translate(x, y);
    tctx.rotate((r * Math.PI) / 180);
    tctx.shadowColor = 'rgba(0,0,0,0.35)';
    tctx.shadowBlur = 18;
    tctx.drawImage(P, -w / 2, -h / 2, w, h);
    tctx.restore();
  };
  draw();

  // drag + pinch
  const box = $('#tryon', ed);
  const pts = new Map();
  let last = null;
  const toFrame = (e) => { const r = box.getBoundingClientRect(); return { x: ((e.clientX - r.left) / r.width) * im.FRAME_W, y: ((e.clientY - r.top) / r.height) * im.FRAME_H }; };
  box.onpointerdown = (e) => { if (e.target.closest('button')) return; box.setPointerCapture(e.pointerId); pts.set(e.pointerId, toFrame(e)); last = null; };
  box.onpointermove = (e) => {
    if (!pts.has(e.pointerId)) return;
    const prev = pts.get(e.pointerId), cur = toFrame(e);
    pts.set(e.pointerId, cur);
    if (pts.size === 1) { shop.pos.x += cur.x - prev.x; shop.pos.y += cur.y - prev.y; }
    else if (pts.size === 2) {
      const [a, b] = [...pts.values()];
      const d = Math.hypot(a.x - b.x, a.y - b.y);
      if (last) shop.pos.s = Math.min(1.1, Math.max(0.2, shop.pos.s * (d / last)));
      last = d;
      $('#sz', ed).value = shop.pos.s;
    }
    draw();
  };
  box.onpointerup = box.onpointercancel = (e) => { pts.delete(e.pointerId); last = null; };
  box.onwheel = (e) => { e.preventDefault(); shop.pos.s = Math.min(1.1, Math.max(0.2, shop.pos.s * (e.deltaY > 0 ? 0.97 : 1.03))); $('#sz', ed).value = shop.pos.s; draw(); };
  $('#sz', ed).oninput = (e) => { shop.pos.s = +e.target.value; draw(); };
  $('#rot', ed).oninput = (e) => { shop.pos.r = +e.target.value; draw(); };
  $$('[data-z]', ed).forEach((b) => (b.onclick = () => { shop.zone = b.dataset.z; shop.pos = defaultPos(shop.zone); shopView(view); }));
  $$('[data-base]', ed).forEach((b) => (b.onclick = () => { shop.baseKey = b.dataset.base; shopView(view); }));
  $$('[data-mode]', ed).forEach((b) => (b.onclick = () => { shop.mode = b.dataset.mode; $$('[data-mode]', ed).forEach((x) => x.classList.toggle('on', x === b)); }));
  $$('[data-pc]', ed).forEach((b) => (b.onclick = () => { shop.cat = b.dataset.pc; $$('[data-pc]', ed).forEach((x) => x.classList.toggle('on', x === b)); }));
  $('#clear', ed).onclick = () => { shop.product = null; shopView(view); };
  $('#psave', ed).onclick = async (e) => {
    e.currentTarget.disabled = true;
    e.currentTarget.textContent = 'Saving…';
    const color = im.dominantColor(P, 0.3, 0.7);
    const item = {
      id: uid(), type: shop.zone, waist: baseRec.waist ?? 0.5, img: await im.canvasToBlob(tc),
      owned: shop.mode === 'own', createdAt: Date.now(), color, colorName: colorName(color),
      category: shopCat(),
      name: $('#pn', ed).value.trim() || `${colorName(color)} ${shop.zone === 'top' ? 'Top' : 'Bottom'}`,
      store: $('#ps', ed).value.trim(), price: parseFloat($('#pp', ed).value.replace(/[^\d.]/g, '')) || null,
      link: /^https?:\/\//.test($('#pl', ed).value.trim()) ? $('#pl', ed).value.trim() : '',
    };
    await db.put('items', item);
    await load();
    shop.product = null;
    toast(item.owned ? 'Added to your closet' : 'Saved to wishlist');
    go(`#/studio?${item.type}=${item.id}`);
  };
}

/* ============================================================
   Me
   ============================================================ */
async function meView(view) {
  const base = await db.setting('base');
  const baseRec = base ? { id: 'base', ...base } : null;
  view.innerHTML = `
    <div class="topbar"><h1 class="h-lg">Me</h1></div>
    <div class="stats" style="margin-top:12px">
      <div class="stat"><b>${state.items.filter((i) => i.owned !== false).length}</b><span class="eyebrow">Pieces</span></div>
      <div class="stat"><b>${state.fits.length}</b><span class="eyebrow">Fits</span></div>
      <div class="stat"><b>${tops().length * bottoms().length}</b><span class="eyebrow">Possible</span></div>
    </div>
    <div class="section">
      <div class="section-head"><h2 class="h-md">Base photo</h2><span class="link">Used in Shop</span></div>
      <div style="display:grid;grid-template-columns:110px 1fr;gap:16px;align-items:center">
        <div class="card"><div class="ph full" style="${baseRec ? `background-image:url('${urlFor(baseRec)}')` : ''}"></div></div>
        <div><p class="small muted" style="margin-top:0">A photo of you in plain, fitted clothes. Store pieces get placed on it.</p>
        <a class="btn sm ${baseRec ? 'ghost' : 'primary'}" href="#/add?type=base">${icon.camera(14)} ${baseRec ? 'Retake' : 'Take photo'}</a></div>
      </div>
    </div>
    <div class="section">
      <h2 class="h-md">Shoot like a pro</h2>
      <ol class="steps" style="margin-top:14px">
        <li>Prop your phone at waist height, ~2.5 m away. Don't move it between shots.</li>
        <li>Use the 10s timer and stand in the outline — feet on the same spot.</li>
        <li>Turn on the ghost to line up with your last photo.</li>
        <li>Same pose, same lighting, plain wall behind you.</li>
        <li>Tuck or untuck the same way so the waist line stays put.</li>
      </ol>
    </div>
    <div class="divider"></div>
    <button class="btn dark block" id="demo">${icon.spark(18)} Load demo closet</button>
    <button class="btn ghost block" id="wipe" style="margin-top:10px;color:#ff6b6b;border-color:#3a2424">${icon.trash(16)} Erase everything</button>
    <p class="small muted" style="text-align:center;margin-top:18px">Your photos never leave this device.</p>`;
  $('#demo', view).onclick = loadDemo;
  $('#wipe', view).onclick = async () => {
    if (!confirm('Erase all clothes, fits, folders and photos from this device?')) return;
    await db.clear();
    await db.setting('seeded', true);
    for (const [i, n] of DEFAULT_FOLDERS.entries()) await db.put('folders', { id: uid(), name: n, createdAt: Date.now() + i, order: i });
    await load();
    toast('Closet erased');
    render();
  };
}

/* ============================================================
   Demo data & boot
   ============================================================ */
/* Demo closet: real studio-mannequin photos, pre-processed by scripts/build-demo.cjs
   (photo + person mask + garment cut-out per item, so it loads instantly). */
const DEMO = {
  sources: { him: 0.47, tee: 0.418 },
  tops: [
    { src: 'him', name: 'Black Trucker Jacket', category: 'Outerwear' },
    { src: 'tee', name: 'Charcoal T-Shirt', category: 'T-Shirts' },
  ],
  bottoms: [
    { src: 'him', name: 'Washed Baggy Jeans', category: 'Jeans' },
    { src: 'tee', name: 'Grey Straight Jeans', category: 'Jeans' },
  ],
  fits: [
    ['Night out', 'Black Trucker Jacket', 'Washed Baggy Jeans', 'Going Out'],
    ['Class day', 'Charcoal T-Shirt', 'Grey Straight Jeans', 'School'],
    ['Easy Sunday', 'Charcoal T-Shirt', 'Washed Baggy Jeans', 'Church'],
    ['Layered up', 'Black Trucker Jacket', 'Grey Straight Jeans', 'School'],
  ],
};
const demoFile = async (name) => (await fetch(`demo/${name}`)).blob();

async function loadDemo() {
  toast('Hanging up the demo closet…');
  for (const i of state.items.filter((x) => x.demo)) await db.del('items', i.id);
  for (const f of state.fits.filter((x) => x.demo)) await db.del('fits', f.id);
  const now = Date.now();
  const made = { top: [], bottom: [] };
  let n = 0;
  for (const [type, list] of [['bottom', DEMO.bottoms], ['top', DEMO.tops]]) {
    for (const d of list) {
      const cut = await demoFile(`${d.src}-${type}.cut.png`);
      const color = im.averageColor(await im.loadImage(cut));
      const item = {
        id: uid(), type, name: d.name, category: d.category, waist: DEMO.sources[d.src], owned: true, demo: true,
        color, colorName: colorName(color), img: await demoFile(`${d.src}.jpg`), mask: await demoFile(`${d.src}.mask.png`),
        cut, segV: SEG_VERSION, createdAt: now + n++,
      };
      await db.put('items', item);
      made[type].push(item);
    }
  }
  await db.setting('base', { img: await demoFile('tee.jpg'), waist: DEMO.sources.tee, createdAt: now });
  await load();
  const folder = (name) => state.folders.find((f) => f.name === name)?.id ?? null;
  const T = (name) => made.top.find((i) => i.name === name), B = (name) => made.bottom.find((i) => i.name === name);
  for (const [i, [name, t, b, f]] of DEMO.fits.entries()) {
    const thumb = await im.canvasToBlob(await renderFit(T(t), B(b), null, 600));
    await db.put('fits', { id: uid(), name, topId: T(t).id, bottomId: B(b).id, adjust: { dx: 0, dy: 0, scale: 1 }, folderId: folder(f), thumb, createdAt: now + 100 + i, worn: [], demo: true });
  }
  await load();
  toast('Demo closet ready');
  location.hash === '#/' ? render() : go('#/');
}

async function boot() {
  if (!(await db.setting('seeded'))) {
    for (const [i, n] of DEFAULT_FOLDERS.entries()) await db.put('folders', { id: uid(), name: n, createdAt: Date.now() + i, order: i });
    await db.setting('seeded', true);
  }
  await load();
  window.addEventListener('hashchange', render);
  render();
  // First launch: start with the demo closet so the app is never empty. Upgrades swap
  // the old drawn-mannequin demo for the real-photo one.
  if ((await db.setting('demoV')) !== 2) {
    const fresh = !(await db.setting('demoV')) && !state.items.length;
    if (fresh || state.items.some((i) => i.demo)) await loadDemo();
    await db.setting('demoV', 2);
  }
  if (isNative) setupAndroid();
  else if ('serviceWorker' in navigator && location.protocol !== 'file:') navigator.serviceWorker.register('sw.js').catch(() => {});
}

/* ---------- Android (Capacitor) ---------- */
const Cap = window.Capacitor;
const isNative = !!Cap?.isNativePlatform?.();

function setupAndroid() {
  document.documentElement.classList.add('native');
  const App = Cap.Plugins?.App;
  if (!App) return;
  // Hardware back: close an open sheet → leave the camera → go back a screen → exit from home.
  App.addListener('backButton', () => {
    const scrim = $('.scrim');
    if (scrim) return scrim.click();
    const capture = $('.capture #x');
    if (capture) return capture.click();
    const atHome = ['', '#', '#/'].includes(location.hash);
    if (atHome) App.exitApp();
    else if (history.length > 1) history.back();
    else go('#/');
  });
}

boot();
