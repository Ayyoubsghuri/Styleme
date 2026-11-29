// Builds the real-photo demo closet in www/demo/ from full-body source photos.
//
//   node scripts/build-demo.cjs <source-dir>
//
// Source photos and their waist lines are listed in SOURCES below. For each one the
// script runs the app's own pipeline in headless Chromium (normalise → MediaPipe
// segmentation → garment cut-out) and writes:
//   www/demo/<id>.jpg        the 768×1024 photo the app mixes
//   www/demo/<id>.mask.png   person mask
//   www/demo/<id>-<type>.cut.png  product shot for each garment taken from that photo
// plus the demo product used by Shop. Needs Playwright (preinstalled in CI images).
const { chromium } = require('playwright');
const http = require('http');
const fs = require('fs');
const path = require('path');

const root = path.join(__dirname, '..', 'www');
const outDir = path.join(root, 'demo');
const src = process.argv[2];
if (!src) { console.error('usage: node scripts/build-demo.cjs <source-dir>'); process.exit(1); }

// waist = where top meets bottom, as a fraction of the 768×1024 frame height.
const SOURCES = [
  { id: 'him', file: 'him.jpg', waist: 0.47 },
  { id: 'tee', file: 'tee.jpg', waist: 0.418 },
];
const PRODUCT = { id: 'product', file: 'her-top.jpg' };

const types = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.css': 'text/css', '.wasm': 'application/wasm', '.json': 'application/json' };
const server = http.createServer((req, res) => {
  const p = path.join(root, decodeURIComponent(req.url.split('?')[0]).replace(/\/$/, '/index.html'));
  fs.readFile(p, (err, data) => {
    if (err) { res.writeHead(404); return res.end(); }
    res.writeHead(200, { 'content-type': types[path.extname(p)] || 'application/octet-stream' });
    res.end(data);
  });
});

(async () => {
  await new Promise((r) => server.listen(0, r));
  const base = `http://localhost:${server.address().port}/`;
  fs.mkdirSync(outDir, { recursive: true });
  const browser = await chromium.launch();
  const page = await browser.newPage();
  page.on('pageerror', (e) => console.error('page error:', e.message));
  await page.goto(base + 'index.html');
  const dataUrl = (f) => 'data:image/jpeg;base64,' + fs.readFileSync(path.join(src, f)).toString('base64');
  const save = (name, url) => fs.writeFileSync(path.join(outDir, name), Buffer.from(url.split(',')[1], 'base64'));

  for (const s of SOURCES) {
    const r = await page.evaluate(async ({ url, waist }) => {
      const im = await import('./js/imaging.js');
      const img = im.normalise(await im.loadImage(url), { fit: 'contain' });
      const seg = await im.segment(img);
      if (!seg) throw new Error('segmentation failed');
      const cut = (type) => im.garmentCutout(img, type, waist, { mask: seg.person, clothes: seg.clothes }).toDataURL('image/png');
      return { photo: img.toDataURL('image/jpeg', 0.9), mask: seg.person.toDataURL('image/png'), top: cut('top'), bottom: cut('bottom') };
    }, { url: dataUrl(s.file), waist: s.waist });
    save(`${s.id}.jpg`, r.photo);
    save(`${s.id}.mask.png`, r.mask);
    save(`${s.id}-top.cut.png`, r.top);
    save(`${s.id}-bottom.cut.png`, r.bottom);
    console.log('built', s.id);
  }

  // Shop demo product: the garment on white, like a store listing.
  const product = await page.evaluate(async (url) => {
    const im = await import('./js/imaging.js');
    const img = im.normalise(await im.loadImage(url), { fit: 'contain' });
    const seg = await im.segment(img);
    const cut = im.garmentCutout(img, 'top', 1, { mask: seg.person, clothes: seg.clothes, size: 640 });
    const c = im.makeCanvas(640, 640); const x = c.getContext('2d');
    x.fillStyle = '#fff'; x.fillRect(0, 0, 640, 640); x.drawImage(cut, 0, 0);
    return c.toDataURL('image/jpeg', 0.9);
  }, dataUrl(PRODUCT.file));
  save(`${PRODUCT.id}.jpg`, product);
  console.log('built product');
  await browser.close();
  server.close();
})().catch((e) => { console.error(e); process.exit(1); });
