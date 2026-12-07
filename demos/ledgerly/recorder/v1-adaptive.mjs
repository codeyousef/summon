import { startServer, Recorder, endCard } from './lib.mjs';

const server = await startServer('wasmJs', 4301);
const rec = await new Recorder('01-adaptive-ui', server.base).open();
const net = [];
let lastSpec = null;
let logging = false;
rec.page.on('requestfinished', async request => {
  if (!logging || !['fetch', 'xhr'].includes(request.resourceType())) return;
  const url = new URL(request.url());
  const response = await request.response();
  const timing = request.timing();
  const sizes = await request.sizes().catch(() => ({ responseBodySize: 0 }));
  if (url.pathname.startsWith('/api/adaptive')) {
    try { lastSpec = JSON.parse(await response.text()); } catch {}
  }
  net.unshift({ method: request.method(), path: url.pathname, status: response.status(), ms: Math.max(1, Math.round(timing.responseEnd)), size: sizes.responseBodySize });
  await rec.stage('net', JSON.stringify(net.slice(0, 12)));
});

async function act(app, id) {
  const tool = app.locator(`[data-tool="${id}"] .tool-main`);
  if (await tool.count()) return rec.click(tool, { ms: 500, pause: 60 });
  await rec.click(app.locator('[data-overflow]'), { ms: 500, pause: 60 });
  await rec.wait(250);
  const item = app.locator(`[data-menu-item="${id}"]`);
  if (await item.count()) return rec.click(item, { ms: 380, pause: 60 });
  // Opening the menu recomposed the toolbar and promoted the action: close the menu, use the button.
  await rec.click(app.locator('[data-overflow]'), { ms: 250, pause: 40 });
  await rec.click(tool, { ms: 450, pause: 60 });
}

try {
  await rec.title('Summon Adaptive', 'Stop slapping *chatbots*|on your app.',
    "Users don't want to prompt your UI. They want your UI to adapt to them.");
  await rec.startCapture();
  await rec.wait(2600);
  await rec.window('app', { x: 40, y: 36, w: 1440, h: 914, src: '/app/invoices' });
  await rec.stage('panel', 1500, 36, 380, 914);
  const app = await rec.waitFrame('app', '[data-tool]');
  await app.waitForSelector('table.tbl');
  await rec.wait(400);
  logging = true;
  await rec.hideTitle();
  await rec.caption('Summon Adaptive', 'Repeat a workflow: Filter → Sort → Export');
  const workflowStarted = Date.now();
  for (const id of ['filter.overdue', 'sort.highest', 'export.csv']) await act(app, id);
  await rec.wait(500);
  await rec.caption('Summon Adaptive', '0 API calls. 0 tokens. Pure Kotlin, on-device in WASM');
  await rec.fast(true);
  for (let rep = 0; rep < 2; rep++) {
    await app.locator('.view-chips .pill').first().click().catch(() => {});
    for (const id of ['filter.overdue', 'sort.highest', 'export.csv']) await act(app, id);
  }
  // StabilityGuard holds a reorder for 30 s after a change; the next interaction after that promotes.
  await rec.caption('Stability', 'Hysteresis waits before reordering, so buttons never jump mid-task');
  await rec.wait(Math.max(0, 31000 - (Date.now() - workflowStarted)));
  await act(app, 'filter.overdue');
  await app.waitForSelector('[data-tool="filter.overdue"]', { timeout: 10000 });
  await rec.fast(false);
  await rec.wait(800);
  const toolbar = await rec.box(app.locator('.toolbar'));
  await rec.stage('spot', Math.round(toolbar.x), Math.round(toolbar.y), 900, Math.round(toolbar.height), 'Your most-used actions, promoted out of overflow');
  await rec.caption('Stability', 'Pin a button to keep it exactly where it is');
  await rec.wait(1600);
  await rec.stage('spotOff');
  const pin = app.locator('[data-tool="export.csv"] .tool-pin');
  if (await pin.count()) await rec.click(pin, { ms: 700 });
  await rec.wait(900);
  if (await app.locator('[data-adaptive-routine]').count()) {
    await rec.caption('Routines', 'A repeated 3-step routine is detected locally');
    await rec.moveTo(app.locator('[data-adaptive-routine]'), 800);
    await rec.wait(2200);
  }
  await rec.caption('Command bar', 'Need something new? ⌘K, describe it once');
  await rec.glide(700, 640, 600);
  await rec.stage('keys', '⌘ K');
  await rec.page.keyboard.press('Control+K');
  await rec.wait(700);
  await rec.stage('keys', '');
  await app.waitForSelector('[data-adaptive-command-bar] input');
  await rec.click(app.locator('[data-adaptive-command-bar] input'), { ms: 400 });
  await rec.type('Remind overdue invoices over $500', 45);
  await rec.wait(300);
  await rec.page.keyboard.press('Enter');
  await rec.caption('Compiler', 'An LLM runs once, as a compiler, not as the runtime');
  await app.waitForSelector('[data-adaptive-command-bar]', { state: 'detached', timeout: 15000 });
  await rec.wait(300);
  if (lastSpec) await rec.stage('json', JSON.stringify(lastSpec.macro ?? lastSpec));
  await rec.wait(2600);
  await rec.stage('json', '');
  const macro = app.locator('.tool.macro').first();
  await rec.moveTo(macro, 700);
  await rec.caption('Compiler', 'Only registered, permission-checked actions: no generated HTML or JS');
  await rec.wait(2200);
  await rec.caption('Guardrails', 'Ask for something the app can’t do…');
  await rec.page.keyboard.press('Control+K');
  await rec.stage('keys', '⌘ K');
  await app.waitForSelector('[data-adaptive-command-bar] input');
  await rec.stage('keys', '');
  await rec.click(app.locator('[data-adaptive-command-bar] input'), { ms: 400 });
  await rec.type('Post this to Slack', 50);
  await rec.page.keyboard.press('Enter');
  await app.waitForSelector('[data-adaptive-command-bar] [role="alert"]', { timeout: 15000 });
  await rec.caption('Guardrails', 'No hallucinations. The request is logged to your backlog');
  await rec.wait(2600);
  await rec.page.keyboard.press('Escape');
  await rec.wait(400);
  await rec.caption('Deterministic', 'From now on the button runs as plain Kotlin. Zero tokens, forever');
  await rec.click(macro.locator('.tool-main'), { ms: 700 });
  await rec.wait(900);
  await rec.click(macro.locator('.tool-main'), { ms: 300 });
  await rec.wait(1500);
  const hud = await rec.box(app.locator('[data-hud]'));
  await rec.stage('spot', Math.round(hud.x), Math.round(hud.y), Math.round(hud.width), Math.round(hud.height), '');
  await rec.wait(1800);
  await rec.stage('spotOff');
  await rec.caption('Persistence', 'Reload: the personalised toolbar is restored for this user');
  await rec.stage('keys', 'F5');
  await rec.reload('app');
  await rec.wait(500);
  await rec.stage('keys', '');
  await rec.waitFrame('app', '.tool.macro');
  await rec.wait(2600);
  await endCard(rec, 'Adaptive UI *without the chatbot tax*');
  console.log(await rec.stopAndEncode());
} finally {
  server.stop();
}
