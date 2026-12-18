import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { readFileSync } from 'node:fs';
import { loadEnv, type Plugin } from 'vite';
import { defineConfig } from 'vitest/config';

// Tesseract's worker resolves languages by filename. Serve only these four pinned local files in dev
// and emit them with the same names in production, so the worker never needs a CDN.
function offerOcrAssets(): Plugin {
  const files = new Map([
    ['ocr/worker.min.js', 'tesseract.js/dist/worker.min.js'],
    ['ocr/tesseract-core-lstm.wasm.js', 'tesseract.js-core/tesseract-core-lstm.wasm.js'],
    ['ocr/ben.traineddata.gz', '@tesseract.js-data/ben/4.0.0_best_int/ben.traineddata.gz'],
    ['ocr/eng.traineddata.gz', '@tesseract.js-data/eng/4.0.0_best_int/eng.traineddata.gz'],
  ]);
  const read = (name: string) => readFileSync(new URL(import.meta.resolve(name)));
  return {
    name: 'offer-ocr-assets',
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const path = req.url?.slice(1) ?? '';
        const file = files.get(path);
        if (!file) return next();
        res.setHeader('Content-Type', path.endsWith('.js') ? 'text/javascript' : 'application/gzip');
        res.end(read(file));
      });
    },
    generateBundle() {
      for (const [fileName, name] of files) this.emitFile({ type: 'asset', fileName, source: read(name) });
    },
  };
}

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  // Set KAAJ_BACKEND (in web/.env.local or the shell) if Spring Boot is not on port 8080.
  const backend = loadEnv(mode, process.cwd(), 'KAAJ_').KAAJ_BACKEND ?? 'http://localhost:8080';

  // changeOrigin stays false, so Spring sees "Host: localhost:5173". Its redirects and the Google
  // redirect URI (http://localhost:5173/login/oauth2/code/google) then point back at this dev server,
  // and the session cookie is set for the page the browser is on.
  const toBackend = { target: backend, changeOrigin: false };

  return {
    plugins: [react(), tailwindcss(), offerOcrAssets()],
    server: {
      port: 5173,
      strictPort: true,
      proxy: {
        '/api': toBackend,
        '/oauth2': toBackend,
        '/login/oauth2': toBackend,
      },
    },
    build: {
      rolldownOptions: {
        output: {
          // React and React Router rarely change: in a file of their own, browsers keep them cached across our releases.
          codeSplitting: {
            groups: [{ name: 'react', test: /node_modules[\\/](react|react-dom|react-router|scheduler)[\\/]/ }],
          },
        },
      },
    },
    test: {
      environment: 'jsdom',
      setupFiles: ['./src/test/setup.ts'],
      css: false,
      restoreMocks: true,
      unstubGlobals: true,
      // Every test file runs at once, each in its own jsdom: on a busy laptop a long form test can pass 5 s.
      testTimeout: 15_000,
    },
  };
});
