import { CDPSession, expect, Page, test } from '@playwright/test';

/*
 * Real WebAuthn ceremonies: Chromium's virtual authenticator (DevTools protocol) creates and uses
 * passkeys, and the demo's JVM server verifies them with PasskeyRelyingParty (Yubico
 * webauthn-server-core). Requires SUMMON_ADAPTIVE_BACKEND=jvm; Firefox and WebKit expose no
 * virtual-authenticator API.
 */
test.skip(process.env.SUMMON_ADAPTIVE_BACKEND !== 'jvm', 'passkey endpoints are served by the JVM backend');
test.skip(({ browserName }) => browserName !== 'chromium', 'virtual authenticators are a Chromium DevTools feature');

const localhostUrl = (baseURL: string | undefined) => (baseURL ?? '').replace('127.0.0.1', 'localhost') + '/';

async function addAuthenticator(page: Page, userVerified = true): Promise<{ cdp: CDPSession; authenticatorId: string }> {
  const cdp = await page.context().newCDPSession(page);
  await cdp.send('WebAuthn.enable');
  const { authenticatorId } = await cdp.send('WebAuthn.addVirtualAuthenticator', {
    options: {
      protocol: 'ctap2',
      transport: 'internal',
      hasResidentKey: true,
      hasUserVerification: true,
      isUserVerified: userVerified,
      automaticPresenceSimulation: true,
    },
  });
  return { cdp, authenticatorId };
}

const status = (page: Page) => page.locator('[data-passkey-status]');

test.beforeEach(async ({ page, baseURL }) => {
  await page.goto(localhostUrl(baseURL));
  await expect(page.locator('[data-passkeys]')).toBeVisible({ timeout: 30_000 });
});

test('creates a passkey and signs in with it without a username', async ({ page }) => {
  const { cdp, authenticatorId } = await addAuthenticator(page);
  await page.getByRole('button', { name: 'Create a passkey' }).click();
  await expect(status(page)).toHaveText('Passkey created for dana@acme.example');

  const { credentials } = await cdp.send('WebAuthn.getCredentials', { authenticatorId });
  expect(credentials).toHaveLength(1);
  expect(credentials[0].isResidentCredential).toBe(true);
  expect(credentials[0].rpId).toBe('localhost');

  await page.getByRole('button', { name: 'Sign in with a passkey' }).click();
  await expect(status(page)).toHaveText('Signed in as dana@acme.example');
  const after = await cdp.send('WebAuthn.getCredentials', { authenticatorId });
  expect(after.credentials[0].signCount).toBeGreaterThan(credentials[0].signCount);
});

test('refuses a second passkey for the same account on the same authenticator', async ({ page }) => {
  await addAuthenticator(page);
  await page.getByRole('button', { name: 'Create a passkey' }).click();
  await expect(status(page)).toHaveText('Passkey created for dana@acme.example');
  await page.getByRole('button', { name: 'Create a passkey' }).click();
  await expect(status(page)).toHaveText('Passkey error: A passkey for this account already exists on this device');
});

test('signing in without any passkey is reported as cancelled', async ({ page }) => {
  await addAuthenticator(page);
  await page.getByRole('button', { name: 'Sign in with a passkey' }).click();
  await expect(status(page)).toHaveText('No passkey was selected', { timeout: 90_000 });
});

test('a passkey keeps working after a reload', async ({ page, baseURL }) => {
  const { cdp } = await addAuthenticator(page);
  await page.getByRole('button', { name: 'Create a passkey' }).click();
  await expect(status(page)).toHaveText('Passkey created for dana@acme.example');
  await page.reload();
  await expect(page.locator('[data-passkeys]')).toBeVisible({ timeout: 30_000 });
  await page.getByRole('button', { name: 'Sign in with a passkey' }).click();
  await expect(status(page)).toHaveText('Signed in as dana@acme.example');
  await cdp.detach();
});
