import { startServer, Recorder, SINGLE, endCard } from './lib.mjs';

const server = await startServer();
const rec = await new Recorder('05-suspense-error-boundaries', server.base).open();
try {
  await rec.title('Summon 0.9 · Suspense & Error Boundaries', 'Loading and failure states|*that stay in their lane*',
    'Each widget suspends on its own data. A failure is caught by its `ErrorBoundary`, not your whole page.');
  await rec.startCapture();
  await rec.wait(2400);
  await fetch(server.base + '/__demo/forecast-outage', { method: 'POST' });
  await rec.window('app', { ...SINGLE, src: '/app/reports' });
  const app = await rec.waitFrame('app', '[data-skeleton]');
  await rec.hideTitle();
  await rec.caption('Suspense', 'Each widget shows a skeleton until its own data arrives');
  await rec.wait(900);
  await rec.glide(1100, 640, 900);
  await app.waitForSelector('[data-widget-error]');
  await rec.wait(600);
  await rec.caption('Error boundary', 'The forecast service failed. Only its card falls back');
  const err = app.locator('[data-widget-error]');
  await rec.wait(1600);
  await rec.caption('Error boundary', 'Everything else on the page keeps working');
  await rec.moveTo(app.locator('text=Lumen Health').first(), 900);
  await rec.wait(1300);
  await rec.caption('Reset', 'reset() retries just that widget');
  await rec.click(app.locator('[data-retry]'));
  await rec.wait(2600);
  await rec.caption('Suspense', 'Refetching suspends each widget again, independently');
  await rec.click(app.locator('[data-refresh]'));
  await rec.wait(3200);
  await rec.caption('SSR', 'Same API on the JVM: fallbacks render on the server and hydrate cleanly');
  await rec.glide(1500, 700, 1200);
  await rec.wait(2400);
  await endCard(rec, 'Suspense & *ErrorBoundary*');
  console.log(await rec.stopAndEncode());
} finally {
  server.stop();
}
