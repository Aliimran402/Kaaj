import { spawn, spawnSync } from 'node:child_process';
import {
  closeSync, copyFileSync, existsSync, mkdirSync, openSync, readFileSync, renameSync, rmSync, writeFileSync,
} from 'node:fs';
import { join } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import { fileURLToPath } from 'node:url';
import { freePort, localConfig, portNumber, readPorts } from './local-config.mjs';

const root = fileURLToPath(new URL('../../', import.meta.url));
const web = join(root, 'web');
const cache = join(root, 'target', 'generator-ports.json');
const mavenCache = join(root, 'target', 'kaaj-maven');
const windows = process.platform === 'win32';

export function mavenCommand(platform, useLocalCache = false) {
  // The Git checkout need not have the executable bit set on mvnw.
  const wrapper = platform === 'win32' ? '.\\mvnw.cmd' : 'sh ./mvnw';
  const recovery = useLocalCache ? ' "-Dmaven.repo.local=target/kaaj-maven/repository"' : '';
  return `${wrapper}${recovery} spring-boot:run "-Dspring-boot.run.profiles=dev"`;
}

export function probe(command, timeout = 5000, cwd = root) {
  return spawnSync(command, { cwd, shell: true, windowsHide: true, encoding: 'utf8', timeout });
}

export function run(command, cwd = root, env = {}) {
  console.log(`> ${command}`);
  const result = spawnSync(command, {
    cwd, env: { ...process.env, ...env }, shell: true, windowsHide: true, stdio: 'inherit',
  });
  if (result.status !== 0) throw new Error(`Could not run ${command}`);
}

