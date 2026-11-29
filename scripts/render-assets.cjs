// Renders the source images for @capacitor/assets (icon + splash) from the
// StyleMe hanger mark. Run: node scripts/render-assets.cjs && npx capacitor-assets generate --android
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');

const BG = '#0a0a0a';
const mark = (stroke = '#f3f3f3') => `
  <path d="M256 120a34 34 0 1 1 34 34c-17 0-34 10-34 27v14" fill="none" stroke="${stroke}" stroke-width="22" stroke-linecap="round"/>
  <path d="M256 195 98 318a20 20 0 0 0 12 36h292a20 20 0 0 0 12-36z" fill="none" stroke="${stroke}" stroke-width="22" stroke-linejoin="round"/>
  <circle cx="380" cy="392" r="26" fill="#ff5a1f"/>`;

const svg = (size, body) => `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${size} ${size}">${body}</svg>`;

const files = {
  // Legacy square icon: full-bleed dark background with the mark.
  'icon-only.png': [1024, svg(1024, `<rect width="1024" height="1024" fill="${BG}"/><g transform="translate(112 112) scale(1.5625)">${mark()}</g>`)],
  // Adaptive icon foreground: mark inside the 66% safe zone, transparent.
  'icon-foreground.png': [1024, svg(1024, `<g transform="translate(232 222) scale(1.09)">${mark()}</g>`)],
  'icon-background.png': [1024, svg(1024, `<rect width="1024" height="1024" fill="${BG}"/>`)],
  // Splash: small centred mark + wordmark on black.
  'splash.png': [2732, svg(2732, `<rect width="2732" height="2732" fill="${BG}"/>
     <g transform="translate(1110 1000) scale(1.0)">${mark()}</g>
     <text x="1366" y="1640" text-anchor="middle" fill="#f3f3f3" font-family="JetBrains Mono, monospace" font-weight="700" font-size="120" letter-spacing="12">STYLEME</text>`)],
};
files['splash-dark.png'] = files['splash.png'];

(async () => {
  const out = path.join(__dirname, '..', 'assets');
  fs.mkdirSync(out, { recursive: true });
  const browser = await chromium.launch();
  const page = await browser.newPage();
  for (const [name, [size, markup]] of Object.entries(files)) {
    await page.setViewportSize({ width: size, height: size });
    await page.setContent(`<html><body style="margin:0;background:transparent">${markup}</body></html>`);
    await page.screenshot({ path: path.join(out, name), omitBackground: true, clip: { x: 0, y: 0, width: size, height: size } });
    console.log('rendered', name);
  }
  await browser.close();
})();
