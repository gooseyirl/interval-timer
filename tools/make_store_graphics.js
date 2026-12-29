// Draws the Play icon (512x512) and feature graphic (1024x500) into PLAY_DIR.
// Usage: node tools/make_store_graphics.js android/play   (needs Playwright)
// The stopwatch matches res/drawable/ic_launcher_foreground.xml.
const { chromium } = require('playwright');
const path = require('path');

const WATCH = `
<path fill="#34D399" d="M48,28h12v6h-12z"/>
<path fill="none" stroke="#34D399" stroke-width="6" d="M54,37a20,20 0,1 1,0 40a20,20 0,1 1,0 -40z"/>
<path fill="#FBBF24" d="M54,57L54,43A14,14 0,0 1,68 57Z"/>
<path fill="none" stroke="#FFFFFF" stroke-linecap="round" stroke-width="4" d="M54,57L54,44"/>`;

const ICON = `<html><body style="margin:0"><svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="18 18 72 72">
<rect width="108" height="108" fill="#141A22"/>${WATCH}</svg></body></html>`;

const FEATURE = `<html><body style="margin:0;width:1024px;height:500px;background:#141A22;
display:flex;align-items:center;justify-content:center;gap:56px;font-family:sans-serif">
<svg width="300" height="300" viewBox="18 18 72 72">${WATCH}</svg>
<div style="color:#fff">
<div style="font-size:84px;font-weight:800;line-height:1">Interval<br>Timer</div>
<div style="font-size:34px;color:#B4BECB;margin-top:24px">Beep. Buzz. Next set.</div>
</div></body></html>`;

(async () => {
  const out = process.argv[2];
  const b = await chromium.launch();
  let page = await b.newPage({ viewport: { width: 512, height: 512 } });
  await page.setContent(ICON);
  await page.screenshot({ path: path.join(out, 'ic_launcher_512.png') });
  page = await b.newPage({ viewport: { width: 1024, height: 500 } });
  await page.setContent(FEATURE);
  await page.screenshot({ path: path.join(out, 'feature_graphic.png') });
  await b.close();
})();
