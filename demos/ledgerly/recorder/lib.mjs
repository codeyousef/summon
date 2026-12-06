// Recording rig: Ledgerly server + a 1920×1080 stage page captured through the CDP screencast.
import { chromium } from 'playwright';
import { spawn, execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '..');
export const OUT = process.env.LEDGERLY_OUT || path.join(root, 'build', 'videos');
const sleep = ms => new Promise(r => setTimeout(r, ms));

export async function startServer(variant = 'js', port = 4300) {
  const dist = path.join(root, 'build', 'dist', variant);
  // The stage page is part of the JS build; a WASM run serves it alongside as stage.js.
  if (variant !== 'js') fs.copyFileSync(path.join(root, 'build', 'dist', 'js', 'ledgerly.js'), path.join(dist, 'stage.js'));
  const bin = path.join(root, 'build', 'install', 'ledgerly-showcase-jvm', 'bin', 'ledgerly-showcase');
  const proc = spawn(bin, [String(port), dist], { stdio: ['ignore', 'pipe', 'pipe'] });
  proc.stdout.on('data', d => process.env.DEBUG && process.stdout.write('[server] ' + d));
  proc.stderr.on('data', d => process.env.DEBUG && process.stdout.write('[server] ' + d));
  const base = `http://localhost:${port}`;
  for (let i = 0; i < 120; i++) {
    try { if ((await fetch(base + '/ledgerly.js')).ok) break; } catch {}
    await sleep(250);
  }
  return { base, stop: () => proc.kill('SIGTERM') };
}

export class Recorder {
  constructor(name, base) { this.name = name; this.base = base; this.frames = []; this.marks = []; this.mouse = { x: 960, y: 600 }; }

  async open({ signedIn = true } = {}) {
    this.browser = await chromium.launch({ args: ['--font-render-hinting=none', '--disable-lcd-text'] });
    this.context = await this.browser.newContext({ viewport: { width: 1920, height: 1080 }, deviceScaleFactor: 1 });
    await this.context.request.post(this.base + '/__demo/reset');
    if (signedIn) {
      const r = await this.context.request.post(this.base + '/__demo/session');
      const [name, value] = r.headers()['set-cookie'].split(';')[0].split('=');
      await this.context.addCookies([{ name, value, url: this.base }]);
    }
    this.page = await this.context.newPage();
    this.page.on('pageerror', e => console.log(`[${this.name}] pageerror`, e.message));
    this.windows = {};
    this.page.on('framenavigated', async frame => {
      const id = Object.keys(this.windows).find(k => this.windows[k] === frame.name());
      if (!id || frame.url() === 'about:blank') return;
      const url = new URL(frame.url());
      await this.stage('url', id, url.pathname).catch(() => {});
      if (this.reveal?.has(id)) await this.stage('show', id).catch(() => {});
    });
    await this.page.goto(this.base + '/stage');
    await this.page.waitForFunction(() => window.ledgerly?.codes?.yousef?.summon?.ledgerly?.Stage);
    await this.page.evaluate(() => document.fonts.ready);
    return this;
  }

  /** Calls the Summon stage's exported control functions. */
  stage(fn, ...args) {
    return this.page.evaluate(([fn, args]) => window.ledgerly.codes.yousef.summon.ledgerly.Stage[fn](...args), [fn, args]);
  }

  /** Adds a framed browser window to the stage. */
  async window(id, o) {
    const name = o.name || id;
    this.windows[id] = name;
    if (o.revealOnLoad) (this.reveal ??= new Set()).add(id);
    await this.stage('window', id, o.x, o.y, o.w, o.h, o.src || 'about:blank', name, o.label || '', !!o.hidden);
  }

  async reload(id) { await this.frame(this.windows[id]).evaluate(() => 0); await this.frame(this.windows[id]).goto(this.frame(this.windows[id]).url()); }
  frame(name) { return this.page.frame({ name }); }
  async waitFrame(name, selector, timeout = 20000) {
    const deadline = Date.now() + timeout;
    while (Date.now() < deadline) {
      const f = this.frame(name);
      if (f) { try { await f.waitForSelector(selector, { timeout: 1000 }); return f; } catch {} }
      await sleep(100);
    }
    throw new Error(`frame ${name} never showed ${selector}`);
  }

  async startCapture() {
    this.cdp = await this.context.newCDPSession(this.page);
    this.cdp.on('Page.screencastFrame', async ({ data, metadata, sessionId }) => {
      this.frames.push({ t: metadata.timestamp, data });
      try { await this.cdp.send('Page.screencastFrameAck', { sessionId }); } catch {}
    });
    await this.cdp.send('Page.startScreencast', { format: 'jpeg', quality: 94, maxWidth: 1920, maxHeight: 1080, everyNthFrame: 1 });
    this.mark(1);
  }

