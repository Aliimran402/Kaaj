import { defineConfig, devices } from '@playwright/test';
import { E2E_PORT } from './e2e/backend.ts';

// End-to-end tests: `npm run e2e` (see e2e/README.md). They drive the packaged app (the one jar from `-Pweb`) on a port
// and a database of their own, so the dev servers and the dev database are never touched.
export default defineConfig({
  testDir: './e2e',
  // *.e2e.ts, so that Vitest (which runs every *.test.ts and *.spec.ts) leaves these files alone
  testMatch: '**/*.e2e.ts',
  outputDir: './test-results/e2e',
  // One backend and one database for every test: one at a time keeps the steps easy to follow
  workers: 1,
  fullyParallel: false,
  forbidOnly: !!process.env.CI,
  retries: 0,
  timeout: 90_000,
  expect: { timeout: 15_000 },
  reporter: [['list'], ['html', { outputFolder: 'playwright-report', open: 'never' }]],
  globalSetup: './e2e/global-setup.ts',
  use: {
    baseURL: `http://localhost:${E2E_PORT}`,
    locale: 'en-US',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    {
      name: 'chromium',
      // KAAJ_E2E_BROWSER=msedge (or chrome) uses the browser already on the computer instead of Playwright's Chromium
      use: { ...devices['Desktop Chrome'], channel: process.env.KAAJ_E2E_BROWSER || undefined },
    },
  ],
});
