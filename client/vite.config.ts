import { execFileSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

// package.json carries the Lanyard version; the server build checks that it matches build.gradle.kts.
const { version } = JSON.parse(readFileSync(new URL('package.json', import.meta.url), 'utf8')) as {
  version: string;
};

// The image build passes GIT_COMMIT because its context has no .git folder; local builds ask git.
function gitCommit() {
  if (process.env.GIT_COMMIT) return process.env.GIT_COMMIT;
  try {
    return execFileSync('git', ['rev-parse', 'HEAD'], { encoding: 'utf8' }).trim();
  } catch {
    return 'unknown';
  }
}

export default defineConfig({
  plugins: [react()],
  define: {
    __LANYARD_VERSION__: JSON.stringify(version),
    __LANYARD_COMMIT__: JSON.stringify(gitCommit()),
  },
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
