import { startServer, Recorder, endCard } from './lib.mjs';

const server = await startServer();
const rec = await new Recorder('06-state-snapshots-handoff', server.base).open();
const pc = 'Office desktop';
const lap = 'Laptop';
try {
  await rec.title('Summon 0.9 · State snapshots', 'Hand off *live state*|between instances',
    '`StateSnapshotRegistry` captures registered state, restores it elsewhere, and merges offline edits using Lamport clocks.');
  await rec.startCapture();
  await rec.wait(2400);
  await rec.window('desk', { x: 60, y: 96, w: 880, h: 760, src: '/handoff?device=desk', label: pc });
  await rec.window('laptop', { x: 980, y: 96, w: 880, h: 760, src: '/handoff?device=laptop', label: lap });
  const desk = await rec.waitFrame('desk', '[data-field="draft.customer"]');
  const laptop = await rec.waitFrame('laptop', '[data-field="draft.customer"]');
  await rec.hideTitle();
  await rec.caption('Snapshots', 'Two instances of the same draft invoice');
  await rec.click(desk.locator('[data-field="draft.customer"]'));
  await rec.type('Kestrel Robotics');
  await rec.click(desk.locator('[data-field="draft.amount"]'), { ms: 400 });
  await rec.type('4800', 80);
  await rec.click(desk.locator('[data-terms="Net 45"]'), { ms: 400 });
  await rec.caption('restore()', 'One snapshot moves the whole draft to the other instance');
  await rec.click(desk.locator('[data-handoff="desk"]'));
  await laptop.waitForSelector('.report');
  await rec.wait(2200);
  await rec.caption('Offline', 'Both go offline and keep editing');
  await rec.click(desk.locator('[data-online="desk"]'));
  await rec.click(laptop.locator('[data-online="laptop"]'));
  await rec.wait(500);
  await rec.click(laptop.locator('[data-terms="Net 15"]'));
  await rec.click(laptop.locator('[data-field="draft.amount"]'), { ms: 450 });
  await rec.page.keyboard.press('Control+A');
  await rec.type('4950', 80);
  await rec.wait(400);
  await rec.click(desk.locator('[data-field="draft.notes"]'));
  await rec.type('Includes Q4 support retainer', 40);
  await rec.click(desk.locator('[data-field="draft.amount"]'), { ms: 450 });
  await rec.page.keyboard.press('Control+A');
  await rec.type('5200', 80);
  await rec.wait(600);
  await rec.caption('merge()', 'Back online: sync merges the two instances');
  await rec.click(desk.locator('[data-online="desk"]'));
  await rec.click(laptop.locator('[data-online="laptop"]'));
  await rec.click(laptop.locator('[data-sync="laptop"]'));
  await desk.waitForSelector('.report >> text=Merged');
  await rec.wait(1200);
  await rec.caption('merge()', 'One-sided changes are adopted. Conflicts go to a resolver (last writer wins)');
  await rec.wait(4200);
  await rec.caption('Snapshots', 'Partial slices, server hydration and custom resolvers use the same registry');
  await rec.wait(2600);
  await endCard(rec, 'State *snapshots*');
  console.log(await rec.stopAndEncode());
} finally {
  server.stop();
}