// Ask javac for its actual JDK so Maven also uses it if PATH points java at an older runtime.
export function jdkHome(compiler) {
  const result = spawnSync(compiler, ['-J-XshowSettings:properties', '-version'], {
    windowsHide: true, encoding: 'utf8', timeout: 15000,
  });
  const major = /javac (\d+)/.exec(`${result.stdout} ${result.stderr}`)?.[1];
  if (result.status !== 0 || !major || Number(major) < 25) return;
  const home = /java\.home = (.+)/.exec(result.stderr)?.[1].trim();
  if (!home) return;
  const runtime = spawnSync(join(home, 'bin', 'java'), ['-version'], {
    windowsHide: true, encoding: 'utf8', timeout: 15000,
  });
  if (runtime.status === 0 && Number(/version "(\d+)/.exec(runtime.stderr)?.[1]) >= 25) return home;
}

export function findJdk() {
  const configured = process.env.JAVA_HOME;
  return (configured && jdkHome(join(configured, 'bin', 'javac'))) || jdkHome('javac');
}

async function waitFor(check, message, seconds) {
  const deadline = Date.now() + seconds * 1000;
  do {
    if (await check()) return;
    await delay(1000);
  } while (Date.now() < deadline);
  throw new Error(message);
}

async function start(name, command, cwd, env, ready, repair) {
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
  const stopped = () => failed || child.exitCode !== null || child.signalCode !== null;
  await waitFor(() => stopped() || ready(), failure, 300);
  if (!stopped()) return;

  // Only retry after the first process has exited. A slow, still-running server may own the port.
  const retry = repair?.(readFileSync(log, 'utf8'));
  if (!retry) throw new Error(failure);
  copyFileSync(log, log + '.failed');
  await start(name, retry.command, cwd, { ...env, ...retry.env }, ready);
}

export function mavenFailure(log) {
  const damagedArchive = /zip END header|zip file is empty|ZipException|invalid (?:CEN|LOC) header|error in opening zip file|(?:invalid|corrupt) (?:jar|archive)/i;
  const damagedPom = /non-parseable .*POM.*(?:\.m2|kaaj-maven)[\\/]repository[\\/]/i;
  const missingWrapper = /wrapper[\\/]dists.*(?:not recognized|not found|cannot find|No such file)|Cannot start maven from wrapper|org\.codehaus\.plexus\.classworlds\.launcher\.Launcher/i;
  if (damagedArchive.test(log) || damagedPom.test(log) || missingWrapper.test(log)) return 'corrupt';
  const cachedFailure = /was cached in the local repository|resolution (?:is|will) not be reattempted/i;
  const failedDownload = /Could not transfer artifact|Could not resolve dependencies for project|PluginResolutionException|DependencyResolutionException/i;
  if (cachedFailure.test(log) || failedDownload.test(log)) return 'resolution';
}

function repairMaven(log) {
  const problem = mavenFailure(log);
  if (!problem) return;
  if (problem === 'resolution') {
    console.log('Retrying Maven dependency resolution with forced updates...');
    return { command: mavenCommand(process.platform, existsSync(mavenCache)) + ' -U' };
  }
  // Keep the user's shared .m2 intact. The wrapper and artifacts both need a fresh cache.
  console.log('Damaged Maven files detected. Downloading fresh copies under target/kaaj-maven...');
  if (existsSync(mavenCache)) renameSync(mavenCache, mavenCache + '.broken-' + Date.now());
  mkdirSync(mavenCache, { recursive: true });
  return { command: mavenCommand(process.platform, true), env: { MAVEN_USER_HOME: mavenCache } };
}

function installFrontend() {
  console.log('Restoring frontend dependencies from web/package-lock.json...');
  // npm ci clears node_modules before fetching packages. Keep the old tree until the new one works.
  const modules = join(web, 'node_modules');
  const previous = join(root, 'target', `kaaj-npm-backup-${process.pid}-${Date.now()}`);
  const hasBackup = existsSync(modules);
  if (hasBackup) renameSync(modules, previous);
  try {
    run('npm ci --include=dev --include=optional --no-audit --no-fund', web);
    run('node check-dependencies.mjs', web);
  } catch (error) {
    if (hasBackup) {
      rmSync(modules, { recursive: true, force: true });
      renameSync(previous, modules);
      console.warn('Frontend repair failed. Restored the previous packages.');
    }
    throw error;
  }
  if (hasBackup) rmSync(previous, { recursive: true, force: true });
}

function frontendHealthy() {
  return existsSync(join(web, 'node_modules', '.bin', windows ? 'vite.cmd' : 'vite')) &&
    probe('npm ls --all --include=dev --silent', 60000, web).status === 0 &&
    probe('node check-dependencies.mjs', 30000, web).status === 0;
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

export function composeCommand() {
  if (probe('docker compose version').status === 0) return 'docker compose';
  if (probe('docker-compose version').status === 0) return 'docker-compose';
}

async function docker(allowSudo) {
  if (probe('docker --version').status !== 0) throw new Error('Install Docker with Compose and put docker on PATH.');
  const canElevate = allowSudo && process.platform === 'linux' && process.getuid() !== 0;
  let prefix = '';
  const ready = () => {
    const result = probe(`${prefix}docker info`, 10000);
    if (result.status === 0) return true;
    if (/WSL integration/i.test(result.stderr)) {
      throw new Error('Enable this distribution in Docker Desktop > Settings > Resources > WSL integration, or use start.cmd on Windows.');
    }
    if (canElevate && !prefix && /permission denied/i.test(result.stderr) && /\/run\/docker\.sock/.test(result.stderr)) {
      console.log('The local Docker socket requires administrator access. Using sudo for Docker only.');
      run('sudo -v');
      prefix = 'sudo -n --preserve-env=KAAJ_DB_PORT,DB_PASSWORD,COMPOSE_PROJECT_NAME ';
      return probe(`${prefix}docker info`, 10000).status === 0;
    }
    return false;
  };
  if (!ready()) {
    console.log('Starting Docker…');
    const message = 'Complete Docker Desktop setup or start Docker Engine, then check docker info and retry.';
    if (probe('docker desktop start --detach', 15000).status !== 0 && !desktopFallback()) {
      if (!canElevate || probe('systemctl cat docker.service').status !== 0) throw new Error(message);
      run('sudo systemctl start docker');
    }
    await waitFor(ready, message, 180);
  }
  const compose = composeCommand();
  if (!compose) throw new Error('Install Docker Compose to start the Kaaj database.');
  return prefix + compose;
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

export async function startServices({ allowSudo = false, javaHome } = {}) {
  if (Number(process.versions.node.split('.')[0]) < 24) throw new Error('Kaaj needs Node.js 24 or later.');
  const compose = await docker(allowSudo);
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
    javaHome ??= findJdk();
    if (!javaHome) throw new Error('Kaaj needs JDK 25. Run start.cmd or sh start.sh to install it.');
    const localCache = existsSync(mavenCache);
    await start('backend', mavenCommand(process.platform, localCache), root, {
      JAVA_HOME: javaHome,
      ...(localCache && { MAVEN_USER_HOME: mavenCache }),
      SERVER_ADDRESS: '127.0.0.1', SERVER_PORT: String(backend.port), SPRING_DOCKER_COMPOSE_ENABLED: 'false',
      KAAJ_DB_PORT: String(db),
    }, () => kaajReady(api), repairMaven);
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
    const healthy = frontendHealthy();
    if (!healthy) installFrontend();
    const command = `npm run dev -- --port ${ui.port}`;
    await start('frontend', command, web, { KAAJ_BACKEND: api }, () => webReady(frontend), log => {
      if (!healthy || !/MODULE_NOT_FOUND|ERR_DLOPEN_FAILED|Cannot find native binding|Cannot find package|Cannot find module/i.test(log)) return;
      installFrontend();
      return { command };
    });
  }
  console.log(`Frontend ready at ${frontend}`);
  writeFileSync(cache, JSON.stringify({ db, backend: backend.port, frontend: ui.port }));
  return { api, frontend };
}
