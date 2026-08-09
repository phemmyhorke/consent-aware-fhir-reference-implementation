import { defineConfig } from '@playwright/test';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const frontendDirectory = dirname(fileURLToPath(import.meta.url));
const artifactRoot = resolve(frontendDirectory, '..', 'artifacts', 'validation-evidence');

export default defineConfig({
  testDir: './e2e',
  testMatch: 'validation-evidence.e2e.ts',
  outputDir: resolve(artifactRoot, 'playwright-results'),
  timeout: 8 * 60 * 1000,
  expect: { timeout: 15_000 },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  forbidOnly: true,
  reporter: [
    ['list'],
    ['json', { outputFile: resolve(artifactRoot, 'playwright-results', 'playwright-report.json') }],
  ],
  use: {
    baseURL: process.env.VALIDATION_BASE_URL || 'http://127.0.0.1:15173',
    browserName: 'chromium',
    headless: true,
    viewport: { width: 1600, height: 1000 },
    deviceScaleFactor: 2,
    colorScheme: 'light',
    reducedMotion: 'reduce',
    locale: 'en-US',
    timezoneId: 'UTC',
    actionTimeout: 15_000,
    navigationTimeout: 30_000,
    screenshot: 'off',
    video: 'off',
    trace: 'retain-on-failure',
    launchOptions: {
      args: ['--font-render-hinting=none', '--force-color-profile=srgb'],
    },
  },
  projects: [{ name: 'chromium-validation-hd' }],
});
