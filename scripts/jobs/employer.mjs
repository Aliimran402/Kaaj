import { createInterface } from 'node:readline/promises';
import { Writable } from 'node:stream';

export async function promptCredentials() {
  if (!process.stdin.isTTY) throw new Error('Run the generator in an interactive terminal to sign in.');
  let hidden = false;
  const output = new Writable({
    write(chunk, encoding, done) {
      if (!hidden) process.stdout.write(chunk);
      done();
    },
  });
  const terminal = createInterface({ input: process.stdin, output, terminal: true, historySize: 0 });
  const cancel = new AbortController();
  terminal.once('SIGINT', () => cancel.abort());
  terminal.once('close', () => cancel.abort());
  try {
    const email = await terminal.question('Employer email: ', { signal: cancel.signal });
    hidden = true;
    process.stdout.write('Password (hidden): ');
    const password = await terminal.question('', { signal: cancel.signal });
    return { email: email.trim(), password };
  } finally {
    terminal.close();
    process.stdout.write('\n');
  }
}

// Keep the terminal session separate from the browser. Only the local Kaaj API receives credentials.
export async function submitJobs(api, credentials, makeJobs) {
  const cookies = new Map();
  async function request(path, body) {
    const headers = { Cookie: [...cookies].map(([k, v]) => `${k}=${v}`).join('; ') };
    if (body) {
      const token = cookies.get('XSRF-TOKEN');
      if (!token) throw new Error('Kaaj did not issue a CSRF token. Check the backend.');
      headers['X-XSRF-TOKEN'] = decodeURIComponent(token);
      headers['Content-Type'] = 'application/json';
    }
    const response = await fetch(api + '/api/v1/' + path, {
      method: body ? 'POST' : 'GET',
      body: body && JSON.stringify(body),
      headers, redirect: 'error', signal: AbortSignal.timeout(60000),
    });
    for (const cookie of response.headers.getSetCookie()) {
      const pair = cookie.split(';', 1)[0];
      const key = pair.slice(0, pair.indexOf('='));
      const value = pair.slice(pair.indexOf('=') + 1);
      if (value) cookies.set(key, value);
      else cookies.delete(key);
    }
    return response;
  }

  const denied = "Email doesn't exist.";
  if (!credentials.email || !credentials.password) throw new Error(denied);
  await request('auth/csrf');
  const login = await request('auth/login', credentials);
  if ([400, 401, 403].includes(login.status)) throw new Error(denied);
  if (!login.ok) throw new Error(`Kaaj login failed (HTTP ${login.status}).`);
  try {
    const user = await login.json();
    if (user.role !== 'EMPLOYER' || user.status !== 'ACTIVE') throw new Error(denied);
    await request('auth/csrf');
    const response = await request('employer/jobs/demo-batch', { jobs: makeJobs() });
    const result = await response.json();
    if (result.code === 'job.employer-profile-missing') {
      throw new Error('Sign-in succeeded. Create your employer profile in Kaaj before posting jobs.');
    }
    if (!response.ok) throw new Error(`Kaaj rejected the batch (${result.code ?? response.status}).`);
    return result;
  } finally {
    try {
      if (!cookies.has('XSRF-TOKEN')) await request('auth/csrf');
      const logout = await request('auth/logout', {});
      if (!logout.ok) throw new Error();
    } catch {
      console.warn('Kaaj could not confirm logout. The terminal session was discarded.');
    }
  }
}