  /** Playback speed from now on (2 = twice as fast). */
  mark(speed) { this.marks.push({ t: Date.now() / 1000, speed }); }
  async fast(on = true) { this.mark(on ? 2 : 1); await this.stage('speed', on); }

  async caption(kicker, text) { await this.stage('caption', kicker || '', text || ''); }
  async title(k, t, s) { await this.stage('title', k || '', t || '', s || ''); }
  async hideTitle() { await this.stage('hideTitle'); }
  wait(ms) { return sleep(ms); }

  async glide(x, y, ms = 650) {
    const from = { ...this.mouse };
    const steps = Math.max(12, Math.round(ms / 16));
    for (let i = 1; i <= steps; i++) {
      const p = i / steps;
      const e = p < .5 ? 4 * p * p * p : 1 - Math.pow(-2 * p + 2, 3) / 2;
      await this.page.mouse.move(from.x + (x - from.x) * e, from.y + (y - from.y) * e);
      await this.stage('cursor', from.x + (x - from.x) * e, from.y + (y - from.y) * e);
      await sleep(ms / steps);
    }
    this.mouse = { x, y };
  }

  async box(locator) {
    await locator.waitFor({ state: 'visible', timeout: 20000 });
    const b = await locator.boundingBox();
    return b;
  }

  async moveTo(locator, ms = 650, dx = 0.5, dy = 0.5) {
    const b = await this.box(locator);
    await this.glide(b.x + b.width * dx, b.y + b.height * dy, ms);
    return b;
  }

  async click(locator, { ms = 650, pause = 140 } = {}) {
    await this.moveTo(locator, ms);
    await sleep(pause);
    await this.stage('click');
    await this.page.mouse.down();
    await sleep(70);
    await this.page.mouse.up();
    await sleep(160);
  }

  async type(text, delay = 55) {
    for (const ch of text) {
      await this.page.keyboard.type(ch);
      await sleep(delay + Math.random() * 35);
    }
  }

  async drag(fromLocator, to, ms = 1400) {
    await this.moveTo(fromLocator, 600);
    await sleep(150);
    await this.page.mouse.down();
    await this.glide(this.mouse.x + 14, this.mouse.y + 6, 120);
    await this.glide(to.x, to.y, ms);
    await sleep(250);
    await this.page.mouse.up();
  }

  async keys(list, hold = 900) { await this.stage('keys', list.join(' ')); await sleep(hold); await this.stage('keys', ''); }

  async stopAndEncode() {
    await this.cdp.send('Page.stopScreencast');
    await sleep(200);
    await this.browser.close();
    return encode(this.name, this.frames, this.marks);
  }
}

function speedAt(marks, t) {
  let s = 1;
  for (const m of marks) if (m.t <= t) s = m.speed;
  return s;
}

export function encode(name, frames, marks) {
  const dir = path.join(OUT, '.frames', name);
  fs.rmSync(dir, { recursive: true, force: true });
  fs.mkdirSync(dir, { recursive: true });
  frames.sort((a, b) => a.t - b.t);
  const lines = ['ffconcat version 1.0'];
  frames.forEach((f, i) => {
    const file = path.join(dir, String(i).padStart(6, '0') + '.jpg');
    fs.writeFileSync(file, Buffer.from(f.data, 'base64'));
    const next = frames[i + 1]?.t ?? f.t + 1.2;
    const d = Math.max(0.001, (next - f.t) / speedAt(marks, f.t));
    lines.push(`file '${file}'`, `duration ${d.toFixed(4)}`);
  });
  lines.push(`file '${path.join(dir, String(frames.length - 1).padStart(6, '0') + '.jpg')}'`);
  const list = path.join(dir, 'list.ffconcat');
  fs.writeFileSync(list, lines.join('\n'));
  fs.mkdirSync(OUT, { recursive: true });
  const out = path.join(OUT, `${name}.mp4`);
  execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-safe', '0', '-f', 'concat', '-i', list,
    '-vf', 'fps=30,format=yuv420p', '-c:v', 'libx264', '-preset', 'slow', '-crf', '17', '-movflags', '+faststart', out]);
  fs.rmSync(dir, { recursive: true, force: true });
  return out;
}

/** Full-screen title card, held for [ms]. */
export async function titleCard(rec, k, t, s, ms = 2600) {
  await rec.title(k, t, s);
  await rec.wait(ms);
}

export const SINGLE = { x: 80, y: 36, w: 1760, h: 914 };

export async function endCard(rec, line) {
  await rec.caption(null);
  await rec.title('Summon 0.9', line, 'Kotlin Multiplatform UI · JVM SSR · JS · WASM');
  await rec.wait(3200);
}
