// npm ls checks package metadata. Also exercise the modules that Vite needs at startup,
// including the platform-specific Rolldown and Tailwind bindings.
import { statSync } from 'node:fs';
import 'vite';
import '@vitejs/plugin-react';
import '@tailwindcss/vite';
import react from 'react';
import { createRoot } from 'react-dom/client';
import manifest from './package.json' with { type: 'json' };

for (const name of Object.keys(manifest.dependencies)) {
  const entry = new URL(import.meta.resolve(name));
  if (!statSync(entry).size) throw new Error(`Empty package entry for ${name}`);
  // Leaflet needs a browser window. Node can load the other JavaScript entry points directly.
  if (name !== 'leaflet' && !entry.pathname.endsWith('.css')) await import(name);
}
if (!react.createElement || !createRoot) throw new Error('Incomplete React installation');
