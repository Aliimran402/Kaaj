# Kaaj – The Job (CSE471, Group 08)

AI-powered job search web app for blue-collar workers in Bangladesh. Bangla is the default language, English second.

## Stack
- Backend: Spring Boot 4.1.2, Java 25 (Temurin), Maven wrapper (.\mvnw.cmd), Spring Modulith
- Database: PostgreSQL 18 + pgvector + PostGIS in Docker (compose.yaml, docker/db/Dockerfile), Flyway migrations
- Frontend: web/ — React 19.3 + TypeScript 7.0 (Vite 8.3), Tailwind CSS 4.3, React Router 8.5, TanStack Query 5.108, React Hook Form 7.92 + Zod 4.6, i18next 27 (bn/en), lucide-react 1.74, Vitest 5.1, oxlint
  - Exact versions are pinned in web/package.json (the same ones Member-3 uses). Install with `npm ci`, not `npm install`.

## My setup (Windows, VS Code)
- Project in D:\Dev\kaaj; Maven repository in D:\Dev\.m2\repository (via ~/.m2/settings.xml)
- Docker database runs on port 5433 (a Windows PostgreSQL uses 5432)
- Run backend: .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"  (email codes are printed in the terminal)
- Run frontend (first time: `cd web; npm ci`): cd web; npm run dev  → http://localhost:5173 (Vite proxies /api, /oauth2, /login/oauth2 to :8080)
  - Backend on another port: set KAAJ_BACKEND, e.g. `$env:KAAJ_BACKEND='http://localhost:8081'; npm run dev`
- Frontend checks (in web/): `npm test` (Vitest), `npm run lint` (oxlint), `npm run typecheck`, `npm run build`
  - Run `npm test` from PowerShell. From cmd or Git Bash opened at `d:\…` (lower-case drive letter), Vitest fails with
    "Vitest failed to find the runner"; `cd D:\Dev\kaaj\web` (upper-case D:) first fixes it.
- Google sign-in in dev: put GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET in .env, and register the redirect URI
  http://localhost:5173/login/oauth2/code/google in Google Cloud Console. The Vite proxy keeps the browser's Host header,
  so Spring builds its redirects for :5173 and the whole sign-in stays on the dev server.
- Secrets are in .env (never commit it)

## Rules
- Modules are packages under app.kaaj (identity, shared, profile, job, employer, ...). Other modules use only a module's top-level package, never its internal/ package.
- API under /api/v1; errors are ProblemDetail with a "code"; messages in both messages.properties and messages_bn.properties.
- Every UI text goes in both src/i18n/bn.ts and src/i18n/en.ts. bn.ts defines the keys; en.ts is typed against it, so a missing key fails the type check.
- Flyway: never edit a merged migration. Shared setup uses V1–V9; feature MX-Y uses VXY0–VXY9.
- UI style follows our Figma: blue #2459A5, light-blue banner #EDF1FA, page background #F6F5F1, white rounded cards.
- Session login with CSRF (XSRF-TOKEN cookie → X-XSRF-TOKEN header).
- Frontend conventions:
  - Call the API only through `apiFetch` in web/src/lib/api.ts (session cookie, CSRF header, Accept-Language, `ApiError` from ProblemDetail).
  - Pages reach the server only through TanStack Query hooks in `features/<feature>/api.ts`.
  - Reuse web/src/components/ui.tsx (Button, ButtonLink, TextLink, Card, Container, PageBanner, Badge, Alert, ErrorAlert, TextField, PasswordField, Spinner).
  - Pages for signed-in users go under `<RequireRole roles={[...]} />` in web/src/routes.tsx; load employer and admin pages lazily.
  - Header links: add them in `useNavLinks()` in web/src/components/AppLayout.tsx.
  - Numbers on screen: `formatNumber` in web/src/lib/format.ts (Bangla digits and lakh grouping); `toAsciiDigits` before sending typed numbers to the API.
  - Zod messages are i18n keys (validation.*), so form errors follow the language switch.
  - Mobile-first: every page must work at 360 px wide, with touch targets of at least 44 px.
- lucide-react 1.x renamed some icons: CircleExclamationPoint (not CircleAlert), TriangleExclamationPoint, CircleQuestionMark, Building (not Building2).

## Done so far
- Project setup, Docker database, Flyway V1 (app_user, email_code, audit_log)
- identity module: email sign-up with 6-digit code, login, logout, Google sign-in, roles (SEEKER, EMPLOYER, ADMIN), first admin from .env, GET /api/v1/me
  - Fixed: asking for a new code within 60 s returned 500; it now returns 429 auth.code.too-soon (EmailCodeService.send has noRollbackFor).
  - Dev profile: Google sign-in now returns to the web app (/), not /api/v1/me.
