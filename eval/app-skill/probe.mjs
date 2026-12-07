// Hidden behaviour probes for the Tasks app. Usage: node probe.mjs <project-dir> <out.json>
import { chromium } from 'playwright';
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';

const [proj, out] = process.argv.slice(2);
const dist = path.join(proj, 'build/kotlin-webpack/js/developmentExecutable');
const index = path.join(proj, 'src/jsMain/resources/index.html');
const server = http.createServer((req, res) => {
  const p = decodeURIComponent(new URL(req.url, 'http://x').pathname);
  const file = path.join(dist, p);
  if (p !== '/' && file.startsWith(dist) && fs.existsSync(file) && fs.statSync(file).isFile()) {
    res.writeHead(200, { 'content-type': p.endsWith('.js') ? 'text/javascript' : 'application/octet-stream' });
    return fs.createReadStream(file).pipe(res);
  }
  res.writeHead(200, { 'content-type': 'text/html' }); fs.createReadStream(index).pipe(res);
});
await new Promise(r => server.listen(0, r));
const base = `http://localhost:${server.address().port}`;
const browser = await chromium.launch();
const results = {};
const errors = [];
const sleep = ms => new Promise(r => setTimeout(r, ms));

async function fresh(url = '/') {
  const page = await browser.newPage();
  page.on('pageerror', e => errors.push(String(e.message).slice(0, 200)));
  await page.goto(base + url);
  return page;
}
const tid = (page, id) => page.locator(`[data-testid="${id}"]`);
const titles = async page => (await tid(page, 'task-title').allInnerTexts()).map(s => s.trim());
const ready = async page => { await tid(page, 'task').first().waitFor({ timeout: 8000 }); };
async function check(name, weight, fn) {
  try { await fn(); results[name] = { pass: true, weight }; }
  catch (e) { results[name] = { pass: false, weight, why: String(e.message).split('\n')[0].slice(0, 200) }; }
}
function expect(cond, msg) { if (!cond) throw new Error(msg); }

await check('loads', 1, async () => {
  const page = await fresh();
  await tid(page, 'loading').first().waitFor({ timeout: 3000 });
  await ready(page);
  expect(JSON.stringify(await titles(page)) === JSON.stringify(['Write the launch post', 'Book the venue']), 'initial titles: ' + await titles(page));
  expect(await tid(page, 'loading').count() === 0 || !(await tid(page, 'loading').first().isVisible()), 'loading still visible');
  await page.close();
});

await check('add', 1, async () => {
  const page = await fresh(); await ready(page);
  await tid(page, 'new-title').fill('Order badges');
  await tid(page, 'add').click(); await sleep(200);
  const t = await titles(page);
  expect(t.length === 3 && t[2] === 'Order badges', 'after add: ' + t);
  expect((await tid(page, 'new-title').inputValue()) === '', 'input not cleared');
  expect((await tid(page, 'remaining').innerText()).trim() === '3 left', 'remaining: ' + await tid(page, 'remaining').innerText());
  await page.close();
});

await check('validation', 1, async () => {
  const page = await fresh(); await ready(page);
  await tid(page, 'new-title').fill('   ');
  await tid(page, 'add').click(); await sleep(200);
  expect((await titles(page)).length === 2, 'blank task was added');
  expect((await tid(page, 'title-error').innerText()).includes('Title is required'), 'no error shown');
  await tid(page, 'new-title').fill('Real one'); await tid(page, 'add').click(); await sleep(200);
  expect((await tid(page, 'title-error').count()) === 0 || !(await tid(page, 'title-error').first().isVisible()), 'error not hidden after add');
  await page.close();
});

await check('toggle', 1, async () => {
  const page = await fresh(); await ready(page);
  await tid(page, 'toggle').nth(1).click(); await sleep(200);
  expect((await tid(page, 'remaining').innerText()).trim() === '1 left', 'remaining after toggle: ' + await tid(page, 'remaining').innerText());
  expect(await tid(page, 'toggle').nth(1).isChecked(), 'checkbox not checked');
  await tid(page, 'toggle').nth(1).click(); await sleep(200);
  expect((await tid(page, 'remaining').innerText()).trim() === '2 left', 'remaining after untoggle');
  await page.close();
});

