import { fileURLToPath } from 'node:url';
import preact from '@preact/preset-vite';
import { defineConfig } from 'vitest/config';

// The search runtime is hipster-core compiled to JavaScript by TeaVM, during the Maven build
// of hipster-designer (mvn install -Pdesigner).
const runtime = fileURLToPath(new URL('../target/teavm/hipster-runtime.js', import.meta.url));

export default defineConfig({
  // Relative paths, so the page works in any folder (GitHub Pages serves it from /hipster/designer/)
  base: './',
  plugins: [preact()],
  resolve: { alias: { '@runtime': runtime } },
  worker: { format: 'es' },
  // The runtime is outside web/
  server: { fs: { allow: ['..'] } },
  build: {
    outDir: fileURLToPath(new URL('../target/web', import.meta.url)),
    emptyOutDir: true,
    chunkSizeWarningLimit: 1500,
  },
  test: {
    include: ['src/**/*.test.ts'],
  },
});