- web/:
  - Layout: header with বাংলা/English switch and account menu, footer, and a notice when the server can't be reached.
  - Home: a landing page for guests; for signed-in users, their account and upcoming features.
  - Register: job seeker or employer, then Google or email + password.
  - Verify: 6-digit code; accepts Bangla digits, sends itself when complete, 60 s resend timer.
  - Login: handles an unconfirmed email (sends a new code) and the Google ?error= codes.
  - Also: 404 page, route guards (RequireRole, GuestOnly), and 41 Vitest tests.
- M1-3 Employer profile and verification (Member-3's feature, layout from his web app, Kaaj's design):
  - Flyway V130 (table `employer`, with CHECKs for the verification rules); module `employer` (public: `EmployerDirectory`,
    `EmployerSummary.verified()` = the "Verified" badge for job posts, events `EmployerVerified`/`EmployerRejected`).
  - API: `GET/PUT /api/v1/employer/profile` · `POST /api/v1/employer/profile/document` (multipart: file, documentType)
    · `POST /api/v1/employer/profile/submit` · `GET /api/v1/admin/employers?status=PENDING|VERIFIED|REJECTED&cursor=&size=`
    · `GET /api/v1/admin/employers/counts` · `GET /api/v1/admin/employers/{id}` · `GET /api/v1/admin/employers/{id}/document`
    · `POST /api/v1/admin/employers/{id}/verification` (`{"decision":"APPROVE"|"REJECT","reason":"..."}`; REJECT needs a reason).
  - Shared: `FileStore` (files on disk under `kaaj.files.dir`, type checked from the bytes, images re-encoded), `Cursor`/`CursorPage`,
    `AuditLog` (admin decisions go to `audit_log`), `UserDirectory`. MeController now goes through AuthService (MVC).
  - web/: `/employer/profile` (form, map pin, document upload, status panel with the badge preview) and `/admin/verification`
    (queue with tabs, document preview, approve/reject). Links in the header, the account menu and the signed-in home page.
  - MVC is checked by tests: `MvcLayersTest` (controllers never touch repositories/SQL/files) and `web/src/architecture.test.ts`
    (pages never call the server; only `features/*/api.ts` hooks do).
  - Tests: `.\mvnw.cmd test` (unit tests + `EmployerVerificationFlowTests`, which runs on a fresh PostgreSQL built from
    docker/db/Dockerfile by Testcontainers: needs Docker Desktop, skipped without it); `cd web; npm test`.
- M1-2 Job seeker profile (Member-2, Shafin; layout from the Figma "My profile" / "Edit profile" screens, Kaaj's colours):
  - Flyway V120 (`seeker_profile`, `seeker_experience`, with CHECKs); module `seeker` (public: `SeekerDirectory`,
    `SeekerSummary` without the phone number, enums `Language`, `EducationLevel`, `WagePeriod`, `JobType`, `WorkShift`).
  - API (SEEKER only): `GET/PUT /api/v1/seeker/profile` (PUT sends the whole form; empty fields are cleared)
    · `POST/DELETE/GET /api/v1/seeker/profile/photo` (JPEG/PNG up to 3 MB, re-encoded; only the owner can open it).
    The response has `completeness` (0–100) and `missing` (`[{field, points}]`, biggest gain first).
  - Completeness weights (Completeness.java, 100 in all): main occupation 14, photo 10, skills 10, education 10,
    expected wage 10, name 8, phone 8, experience 8, shifts 8, home area 6, preferred area 6, job type 2.
  - Shared: `Taxonomy` (about 40 occupations and 50 skills in Bangla/English, searchable in Banglish) at public
    `GET /api/v1/taxonomy/occupations?q=` and `/skills?occupation=&q=`; profiles store occupation codes. A starting list in
    code (`StaticTaxonomy`) until Member-3's taxonomy arrives; keep the codes when merging. `FileKind.PHOTO`.
  - web/: `/seeker/profile` (profile, strength ring, what is missing) and `/seeker/profile/edit` (form, photo, skills with
    suggestions, work history, map pin). "My profile" in the header and on the signed-in home page.
  - Tests: `SeekerProfileTest`, `StaticTaxonomyTest`, `SeekerProfileFlowTests` (Docker), web `features/seeker-profile/*.test.*`.

## Open points
- Google sign-in credentials and redirect URI (see "My setup").
- Build web/ into the Spring Boot jar (frontend-maven-plugin) and serve index.html for client routes; needed for deployment and for Google redirects on the deployed app.
- Agree with Member-3 (Ahsan) on the translation files: this repo uses bn.ts/en.ts, his web app uses bn.json/en.json.
- Playwright end-to-end tests for sign-up and sign-in.

## Requirements
Full spec: docs/Kaaj_The_Job_Project_Context_1.md and docs/Kaaj_Module_1_Build_Prompts.md
(not in the repo yet: copies are in D:\Courses\CSE471\Kaaj_The_Job\Kaaj_The_Job\, with the Module 2 and 3 build prompts and
Member-3's status in Kaaj_Web_App_Member3_Update.md)
