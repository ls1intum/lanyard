import { defineConfig, devices } from '@playwright/test';

const external = process.env.LANYARD_E2E_BASE_URL;
const local = 'http://localhost:4173';

export default defineConfig({
  testDir: './e2e',
  reporter: [['list'], ['html', { open: 'never' }]],
  testIgnore: external ? [] : ['compose.spec.ts'],
  use: { ...devices['Desktop Chrome'], baseURL: external ?? local, trace: 'retain-on-failure' },
  ...(external
    ? {}
    : {
        webServer: {
          command: 'pnpm exec vite --host localhost --port 4173 --strictPort',
          url: local,
          reuseExistingServer: !process.env.CI,
        },
      }),
});
