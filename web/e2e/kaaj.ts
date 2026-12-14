import { test as base, expect, request, type APIRequestContext, type Browser, type BrowserContext } from '@playwright/test';
import { readFile } from 'node:fs/promises';
import { BACKEND_LOG, E2E_ADMIN, E2E_PORT } from './backend.ts';

// Helpers for the end-to-end tests: made-up accounts, the sign-up codes from the backend's log, API calls for the
// steps a test only needs done (a test drives the screens it is about), and pages shown in English.

export { expect };

export const BASE_URL = `http://localhost:${E2E_PORT}`;
export const PASSWORD = 'e2e-password-123';
const ENGLISH = { content: "localStorage.setItem('kaaj.language', 'en');" };

/** Each test's page shows Kaaj in English (Bangla is the default), so the steps read as the screens do. */
export const test = base.extend({
  // (Playwright's fixture callback, named `provide` here so the React hook lint rule doesn't take it for use())
  context: async ({ context }, provide) => {
    await context.addInitScript(ENGLISH);
    await provide(context);
  },
});

let made = 0;

/** A new address on the reserved .test domain. The backend only logs mail in these tests, so nothing is sent. */
export function newEmail(who: string): string {
  made += 1;
  return `${who}-${Date.now()}-${made}@e2e.kaaj.test`;
}

/** The newest sign-up code the backend logged for this address. */
export async function codeFor(email: string): Promise<string> {
  const pattern = new RegExp(`\\[DEV EMAIL\\] code for ${email.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}: (\\d+)`, 'g');
  const deadline = Date.now() + 10_000;
  for (;;) {
    const codes = [...(await readFile(BACKEND_LOG, 'utf8')).matchAll(pattern)].map((match) => match[1]);
    if (codes.length > 0) return codes[codes.length - 1];
    if (Date.now() > deadline) throw new Error(`No sign-up code in ${BACKEND_LOG} for ${email}`);
    await new Promise((resolve) => setTimeout(resolve, 250));
  }
}

/** A signed-in account: its API session (cookies), for the steps done without the screens. */
export type Account = { email: string; api: APIRequestContext };

type Body = { data?: unknown; multipart?: Record<string, string | { name: string; mimeType: string; buffer: Buffer }> };

/** A call that changes something, with the CSRF token as the web app sends it; fails the test unless it succeeds. */
export async function send<T = unknown>(api: APIRequestContext, method: 'POST' | 'PUT' | 'PATCH' | 'DELETE', url: string,
  body: Body = {}): Promise<T> {
  const response = await api.fetch(url, { method, headers: { 'X-XSRF-TOKEN': await csrfToken(api) }, ...body });
  const text = await response.text();
  expect(response.ok(), `${method} ${url} answered ${response.status()}: ${text}`).toBe(true);
  return (text ? JSON.parse(text) : null) as T;
}

/** A GET that must succeed. */
export async function read<T = unknown>(api: APIRequestContext, url: string): Promise<T> {
  const response = await api.get(url);
  const text = await response.text();
  expect(response.ok(), `GET ${url} answered ${response.status()}: ${text}`).toBe(true);
  return JSON.parse(text) as T;
}

/** Spring Security's XSRF-TOKEN cookie; any response from /api sets it when the session has none yet. */
async function csrfToken(api: APIRequestContext): Promise<string> {
  const find = async () => (await api.storageState()).cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value;
  let token = await find();
  if (!token) {
    await api.get('/api/v1/me');
    token = await find();
  }
  return token ?? '';
}

/** A new account through the API: register, then the code from the log, which also signs it in. */
export async function signUp(role: 'SEEKER' | 'EMPLOYER'): Promise<Account> {
  const api = await request.newContext({ baseURL: BASE_URL });
  const email = newEmail(role.toLowerCase());
  await send(api, 'POST', '/api/v1/auth/register', { data: { email, password: PASSWORD, role } });
  await send(api, 'POST', '/api/v1/auth/verify-email', { data: { email, code: await codeFor(email) } });
  return { email, api };
}

export async function signIn(email: string, password: string): Promise<Account> {
  const api = await request.newContext({ baseURL: BASE_URL });
  await send(api, 'POST', '/api/v1/auth/login', { data: { email, password } });
  return { email, api };
}

/** The admin the backend made in the empty database. */
export function signInAsAdmin(): Promise<Account> {
  return signIn(E2E_ADMIN.email, E2E_ADMIN.password);
}

/** A browser window signed in as this account (its session cookie), in English. */
export async function windowFor(browser: Browser, account: Account): Promise<BrowserContext> {
  const context = await browser.newContext({ baseURL: BASE_URL, storageState: await account.api.storageState() });
  await context.addInitScript(ENGLISH);
  return context;
}
