import { expect, Page, test } from '@playwright/test';

/** Counts requests to the compiler endpoint so tests can prove clicks never call a model. */
function trackCompilerCalls(page: Page) {
  const calls: string[] = [];
  page.on('request', (request) => {
    if (request.url().includes('/api/adaptive/')) calls.push(request.postData() ?? '');
  });
  return calls;
}

const toolbar = (page: Page) => page.locator('[data-adaptive-slot="invoice-toolbar"]');

async function clickAction(page: Page, label: string) {
  const button = toolbar(page).getByRole('button', { name: label, exact: true });
  if ((await button.count()) === 0) {
    await toolbar(page).getByRole('button', { name: /^More \(/ }).click();
  }
  await toolbar(page).getByRole('button', { name: label, exact: true }).first().click();
}

async function visibleItems(page: Page) {
  return toolbar(page).locator(':scope > [data-adaptive-item]').evaluateAll((nodes) =>
    nodes.map((node) => node.getAttribute('data-adaptive-item')),
  );
}

test.beforeEach(async ({ page }) => {
  await page.goto('/');
  // WASM instantiation under the container's 2-CPU limit can exceed the default expect timeout.
  await expect(toolbar(page)).toBeVisible({ timeout: 60_000 });
  await expect(page.locator('[data-invoices]')).toBeVisible();
});

test('repeated workflow promotes actions and offers a routine without any compiler call', async ({ page }) => {
  const compiler = trackCompilerCalls(page);
  expect(await visibleItems(page)).toHaveLength(3);

  for (let run = 0; run < 3; run++) {
    await clickAction(page, 'Filter: Overdue');
    await clickAction(page, 'Sort: Highest');
    await clickAction(page, 'Export CSV');
  }

  await expect(page.locator('[data-activity]')).toContainText('Exported CSV');
  await expect(page.getByText('Save 3-step routine as 1-click button?')).toBeVisible();
  await expect(page.locator('[data-hud]')).toContainText('LLM Calls: 0');
  expect(compiler).toHaveLength(0);
  await expect(page.locator('[data-invoices]')).toHaveAttribute('data-invoices', '3');

  await page.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(page.getByText('Save 3-step routine as 1-click button?')).toHaveCount(0);
  expect(compiler).toHaveLength(1);
  expect(JSON.parse(compiler[0]).request.type).toBe('routine');
  await expect(toolbar(page)).toContainText(/Overdue export|More \(/);
});

test('pinned actions lead the toolbar and stay put', async ({ page }) => {
  await toolbar(page).getByRole('button', { name: /^More \(/ }).click();
  await toolbar(page).getByRole('button', { name: 'Pin Print' }).click();
  await expect.poll(() => visibleItems(page)).toEqual(expect.arrayContaining(['print']));
  expect((await visibleItems(page))[0]).toBe('print');
  for (let i = 0; i < 4; i++) await clickAction(page, 'Archive paid');
  expect((await visibleItems(page))[0]).toBe('print');
  await expect(toolbar(page).getByRole('button', { name: 'Unpin Print' })).toBeVisible();
});

test('Ctrl+K palette compiles once into a deterministic, pinned button', async ({ page }) => {
  const compiler = trackCompilerCalls(page);
  await page.locator('body').click();
  await page.keyboard.press('Control+k');
  const input = page.getByRole('textbox', { name: 'Custom action request' });
  await expect(input).toBeVisible();
  await input.click();
  await input.pressSequentially('Remind overdue invoices over $500');
  await input.press('Enter');

  const custom = toolbar(page).getByRole('button', { name: 'Remind Overdue >$500', exact: true });
  await expect(custom).toBeVisible();
  await expect(page.getByRole('button', { name: '+ Custom Action' })).toBeVisible();
  expect(compiler).toHaveLength(1);
  expect((await visibleItems(page))[0]).toMatch(/^macro:/);

  await custom.click();
  await custom.click();
  await expect(page.locator('[data-activity]')).toContainText('Reminders sent for overdue invoices over $500');
  await expect(page.locator('[data-view]')).toContainText('Filter: Overdue');
  expect(compiler).toHaveLength(1);
  await expect(page.locator('[data-hud]')).toContainText('LLM Calls: 1');
});

test('Escape closes the palette without compiling', async ({ page }) => {
  const compiler = trackCompilerCalls(page);
  await page.getByRole('button', { name: '+ Custom Action' }).click();
  const input = page.getByRole('textbox', { name: 'Custom action request' });
  await input.click();
  await input.pressSequentially('Archive everything');
  await input.press('Escape');
  await expect(input).toHaveCount(0);
  expect(compiler).toHaveLength(0);
});

test('unsupported requests are refused inline and logged for the backlog', async ({ page }) => {
  await page.getByRole('button', { name: '+ Custom Action' }).click();
  const input = page.getByRole('textbox', { name: 'Custom action request' });
  await input.click();
  await input.pressSequentially('Post this to Slack');
  await page.getByRole('button', { name: 'Create', exact: true }).click();
  await expect(page.getByRole('alert')).toHaveText("Slack isn't connected yet — request logged.");
  await expect(page.locator('[data-activity]')).toContainText('Backlog: Post this to Slack');
  await expect(toolbar(page).locator('[data-adaptive-item^="macro:"]')).toHaveCount(0);
});

test('pins and shortcuts persist across reloads', async ({ page }) => {
  await toolbar(page).getByRole('button', { name: /^More \(/ }).click();
  await toolbar(page).getByRole('button', { name: 'Pin Print' }).click();
  await page.getByRole('button', { name: '+ Custom Action' }).click();
  const input = page.getByRole('textbox', { name: 'Custom action request' });
  await input.click();
  await input.pressSequentially('Remind overdue invoices over $500');
  await page.getByRole('button', { name: 'Create', exact: true }).click();
  await expect(toolbar(page).getByRole('button', { name: 'Remind Overdue >$500', exact: true })).toBeVisible();
  await page.waitForTimeout(800);

  await page.reload();
  await expect(toolbar(page).getByRole('button', { name: 'Unpin Print' })).toBeVisible({ timeout: 30_000 });
  await expect(toolbar(page).getByRole('button', { name: 'Remind Overdue >$500', exact: true })).toBeVisible();
  expect((await visibleItems(page)).slice(0, 2)).toEqual(['print', expect.stringMatching(/^macro:/)]);
});

test('query cache, suspense, error boundary, and form controller work in the browser', async ({ page }) => {
  await expect(page.locator('[data-invoices]')).toHaveAttribute('data-invoices', '5');
  await expect(page.locator('[data-invoice="INV-1044"]')).toContainText('Fabrikam Inc');
  await expect(page.locator('[data-aging]')).toContainText('3 invoices over 10 days');

  await page.getByRole('button', { name: 'Simulate widget crash' }).click();
  await expect(page.locator('[data-widget-error]')).toHaveText('Widget failed: cash-flow service unavailable');
  await expect(page.getByText('Cash flow: healthy')).toHaveCount(0);
  await page.getByRole('button', { name: 'Retry widget' }).click();
  await expect(page.getByText('Cash flow: healthy')).toBeVisible();

  await page.getByRole('button', { name: 'Add invoice' }).click();
  await expect(page.locator('[data-field-error="customer"]')).toHaveText('Customer is required');
  await page.getByRole('textbox', { name: 'Customer' }).fill('Globex Corporation');
  await page.getByRole('textbox', { name: 'Amount' }).fill('1800');
  await page.getByRole('button', { name: 'Add invoice' }).click();
  await expect(page.locator('[data-activity]')).toContainText('Created invoice for Globex Corporation');
  await expect(page.locator('[data-field-error]')).toHaveCount(0);
});

test('the page performs no DOM work at rest, before or after interaction', async ({ page }) => {
  const mutationsPerSecond = () =>
    page.evaluate(
      () =>
        new Promise<number>((resolve) => {
          let count = 0;
          const observer = new MutationObserver((records) => (count += records.length));
          observer.observe(document.body, { subtree: true, childList: true, attributes: true, characterData: true });
          setTimeout(() => { observer.disconnect(); resolve(count); }, 1000);
        }),
    );
  await expect(page.locator('[data-aging]')).toBeVisible();
  expect(await mutationsPerSecond()).toBe(0);
  await page.getByRole('button', { name: '+ Custom Action' }).click();
  await page.getByRole('button', { name: 'Simulate widget crash' }).click();
  await expect(page.locator('[data-widget-error]')).toBeVisible();
  expect(await mutationsPerSecond()).toBe(0);
});
