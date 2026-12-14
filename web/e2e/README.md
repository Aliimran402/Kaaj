# End-to-end tests (Playwright)

They drive the packaged app in a real browser: signing up with the emailed code, signing out and in, a post reaching a
matching job seeker's "Jobs for you", one-click apply, and the employer's applicants ranked by fit. A private course certificate is also uploaded, reviewed by an admin, and shown as a badge on the seeker’s profile.

```powershell
# 1. From the project folder: the app with the web app inside (once, and after each change)
.\mvnw.cmd -Pweb -DskipTests package

# 2. From web/: once, Playwright's browser (or use Edge or Chrome, below)
npx playwright install chromium

# 3. From web/, with Docker's database running (docker compose up -d)
npm run e2e
```

To use the browser already on the computer instead of step 2: `$env:KAAJ_E2E_BROWSER="msedge"; npm run e2e`.

What a run does (`global-setup.ts`):

- It makes a fresh database, `kaaj_e2e`, in the Docker Postgres. The dev database `kaaj` is never touched. Only names
  starting with `kaaj_e2e` are allowed, because the database is dropped on every run.
- It starts `target/kaaj-*.jar` on port 8092, not 8080 or 8081, so it runs beside the dev servers, and stops it after the
  tests.
- It reads the database password from `.env`, as dev does.
- It never sends mail: the sign-up codes go to `target/e2e/backend.log` and the tests read them there. The accounts use
  made-up `@e2e.kaaj.test` addresses.
- It gives no Gemini key, so screening and matching run on the rules and every run gives the same results.
- It creates its own admin, `admin@e2e.kaaj.test`. Uploads go to `target/e2e/uploads`.

The tests' set-up (profiles, the admin's approval, the post) goes through the API. The screens each test is about are
driven as people use them. On a failure, `npx playwright show-report` shows the steps, screenshots and a trace.

Settings: `KAAJ_E2E_PORT` (8092), `KAAJ_E2E_DATABASE` (`kaaj_e2e`), `KAAJ_E2E_BROWSER` (Playwright's Chromium).