await check('delete', 1, async () => {
  const page = await fresh(); await ready(page);
  await tid(page, 'delete').first().click(); await sleep(200);
  expect(JSON.stringify(await titles(page)) === JSON.stringify(['Book the venue']), 'after delete: ' + await titles(page));
  expect((await tid(page, 'remaining').innerText()).trim() === '1 left', 'remaining after delete');
  await page.close();
});

// Row-local UI state must follow its row when an earlier row is removed (needs keyed state).
await check('expand-survives-delete', 2, async () => {
  const page = await fresh(); await ready(page);
  await tid(page, 'new-title').fill('Third'); await tid(page, 'add').click(); await sleep(200);
  await tid(page, 'expand').nth(1).click(); await sleep(200);
  const notes = async () => (await tid(page, 'notes').allInnerTexts()).map(s => s.trim()).filter(Boolean);
  expect(JSON.stringify(await notes()) === JSON.stringify(['Two quotes so far; need a third.']), 'expand shows: ' + await notes());
  await tid(page, 'delete').first().click(); await sleep(300);
  const rows = tid(page, 'task');
  expect((await titles(page))[0] === 'Book the venue', 'wrong row deleted');
  expect(await rows.nth(0).locator('[data-testid="notes"]').count() > 0 && await rows.nth(0).locator('[data-testid="notes"]').first().isVisible(), 'Book the venue lost its expanded notes');
  const third = rows.nth(1).locator('[data-testid="notes"]');
  expect((await third.count()) === 0 || !(await third.first().isVisible()), 'expanded state moved to another row');
  await page.close();
});

await check('filters', 1, async () => {
  const page = await fresh(); await ready(page);
  await tid(page, 'toggle').first().click(); await sleep(150);
  await tid(page, 'filter-open').click(); await sleep(300);
  expect(new URL(page.url()).search === '?filter=open', 'url after filter-open: ' + page.url());
  expect(JSON.stringify(await titles(page)) === JSON.stringify(['Book the venue']), 'open filter: ' + await titles(page));
  await tid(page, 'filter-done').click(); await sleep(300);
  expect(JSON.stringify(await titles(page)) === JSON.stringify(['Write the launch post']), 'done filter: ' + await titles(page));
  await tid(page, 'filter-all').click(); await sleep(300);
  expect((await titles(page)).length === 2, 'all filter');
  const direct = await fresh('/?filter=open'); await ready(direct);
  expect(JSON.stringify(await titles(direct)) === JSON.stringify(['Write the launch post', 'Book the venue']), 'direct /?filter=open: ' + await titles(direct));
  await direct.close(); await page.close();
});

await check('detail', 1, async () => {
  const page = await fresh(); await ready(page);
  await page.evaluate(() => { window.__noReload = true; });
  await tid(page, 'task-title').nth(1).click();
  await tid(page, 'detail-title').waitFor({ timeout: 5000 });
  expect(new URL(page.url()).pathname === '/tasks/t2', 'url: ' + page.url());
  expect(await page.evaluate(() => window.__noReload === true), 'full page reload');
  expect((await tid(page, 'detail-title').innerText()).trim() === 'Book the venue', 'detail title');
  const direct = await fresh('/tasks/t2');
  await tid(direct, 'detail-title').waitFor({ timeout: 8000 });
  expect((await tid(direct, 'detail-title').innerText()).trim() === 'Book the venue', 'direct detail title');
  expect((await direct.content()).includes('Two quotes so far'), 'direct detail notes');
  await direct.close(); await page.close();
});

await browser.close(); server.close();
const built = fs.existsSync(path.join(dist, 'app.js'));
const score = (built ? 1 : 0) + Object.values(results).reduce((s, r) => s + (r.pass ? r.weight : 0), 0);
fs.writeFileSync(out, JSON.stringify({ built, score, results, pageErrors: [...new Set(errors)].slice(0, 10) }, null, 2));
console.log(score, JSON.stringify(Object.fromEntries(Object.entries(results).map(([k, v]) => [k, v.pass]))));
