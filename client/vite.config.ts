import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  build: { assetsInlineLimit: 0 },
  server: {
    proxy: Object.fromEntries(
      ['/api', '/login', '/github', '/webhooks', '/test'].map((path) => [
        path,
        'http://localhost:8080',
      ]),
    ),
  },
  test: {
    include: ['src/**/*.test.{ts,tsx}'],
    environment: 'jsdom',
    coverage: {
      thresholds: { lines: 80 },
      include: ['src/**/*.{ts,tsx}'],
      exclude: ['src/api/generated/**', '**/*.test.*'],
    },
  },
});
