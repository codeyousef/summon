import { startServer, Recorder, endCard } from './lib.mjs';

const server = await startServer();
const rec = await new Recorder('07-cross-window', server.base).open();
try {
  await rec.title('Summon · Cross-window communication', 'One app, *many windows*',
    '`WindowManager`, `BroadcastChannel`, `SyncedStorage` and `DragCoordinator` keep separate windows in step.');
  await rec.startCapture();
  await rec.wait(2400);
  await rec.window('main', { x: 40, y: 80, w: 1150, h: 870, src: '/app/collections', label: 'Main window' });
  await rec.window('preview', { x: 1230, y: 80, w: 650, h: 870, name: 'ledgerly-preview', hidden: true, revealOnLoad: true, label: 'Preview window' });
  const main = await rec.waitFrame('main', '[data-card]');
  await rec.hideTitle();
  await rec.caption('WindowManager', 'Pop the invoice preview out into its own window');
  await rec.click(main.locator('[data-open-preview]'), { ms: 900 });
  const preview = await rec.waitFrame('ledgerly-preview', '[data-dropzone]');
  await rec.wait(1400);
  await rec.caption('BroadcastChannel', 'Selection streams to the other window instantly');
  await rec.click(main.locator('[data-card="INV-1038"]'), { ms: 800 });
  await rec.wait(1200);
  await rec.click(main.locator('[data-card="INV-1040"]'), { ms: 600 });
  await rec.wait(1100);
  await rec.click(main.locator('[data-card="INV-1044"]'), { ms: 600 });
  await rec.wait(1300);
  await rec.caption('SyncedStorage', 'Preferences live in synced storage: switch the theme once');
  await rec.click(main.locator('[data-theme-toggle]'), { ms: 900 });
  await rec.wait(2000);
  await rec.caption('DragCoordinator', 'Drag an invoice out of one window and into another');
  const zone = await rec.box(preview.locator('[data-dropzone]'));
  const target = { x: zone.x + zone.width / 2, y: zone.y + zone.height / 2 };
  await rec.drag(main.locator('[data-card="INV-1041"]'), target, 1700);
  await rec.wait(1500);
  await rec.drag(main.locator('[data-card="INV-1039"]'), { x: target.x, y: target.y + 20 }, 1500);
  await rec.wait(1300);
  await rec.caption('BroadcastChannel', 'Actions in the second window report back to the first');
  await rec.click(preview.locator('[data-send]'), { ms: 900 });
  await rec.wait(2400);
  await rec.caption('SyncedStorage', 'Every window shares the setting, whichever one changes it');
  await rec.click(preview.locator('[data-theme-toggle]'), { ms: 900 });
  await rec.wait(2400);
  await endCard(rec, 'Cross-window *communication*');
  console.log(await rec.stopAndEncode());
} finally {
  server.stop();
}
