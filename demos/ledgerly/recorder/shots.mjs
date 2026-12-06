import { chromium } from 'playwright';
const out = process.argv[2];
const only = process.argv[3];
const base = 'http://localhost:4300';
const browser = await chromium.launch();
const ctx = await browser.newContext({ viewport: { width: 1600, height: 940 }, deviceScaleFactor: 1 });
const r = await ctx.request.post(base + '/__demo/session');
const c = r.headers()['set-cookie'].split(';')[0].split('=');
await ctx.addCookies([{ name: c[0], value: c[1], url: base }]);
const page = await ctx.newPage();
page.on('pageerror', e => console.log('pageerror', e.message));
page.on('console', m => { if (m.type() === 'error') console.log('console', m.text()); });
for (const [name, path] of [['stage','/stage'],['dashboard','/app/dashboard'],['invoices','/app/invoices'],['insights','/app/insights'],['new','/app/invoices/new'],['reports','/app/reports'],['collections','/app/collections'],['preview','/preview'],['handoff','/handoff?device=desk'],['login','/login?next=%2Fapp%2Fdashboard']]) {
  if (only && only !== name) continue;
  await page.goto(base + path);
  await page.waitForTimeout(2600);
  await page.screenshot({ path: `${out}/${name}.png` });
}
await browser.close();
