import { defineConfig, devices } from '@playwright/test';
import path from 'node:path';

const root = path.resolve(__dirname);
const fixture = path.join(root, 'fixtures/adaptive');
const server = path.join(fixture, 'adaptive_server.py');

export default defineConfig({
  testDir: './tests',
  testMatch: 'adaptive-demo.spec.ts',
  workers: 1,
  retries: 0,
  timeout: 45_000,
  expect: { timeout: 10_000 },
  reporter: [['line']],
  use: { trace: 'retain-on-failure', viewport: { width: 1280, height: 900 }, locale: 'en-US' },
  webServer: [
    {
      command: `python3 ${server} --port 4280 --directory ${fixture}/build/dist/js/developmentExecutable`,
      url: 'http://127.0.0.1:4280/',
      reuseExistingServer: false,
    },
    {
      command: `python3 ${server} --port 4281 --directory ${fixture}/build/dist/wasmJs/developmentExecutable`,
      url: 'http://127.0.0.1:4281/',
      reuseExistingServer: false,
    },
  ],
  projects: [
    { name: 'js-chromium', use: { ...devices['Desktop Chrome'], baseURL: 'http://127.0.0.1:4280' } },
    { name: 'js-firefox', use: { ...devices['Desktop Firefox'], baseURL: 'http://127.0.0.1:4280' } },
    { name: 'js-webkit', use: { ...devices['Desktop Safari'], baseURL: 'http://127.0.0.1:4280' } },
    { name: 'wasm-chromium', use: { ...devices['Desktop Chrome'], baseURL: 'http://127.0.0.1:4281' } },
    { name: 'wasm-firefox', use: { ...devices['Desktop Firefox'], baseURL: 'http://127.0.0.1:4281' } },
    { name: 'wasm-webkit', use: { ...devices['Desktop Safari'], baseURL: 'http://127.0.0.1:4281' } },
  ],
});
