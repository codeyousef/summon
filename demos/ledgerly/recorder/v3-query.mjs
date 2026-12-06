import { startServer, Recorder, SINGLE, endCard } from './lib.mjs';

const server = await startServer();
const rec = await new Recorder('03-query-cache-network', server.base).open();
try {
  await rec.title('Summon 0.9 · Query cache & network layer', 'Fetch once. *Render instantly.*',
    '`rememberQuery` caches, dedupes and revalidates. `rememberMutation` invalidates. Every request passes a `NetworkInterceptor`.');
  await rec.startCapture();
  await rec.wait(2400);
  await rec.window('app', { ...SINGLE, src: '/app/insights' });
  const app = await rec.waitFrame('app', '[data-inspector]');
  await rec.hideTitle();
  await rec.caption('Query cache', 'Skeletons while three queries load');
  await app.waitForSelector('.insp-row >> nth=2');
  await rec.wait(800);
  await rec.moveTo(app.locator('[data-inspector]'), 900);
  await rec.caption('Deduplication', 'Two components read the customers query: one request');
  await rec.wait(2800);
  await rec.caption('Interceptors', 'The inspector itself is a NetworkInterceptor: it adds headers and timing');
  await rec.wait(2600);
  await rec.caption('Query cache', 'Switch tabs: cached data renders with no spinner and no request');
  await rec.click(app.locator('[data-tab="customers"]'));
  await app.waitForSelector('.cache-note');
  await rec.wait(2200);
  await rec.caption('Mutations', 'rememberMutation tracks pending state…');
  await rec.click(app.locator('[data-pay="northwind"]'), { ms: 900 });
  await rec.wait(1300);
  await rec.caption('Mutations', '…then invalidates the keys it touched, and they refetch');
  await rec.wait(2200);
  await rec.click(app.locator('[data-pay="kestrel"]'), { ms: 700 });
  await rec.wait(2600);
  await rec.caption('Revalidation', 'Back on Overview, the stale metrics query refetches with the new totals');
  await rec.click(app.locator('[data-tab="overview"]'));
  await rec.wait(3000);
  await rec.caption('Network layer', 'Bring your own transport: Summon fetch, Ktor, or a test double');
  await rec.wait(2400);
  await endCard(rec, 'Query cache & *NetworkAdapter*');
  console.log(await rec.stopAndEncode());
} finally {
  server.stop();
}
