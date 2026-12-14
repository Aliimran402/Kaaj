import assert from 'node:assert/strict';
import test from 'node:test';
import { generateJobs } from '../generate-jobs.mjs';
import { areas, sectors } from './catalog.mjs';
import { submitJobs } from './employer.mjs';

test('each batch covers five sectors, 20 occupations and 20 different map pins', () => {
  for (let i = 0; i < 25; i++) {
    const jobs = generateJobs();
    assert.equal(jobs.length, 20);
    for (const field of ['occupation', 'titleEn', 'titleBn', 'areaName']) {
      assert.equal(new Set(jobs.map(job => job[field])).size, 20);
    }
    assert.equal(new Set(jobs.map(job => [job.latitude, job.longitude].join(','))).size, 20);
    for (const sector of sectors) {
      assert.equal(jobs.filter(job => sector.roles.some(role => role.code === job.occupation)).length, 4);
    }
    assert.ok(jobs.every(job => !('email' in job || 'employer' in job || 'employerId' in job)));
    assert.deepEqual(new Set(jobs.map(job => job.jobType)), new Set(['FULL_TIME', 'PART_TIME', 'TEMPORARY']));
    assert.deepEqual(new Set(jobs.map(job => job.shift)), new Set(['DAY', 'NIGHT', 'FLEXIBLE']));
    assert.deepEqual(new Set(jobs.map(job => job.wagePeriod)), new Set(['DAILY', 'MONTHLY']));
  }
});

test('the catalog fits Kaaj title, skill and document constraints', () => {
  const roles = sectors.flatMap(sector => sector.roles);
  assert.equal(new Set(roles.map(role => role.code)).size, roles.length);
  for (const role of roles) {
    assert.ok(role.skills.length > 0 && role.skills.length <= 10);
    assert.ok(role.skills.every(skill => skill.length <= 60));
    if (role.document) {
      assert.ok(role.document === 'CERT:' + role.code || /^DRIVING_PRO_(LIGHT|HEAVY|MOTORCYCLE)$/.test(role.document));
    }
    for (const [en, bn] of areas) {
      assert.ok(`${role.en} — ${en}`.length <= 120);
      assert.ok(`${role.bn} — ${bn}`.length <= 120);
    }
  }
});

test('posts have both languages, valid hours, positive wage ranges and a future deadline', () => {
  // The date has already rolled over to January 2 in Dhaka.
  for (const job of generateJobs(Date.parse('2026-01-01T19:00:00Z'))) {
    for (const field of ['title', 'description']) {
      assert.match(job[field + 'Bn'], /\p{Script=Bengali}/u);
      assert.doesNotMatch(job[field + 'Bn'], /[a-z]/i);
      assert.match(job[field + 'En'], /[a-z]/i);
      assert.doesNotMatch(job[field + 'En'], /\p{Script=Bengali}/u);
    }
    assert.match(job.hours, /^([01]\d|2[0-3]):00-([01]\d|2[0-3]):00$/);
    assert.ok(job.wageMin > 0 && job.wageMax >= job.wageMin);
    assert.ok(job.deadline >= '2026-01-09' && job.deadline <= '2026-02-01');
    assert.ok(job.openings >= 1 && job.openings <= 1000);
  }
});

const credentials = { email: 'owner@example.invalid', password: 'test-only' };
const api = 'http://127.0.0.1:8081';

function mockApi(t, login) {
  const calls = [];
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    const path = url.slice((api + '/api/v1/').length);
    calls.push({ path, ...options });
    if (path === 'auth/csrf') {
      return new Response(null, { status: 204, headers: { 'Set-Cookie': 'XSRF-TOKEN=token; Path=/' } });
    }
    if (path === 'auth/login') return login;
    if (path === 'auth/logout') return new Response(null, { status: 204 });
    if (path === 'employer/jobs/demo-batch') return Response.json(JSON.parse(options.body).jobs, { status: 201 });
    throw new Error('Unexpected request');
  });
  return calls;
}

for (const [scenario, login] of [
  ['invalid credentials', new Response(null, { status: 401 })],
  ['suspended user', new Response(null, { status: 403 })],
  ['job seeker', Response.json({ status: 'ACTIVE', role: 'SEEKER' })],
  ['admin', Response.json({ status: 'ACTIVE', role: 'ADMIN' })],
]) {
  test(`${scenario} cannot generate or submit jobs`, async t => {
    const calls = mockApi(t, login);
    await assert.rejects(submitJobs(api, credentials, () => assert.fail('Unexpected generation')),
      { message: "Email doesn't exist." });
    assert.ok(!calls.some(call => call.path.startsWith('employer/')));
    if (login.ok) assert.equal(calls.at(-1).path, 'auth/logout');
  });
}

test('the employer session submits one batch with CSRF and only sends the password to login', async t => {
  const calls = mockApi(t, Response.json({ status: 'ACTIVE', role: 'EMPLOYER' }, {
    headers: { 'Set-Cookie': 'JSESSIONID=session; HttpOnly' },
  }));
  const jobs = await submitJobs(api, credentials, generateJobs);
  assert.equal(jobs.length, 20);
  assert.deepEqual(calls.map(call => call.path), [
    'auth/csrf', 'auth/login', 'auth/csrf', 'employer/jobs/demo-batch', 'auth/logout',
  ]);
  assert.match(calls[3].headers.Cookie, /JSESSIONID=session/);
  assert.equal(calls[3].headers['X-XSRF-TOKEN'], 'token');
  assert.deepEqual(calls.filter(call => call.body?.includes(credentials.password)).map(call => call.path), ['auth/login']);
});
