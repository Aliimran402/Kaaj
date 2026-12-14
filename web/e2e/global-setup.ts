import { execFileSync, spawn, type ChildProcess } from 'node:child_process';
import { existsSync, mkdirSync, openSync, readdirSync, readFileSync, rmSync } from 'node:fs';
import path from 'node:path';
import { BACKEND_LOG, E2E_ADMIN, E2E_DATABASE, E2E_PORT, OUTPUT, REPO } from './backend.ts';

const BASE = `http://localhost:${E2E_PORT}`;
const START_TIMEOUT_MS = 180_000;

/**
 * Before the tests: a fresh kaaj_e2e database in the Docker Postgres (docker compose's "db"), then the packaged app
 * (target/kaaj-*.jar, built with -Pweb so that it serves the web app too) on its own port. Sign-up codes go to its log
 * (kaaj.mail.log-only), no AI key is passed (screening and matching work on the rules, the same on every run), and its
 * uploads stay under target/e2e. Returns the teardown: the app is stopped after the tests.
 */
export default async function globalSetup() {
  if (!/^kaaj_e2e\w*$/.test(E2E_DATABASE)) {
    throw new Error(`KAAJ_E2E_DATABASE must start with kaaj_e2e (it is dropped on every run): ${E2E_DATABASE}`);
  }
  const jar = findJar();
  if (await reply(`${BASE}/`)) throw new Error(`Port ${E2E_PORT} is in use. Stop what runs there or set KAAJ_E2E_PORT.`);

  const dbAddress = execFileSync('docker', ['compose', 'port', 'db', '5432'], { cwd: REPO, encoding: 'utf8' });
  const dbPort = dbAddress.trim().match(/:(\d+)$/)?.[1];
  if (!dbPort) throw new Error('Cannot determine the published port of the Compose database.');
  recreateDatabase();
  rmSync(OUTPUT, { recursive: true, force: true });
  mkdirSync(OUTPUT, { recursive: true });

  const log = openSync(BACKEND_LOG, 'w');
  const backend = spawn(
    'java',
    [
      '-jar',
      jar,
      `--server.port=${E2E_PORT}`,
      `--spring.datasource.url=jdbc:postgresql://localhost:${dbPort}/${E2E_DATABASE}`,
      '--spring.docker.compose.enabled=false',
      // Never e-mail the made-up addresses: the codes are read from the log
      '--kaaj.mail.log-only=true',
      `--kaaj.admin.email=${E2E_ADMIN.email}`,
      `--kaaj.admin.password=${E2E_ADMIN.password}`,
      `--kaaj.files.dir=${path.join(OUTPUT, 'uploads')}`,
      '--spring.ai.google.genai.api-key=',
      '--logging.level.app.kaaj=info',
    ],
    // From the project folder, so that the app reads .env (the database password) as it does in dev
    { cwd: REPO, stdio: ['ignore', log, log], windowsHide: true },
  );

  try {
    await waitUntilUp(backend);
  } catch (error) {
    stop(backend);
    throw error;
  }
  return () => stop(backend);
}

function findJar(): string {
  const target = path.join(REPO, 'target');
  const jar = existsSync(target) ? readdirSync(target).find((name) => /^kaaj-.*\.jar$/.test(name)) : undefined;
  if (!jar) {
    throw new Error('No app to test. Build it first, from the project folder: .\\mvnw.cmd -Pweb -DskipTests package');
  }
  return path.join(target, jar);
}

function recreateDatabase() {
  execFileSync(
    'docker',
    ['compose', 'exec', '-T', 'db', 'psql', '-U', 'kaaj', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1',
      '-c', `DROP DATABASE IF EXISTS ${E2E_DATABASE} WITH (FORCE)`, '-c', `CREATE DATABASE ${E2E_DATABASE}`],
    { cwd: REPO, stdio: 'pipe' },
  );
}

async function waitUntilUp(backend: ChildProcess) {
  const deadline = Date.now() + START_TIMEOUT_MS;
  while (Date.now() < deadline) {
    if (backend.exitCode !== null) throw new Error(`The app stopped (exit ${backend.exitCode}).\n${logTail()}`);
    if ((await reply(`${BASE}/api/v1/taxonomy/occupations`))?.ok) {
      const page = await fetch(`${BASE}/`);
      if (!(page.headers.get('content-type') ?? '').startsWith('text/html')) {
        throw new Error('The jar has no web app in it. Build it with the web profile: .\\mvnw.cmd -Pweb -DskipTests package');
      }
      return;
    }
    await new Promise((resolve) => setTimeout(resolve, 1000));
  }
  throw new Error(`The app did not start within ${START_TIMEOUT_MS / 1000} s.\n${logTail()}`);
}

/** The response, or null when nothing listens there. */
async function reply(url: string): Promise<Response | null> {
  try {
    return await fetch(url, { signal: AbortSignal.timeout(2000) });
  } catch {
    return null;
  }
}

function logTail(): string {
  try {
    return readFileSync(BACKEND_LOG, 'utf8').split('\n').slice(-40).join('\n');
  } catch {
    return '';
  }
}

function stop(backend: ChildProcess) {
  if (backend.exitCode !== null || backend.pid === undefined) return;
  if (process.platform === 'win32') {
    try {
      execFileSync('taskkill', ['/pid', String(backend.pid), '/T', '/F'], { stdio: 'ignore' });
    } catch {
      // already gone
    }
  } else {
    backend.kill('SIGTERM');
  }
}
