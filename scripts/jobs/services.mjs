import { spawn, spawnSync } from 'node:child_process';
import { closeSync, existsSync, mkdirSync, openSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import { fileURLToPath } from 'node:url';
import { freePort, localConfig, portNumber, readPorts } from './local-config.mjs';

const root = fileURLToPath(new URL('../../', import.meta.url));
const web = join(root, 'web');
const cache = join(root, 'target', 'generator-ports.json');
const windows = process.platform === 'win32';

export function mavenCommand(platform) {
  // The Git checkout need not have the executable bit set on mvnw.
  const wrapper = platform === 'win32' ? '.\\mvnw.cmd' : 'sh ./mvnw';
  return `${wrapper} spring-boot:run "-Dspring-boot.run.profiles=dev"`;
}

function probe(command, timeout = 5000) {
  return spawnSync(command, { cwd: root, shell: true, windowsHide: true, encoding: 'utf8', timeout });
}

function run(command, cwd = root, env = {}) {
  console.log(`> ${command}`);
  const result = spawnSync(command, {
    cwd, env: { ...process.env, ...env }, shell: true, windowsHide: true, stdio: 'inherit',
  });
  if (result.status !== 0) throw new Error(`Could not run ${command}`);
}

function checkJdk() {
  const compiler = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, 'bin', 'javac') : 'javac';
  const result = spawnSync(compiler, ['-version'], { windowsHide: true, encoding: 'utf8' });
  const major = /javac (\d+)/.exec(`${result.stdout} ${result.stderr}`)?.[1];
  if (!major || Number(major) < 25) {
    throw new Error('Kaaj needs JDK 25. Set JAVA_HOME to your JDK or put javac on PATH.');
  }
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
  }, failure, 300);
}

function desktopFallback() {
  if (process.platform === 'darwin') return probe('open -g -a Docker').status === 0;
  if (process.platform === 'linux') {
    return ['systemctl --user start docker-desktop', 'systemctl --user start docker', 'systemctl --no-ask-password start docker']
      .some(command => probe(command, 30000).status === 0);
  }
  if (!windows) return false;
  const desktop = [
    process.env.ProgramFiles && join(process.env.ProgramFiles, 'Docker', 'Docker', 'Docker Desktop.exe'),
    process.env.LOCALAPPDATA && join(process.env.LOCALAPPDATA, 'Programs', 'DockerDesktop', 'Docker Desktop.exe'),
  ].find(path => path && existsSync(path));
  if (!desktop) return false;
  const child = spawn(desktop, [], { windowsHide: true, detached: true, stdio: 'ignore' });
  child.on('error', error => console.warn(error.message));
  child.unref();
  return true;
}

async function docker() {
  if (probe('docker --version').status !== 0) throw new Error('Install Docker with Compose and put docker on PATH.');
  const ready = () => probe('docker info').status === 0;
  if (!ready()) {
    console.log('Starting Docker…');
    const message = 'Start Docker Desktop or Docker Engine and check that this user can run docker info.';
    if (probe('docker desktop start --detach', 15000).status !== 0 && !desktopFallback()) throw new Error(message);
    await waitFor(ready, message, 180);
  }
  if (probe('docker compose version').status === 0) return 'docker compose';
  if (probe('docker-compose version').status === 0) return 'docker-compose';
  throw new Error('Install Docker Compose to start the Kaaj database.');
}

async function database(compose, config, previous) {
  const mapping = () => {
    const result = probe(`${compose} port db 5432`);
    if (result.status === 0) return portNumber(result.stdout.match(/:(\d+)\s*$/)?.[1], 'database port');
  };
  const running = mapping();
  if (config.db && running && config.db !== running) {
    throw new Error(`Kaaj's database already uses port ${running}. Stop it or remove KAAJ_DB_PORT.`);
  }
  if (!running) {
    const port = config.db ?? await freePort([previous.db, 5433].filter(Boolean));
    run(`${compose} up -d db`, root, { KAAJ_DB_PORT: String(port) });
  }
  await waitFor(() => probe(`${compose} exec -T db pg_isready -U kaaj -d kaaj`).status === 0,
    'The Kaaj database did not become ready.', 90);
  const port = mapping();
  if (!port) throw new Error('Cannot determine the PostgreSQL port from Docker Compose.');
  return port;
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

export async function servicePort(name, requested, saved, defaults, host, check) {
  // A healthy Kaaj on a different port can belong to a different checkout and database.
  const ports = requested ? [requested] : saved ? [saved] : defaults;
  for (const port of ports) {
    if (await check(`http://${host}:${port}`)) return { port, running: true };
  }
  const port = await freePort(ports, host);
  if (requested && port !== requested) throw new Error(`The configured ${name} port ${requested} is already in use.`);
  return { port, running: false };
}

export async function startServices() {
  if (Number(process.versions.node.split('.')[0]) < 24) throw new Error('Kaaj needs Node.js 24 or later.');
  const compose = await docker();
  const existingDb = !existsSync(join(root, '.env')) && Boolean(probe(`${compose} ps -a -q db`).stdout?.trim());
  const config = localConfig(root, process.env, existingDb);
  const previous = readPorts(cache);
  const db = await database(compose, config, previous);
  console.log(`Database ready on port ${db}`);
  const sameDatabase = db === (previous.db ?? 5433);
  const backend = await servicePort('backend', config.backend, previous.backend, [8080, 8081],
    '127.0.0.1', url => (sameDatabase || config.backend) && kaajReady(url));
  const api = `http://127.0.0.1:${backend.port}`;
  if (!backend.running) {
    checkJdk();
    await start('backend', mavenCommand(process.platform), root, {
      SERVER_ADDRESS: '127.0.0.1', SERVER_PORT: String(backend.port), SPRING_DOCKER_COMPOSE_ENABLED: 'false',
      KAAJ_DB_PORT: String(db),
    }, () => kaajReady(api));
  }
  console.log(`Backend ready at ${api}`);
  const sameBackend = previous.backend
    ? previous.frontend && previous.backend === backend.port && sameDatabase
    : backend.running;
  mkdirSync(join(root, 'target'), { recursive: true });
  // Reuse the backend on retry even if installing frontend dependencies fails.
  if (!sameBackend) writeFileSync(cache, JSON.stringify({ db, backend: backend.port }));
  const ui = await servicePort('frontend', config.frontend, previous.frontend, [5173],
    'localhost', url => sameBackend && webReady(url));
  const frontend = `http://localhost:${ui.port}`;
  if (!ui.running) {
    if (probe('npm --version').status !== 0) throw new Error('Install npm with Node.js and put npm on PATH.');
    if (!existsSync(join(web, 'node_modules', 'vite', 'bin', 'vite.js'))) run('npm ci', web);
    await start('frontend', `npm run dev -- --port ${ui.port}`, web, { KAAJ_BACKEND: api }, () => webReady(frontend));
  }
  console.log(`Frontend ready at ${frontend}`);
  writeFileSync(cache, JSON.stringify({ db, backend: backend.port, frontend: ui.port }));
  return { api, frontend };
}
