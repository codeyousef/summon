import { defineConfig, devices } from '@playwright/test';
import path from 'node:path';

const root = path.resolve(__dirname);
const fixture = path.join(root, 'fixtures/adaptive');
const stubServer = path.join(fixture, 'adaptive_server.py');
const jvmServer = path.join(fixture, 'build/install/summon-adaptive-fixture-jvm/bin/summon-adaptive-fixture');

/**
 * SUMMON_ADAPTIVE_BACKEND=jvm serves the demo from the real JVM MacroCompilerService
 * (requires `installJvmDist` and a JDK); the default stub server needs only Python, so it also
 * runs in the pinned browser container.
 */
const serve = (port: number, directory: string) =>
  process.env.SUMMON_ADAPTIVE_BACKEND === 'jvm'
    ? `${jvmServer} ${port} ${directory}`
    : `python3 ${stubServer} --port ${port} --directory ${directory}`;

export default defineConfig({
  testDir: './tests',
  testMatch: /adaptive-(demo|passkeys)\.spec\.ts/,
  workers: 1,
  retries: 0,
  timeout: 45_000,
  expect: { timeout: 10_000 },
  reporter: [['line']],
  use: { trace: 'retain-on-failure', viewport: { width: 1280, height: 900 }, locale: 'en-US' },
  webServer: [
    {
      command: serve(4280, `${fixture}/build/dist/js/developmentExecutable`),
      timeout: 120_000,
      url: 'http://127.0.0.1:4280/',
      reuseExistingServer: false,
    },
    {
      command: serve(4281, `${fixture}/build/dist/wasmJs/developmentExecutable`),
      timeout: 120_000,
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
