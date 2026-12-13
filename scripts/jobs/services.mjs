import { spawn, spawnSync } from 'node:child_process';
import { closeSync, existsSync, mkdirSync, openSync } from 'node:fs';
import { createConnection } from 'node:net';
import { join } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../../', import.meta.url));
const web = join(root, 'web');
const windows = process.platform === 'win32';
const wrapper = windows ? '.\\mvnw.cmd' : './mvnw';

function run(command, cwd = root, quiet = false) {
  if (!quiet) console.log(`> ${command}`);
  const result = spawnSync(command, {
    cwd, shell: true, windowsHide: true, stdio: quiet ? 'ignore' : 'inherit',
    timeout: quiet ? 5000 : 300000,
  });
  if (!quiet && result.status !== 0) throw new Error(`Could not run ${command}`);
  return result.status === 0;
}

async function waitFor(check, message, seconds) {
  const deadline = Date.now() + seconds * 1000;
  do {
    if (await check()) return;
    await delay(1000);
  } while (Date.now() < deadline);
  throw new Error(message);
}

async function start(name, command, cwd, env, ready) {
  const log = join(root, 'target', `generator-${name}.log`);
  mkdirSync(join(root, 'target'), { recursive: true });
  const output = openSync(log, 'w');
  console.log(`> ${command}`);
  const child = spawn(command, {
    cwd, env: { ...process.env, ...env }, shell: true, windowsHide: true,
    // A detached cmd.exe on Windows drops the Maven and npm child processes' log output.
    detached: !windows, stdio: ['ignore', output, output],
  });
  closeSync(output);
  child.unref();
  let failed = false;
  child.once('error', () => { failed = true; });
  const failure = `Could not start the ${name}. See ${log}`;
  await waitFor(() => {
    if (failed || child.exitCode !== null) throw new Error(failure);
    return ready();
  }, failure, 180);
}

function listening(host, port) {
  return new Promise(resolve => {
    const socket = createConnection({ host, port });
    socket.once('connect', () => { socket.destroy(); resolve(true); });
    socket.once('error', () => resolve(false));
  });
}

async function kaajReady(base) {
  try {
    const response = await fetch(base + '/v3/api-docs', { redirect: 'error', signal: AbortSignal.timeout(5000) });
    return response.ok && Boolean((await response.json()).paths?.['/api/v1/employer/jobs/demo-batch']?.post);
  } catch {
    return false;
  }
}

async function webReady(base) {
  try {
    const get = path => fetch(base + path, { redirect: 'error', signal: AbortSignal.timeout(3000) });
    const page = await get('/');
    if (!page.ok || !(await page.text()).includes('<title>Kaaj')) return false;
    const csrf = await get('/api/v1/auth/csrf');
    return csrf.status === 204 && csrf.headers.has('set-cookie');
  } catch {
    return false;
  }
}

async function backend() {
  let available;
  for (const port of [8080, 8081]) {
    const url = `http://127.0.0.1:${port}`;
    if (!(await listening('127.0.0.1', port))) available ??= port;
    else if (await kaajReady(url)) return url;
  }
  if (!available) throw new Error('Ports 8080 and 8081 are occupied. Start Kaaj in the dev profile on one of them.');
  const url = `http://127.0.0.1:${available}`;
  await start('backend', `${wrapper} spring-boot:run "-Dspring-boot.run.profiles=dev"`, root, {
    SERVER_ADDRESS: '127.0.0.1', SERVER_PORT: String(available), SPRING_DOCKER_COMPOSE_ENABLED: 'false',
  }, () => kaajReady(url));
  return url;
}

export async function startServices() {
  if (!run('docker info', root, true)) run('docker desktop start');
  run('docker compose up -d db');
  await waitFor(() => run('docker compose exec -T db pg_isready -U kaaj -d kaaj', root, true),
    'The Kaaj database did not become ready.', 90);
  const api = await backend();
  console.log(`Backend ready at ${api}`);
  const frontend = 'http://localhost:5173';
  if (!(await webReady(frontend))) {
    if (await listening('localhost', 5173)) {
      throw new Error('Port 5173 is busy or its proxy cannot reach Kaaj. Stop that frontend and rerun.');
    }
    if (!existsSync(join(web, 'node_modules', 'vite', 'bin', 'vite.js'))) run('npm ci', web);
    await start('frontend', 'npm run dev', web, { KAAJ_BACKEND: api }, () => webReady(frontend));
  }
  console.log(`Frontend ready at ${frontend}`);
  return api;
}
