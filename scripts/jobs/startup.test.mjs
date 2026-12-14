import assert from 'node:assert/strict';
import { once } from 'node:events';
import { existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { createServer } from 'node:net';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { parseEnv } from 'node:util';
import { freePort, localConfig, readPorts } from './local-config.mjs';
import { mavenCommand, mavenFailure, servicePort } from './services.mjs';

function checkout(t) {
  const root = mkdtempSync(join(tmpdir(), 'Kaaj portable '));
  t.after(() => rmSync(root, { recursive: true, force: true }));
  return root;
}

test('a fresh checkout gets independent secrets that survive later launches', t => {
  const root = checkout(t);
  const path = join(root, '.env');
  localConfig(root, {});
  const contents = readFileSync(path, 'utf8');
  const { DB_PASSWORD, KAAJ_CODE_SECRET } = parseEnv(contents);
  assert.match(DB_PASSWORD, /^[0-9a-f]{64}$/);
  assert.match(KAAJ_CODE_SECRET, /^[0-9a-f]{64}$/);
  assert.notEqual(DB_PASSWORD, KAAJ_CODE_SECRET);
  localConfig(root, {});
  assert.equal(readFileSync(path, 'utf8'), contents);
});

test('existing database credentials and incomplete configuration are never replaced', t => {
  const root = checkout(t);
  const path = join(root, '.env');
  assert.throws(() => localConfig(root, {}, true), /DB_PASSWORD/);
  assert.ok(!existsSync(path));
  writeFileSync(path, 'DB_PASSWORD=already-set\n');
  assert.throws(() => localConfig(root, {}), /KAAJ_CODE_SECRET/);
  assert.equal(readFileSync(path, 'utf8'), 'DB_PASSWORD=already-set\n');
});

test('per-machine port preferences accept environment overrides and reject invalid or duplicate ports', t => {
  const root = checkout(t);
  writeFileSync(join(root, '.env'), 'KAAJ_BACKEND_PORT=9000\nKAAJ_DB_PORT=5555\nKAAJ_FRONTEND_PORT=5174\n');
  const env = { DB_PASSWORD: 'local', KAAJ_CODE_SECRET: 'local', KAAJ_BACKEND_PORT: '9001' };
  assert.deepEqual(localConfig(root, env), { db: 5555, backend: 9001, frontend: 5174 });
  for (const value of ['99999', '-1', '0', '8080 --host', '5174']) {
    assert.throws(() => localConfig(root, { ...env, KAAJ_BACKEND_PORT: value }), /port/);
  }
});

test('busy ports are skipped and the selected port can be reused', async t => {
  const server = createServer().listen(0, '127.0.0.1');
  t.after(() => server.close());
  await once(server, 'listening');
  const busy = server.address().port;
  const chosen = await freePort([busy]);
  assert.notEqual(chosen, busy);
  assert.equal(await freePort([chosen]), chosen);
});

test('a stopped checkout restarts on its saved port without adopting a different Kaaj instance', async () => {
  const saved = await freePort([]);
  const probes = [];
  const service = await servicePort('backend', undefined, saved, [8080, 8081], '127.0.0.1', async url => {
    probes.push(url);
    return url.endsWith(':8081');
  });
  assert.deepEqual(probes, [`http://127.0.0.1:${saved}`]);
  assert.deepEqual(service, { port: saved, running: false });
});

test('a pinned port takes precedence over a previous selection', async () => {
  const service = await servicePort('frontend', 5234, 5174, [5173], 'localhost',
    async url => url === 'http://localhost:5234');
  assert.deepEqual(service, { port: 5234, running: true });
});

test('unreadable and stale cache files do not prevent startup', t => {
  const path = join(checkout(t), 'generator-ports.json');
  assert.deepEqual(readPorts(path), {});
  for (const text of ['{', '{"frontend":"not-a-port"}', '{"backend":70000}']) {
    writeFileSync(path, text);
    assert.deepEqual(readPorts(path), {});
  }
  const ports = { db: 5401, backend: 8082, frontend: 5200 };
  writeFileSync(path, JSON.stringify(ports));
  assert.deepEqual(readPorts(path), ports);
});

test('the Maven wrapper works without a Unix executable bit', () => {
  assert.match(mavenCommand('win32'), /^\.\\mvnw\.cmd /);
  for (const platform of ['darwin', 'linux']) {
    assert.match(mavenCommand(platform), /^sh \.\/mvnw /);
  }
});

test('a broken Maven cache uses a private replacement while failed downloads only need an update', () => {
  assert.equal(mavenFailure('error reading lib.jar; zip END header not found'), 'corrupt');
  assert.equal(mavenFailure('Non-parseable POM C:\\Users\\Me\\.m2\\repository\\lib.pom'), 'corrupt');
  assert.equal(mavenFailure('/home/me/.m2/wrapper/dists/maven/bin/mvn: not found'), 'corrupt');
  assert.equal(mavenFailure('Failure was cached in the local repository'), 'resolution');
  assert.equal(mavenFailure('Could not transfer artifact org.example:lib:jar:1.0'), 'resolution');
  assert.match(mavenCommand('win32', true), /-Dmaven\.repo\.local=target\/kaaj-maven\/repository/);
  assert.doesNotMatch(mavenCommand('linux'), /maven\.repo\.local/);
});

test('application and source errors do not trigger dependency repairs', () => {
  for (const message of ['Port 8080 was already in use', 'Non-parseable POM /project/pom.xml',
    'Compilation failure: cannot find symbol', 'Flyway migration failed', 'password authentication failed']) {
    assert.equal(mavenFailure(message), undefined);
  }
});
