import { startServer, Recorder, SINGLE, endCard } from './lib.mjs';

const server = await startServer();
const rec = await new Recorder('02-passkeys-ssr-middleware', server.base).open({ signedIn: false });
try {
  // A simulated platform authenticator (Chrome DevTools Protocol), standing in for Touch ID / Windows Hello.
  const cdp = await rec.context.newCDPSession(rec.page);
  await cdp.send('WebAuthn.enable');
  await cdp.send('WebAuthn.addVirtualAuthenticator', { options: { protocol: 'ctap2', transport: 'internal', hasResidentKey: true, hasUserVerification: true, isUserVerified: true, automaticPresenceSimulation: true } });

  await rec.title('Summon 0.9 · Passkeys + SSR middleware', 'Sign in with a *passkey*',
    '`summon-passkeys` runs the WebAuthn ceremonies. An `SsrPipeline` guards every /app route on the server.');
  await rec.startCapture();
  await rec.wait(2400);
  await rec.window('app', { ...SINGLE, src: '/app/dashboard' });
  const app = await rec.waitFrame('app', '[data-passkey="signin"]');
  await rec.hideTitle();
  await rec.caption('SSR middleware', 'No session cookie: the server redirects /app/dashboard to /login');
  await rec.wait(2600);
  await rec.caption('Passkeys', 'Register a passkey: no password is ever created');
  await rec.click(app.locator('[data-passkey="register"]'), { ms: 900 });
  await app.waitForSelector('.notice.ok');
  await rec.wait(1800);
  await rec.caption('Passkeys', 'Sign in: the server verifies the WebAuthn assertion');
  await rec.click(app.locator('[data-passkey="signin"]'), { ms: 800 });
  await app.waitForSelector('.notice.ok');
  await rec.wait(900);
  await rec.caption('SSR middleware', 'HttpOnly session set: the middleware lets you through');
  await rec.waitFrame('app', '.sidebar');
  await rec.wait(1600);
  const greet = rec.frame('app').locator('h1');
  await rec.moveTo(greet, 900);
  await rec.caption('SSR middleware', 'The server resolves the member from the session; no client-side auth state');
  await rec.wait(2600);
  const security = rec.frame('app').locator('.card').filter({ hasText: 'Security' });
  await rec.moveTo(security, 900);
  await rec.caption('Passkeys', 'Phishing-resistant sign-in, with no password to leak');
  await rec.wait(2600);
  await endCard(rec, 'Passkeys & *SSR middleware*');
  console.log(await rec.stopAndEncode());
} finally {
  server.stop();
}
