import { randomBytes } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { createServer } from 'node:net';
import { join } from 'node:path';
import { parseEnv } from 'node:util';

export function portNumber(value, name) {
  if (value == null || value === '') return undefined;
  if (!/^\d+$/.test(String(value)) || Number(value) < 1 || Number(value) > 65535) {
    throw new Error(`${name} must be a port number between 1 and 65535.`);
  }
  return Number(value);
}

export function localConfig(root, env = process.env, hasDatabase = false) {
  const path = join(root, '.env');
  const existing = existsSync(path);
  const config = existing ? parseEnv(readFileSync(path, 'utf8')) : {};
  const value = key => env[key] ?? config[key];
  const ports = {
    db: portNumber(value('KAAJ_DB_PORT'), 'KAAJ_DB_PORT'),
    backend: portNumber(value('KAAJ_BACKEND_PORT') || value('SERVER_PORT'), 'KAAJ_BACKEND_PORT'),
    frontend: portNumber(value('KAAJ_FRONTEND_PORT'), 'KAAJ_FRONTEND_PORT'),
  };
  const pinned = Object.values(ports).filter(Boolean);
  if (new Set(pinned).size !== pinned.length) throw new Error('Choose different ports for the database, backend and frontend.');
  const missing = ['DB_PASSWORD', 'KAAJ_CODE_SECRET'].filter(key => !value(key)?.trim());
  if (missing.length) {
    if (existing || hasDatabase) throw new Error(`Set ${missing.join(' and ')} in .env using the existing Kaaj settings.`);
    const lines = missing.map(key => `${key}=${randomBytes(32).toString('hex')}`);
    writeFileSync(path, lines.join('\n') + '\n', { flag: 'wx', mode: 0o600 });
    console.log('Created a local .env with random development secrets. Keep it private.');
  }
  return ports;
}

// Check a local bind, including ports reserved by the OS. Port 0 lets the OS choose a free port.
function tryPort(port, host) {
  return new Promise((resolve, reject) => {
    const server = createServer();
    server.once('error', error => {
      if (['EADDRINUSE', 'EACCES'].includes(error.code)) resolve(null);
      else reject(error);
    });
    server.listen({ port, host, exclusive: true }, () => {
      const selected = server.address().port;
      server.close(() => resolve(selected));
    });
  });
}

export async function freePort(preferred, host = '127.0.0.1') {
  for (const port of [...preferred, 0]) {
    const selected = await tryPort(port, host);
    if (selected) return selected;
  }
  throw new Error(`Cannot bind a local port on ${host}.`);
}

export function readPorts(path) {
  try {
    const previous = JSON.parse(readFileSync(path, 'utf8'));
    return {
      db: portNumber(previous.db, 'db'),
      backend: portNumber(previous.backend, 'backend'),
      frontend: portNumber(previous.frontend, 'frontend'),
    };
  } catch {
    return {};
  }
}
