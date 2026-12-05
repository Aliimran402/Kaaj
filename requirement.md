# Kaaj – The Job (CSE471, Group 08)

AI-powered job search web app for blue-collar workers in Bangladesh. Bangla is the default language, English second.

## Stack
- Backend: Spring Boot 4.1.2, Java 25 (Temurin), Maven wrapper (.\mvnw.cmd), Spring Modulith; tests also use MockMvc and Testcontainers
  - M1-1 added Spring AI 2.0.3 with Gemini (`spring-ai-starter-model-google-genai`; 2.0.x is the line built on Boot 4.1,
    2.1.x needs Boot 4.2), `spring-modulith-events-api` (`@ApplicationModuleListener`) and Apache Commons Text 1.15
    (Jaro-Winkler for the name check).
- Database: PostgreSQL 18 + pgvector + PostGIS in Docker (compose.yaml, docker/db/Dockerfile), Flyway migrations
- Frontend: web/ — React 19.3 + TypeScript 7.0 (Vite 8.3), Tailwind CSS 4.3, React Router 8.5, TanStack Query 5.108, React Hook Form 7.92 + Zod 4.6, i18next 27 (bn/en), lucide-react 1.74, Leaflet 1.9 (OpenStreetMap tiles), Vitest 5.1, oxlint
  - Exact versions are pinned in web/package.json (the same ones Member-3 uses). Install with `npm ci`, not `npm install`.

## My setup (Windows, VS Code)
- Project in D:\Dev\kaaj; Maven repository in D:\Dev\.m2\repository (via ~/.m2/settings.xml)
- Docker database runs on port 5433 (a Windows PostgreSQL uses 5432)
- Run backend: .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"  (email codes are printed in the terminal)
- Run frontend (first time: `cd web; npm ci`): cd web; npm run dev  → http://localhost:5173 (Vite proxies /api, /oauth2, /login/oauth2 to :8080)
  - Backend on another port: set KAAJ_BACKEND, e.g. `$env:KAAJ_BACKEND='http://localhost:8081'; npm run dev`
  - Run `npm ci` again after a pull that changes web/package.json (M1-3 added Leaflet).
- Backend tests: `.\mvnw.cmd test`
  - `KaajApplicationTests` needs the dev database on port 5433; without it the build fails. It runs without the dev
    profile, so it also fails until the app has applied the newer, lower-numbered migrations (V110, V120) once with
    the dev profile (see Flyway under "Rules").
  - `CredentialFlowTests`, `EmployerVerificationFlowTests`, `SeekerProfileFlowTests` and `JobFlowTests` start their own PostgreSQL (built
    from docker/db/Dockerfile): they need Docker Desktop and are skipped without it. The credential tests use a stand-in
    for Gemini (`StubCredentialReader`), so they never call a real AI service.
- Frontend checks (in web/): `npm test` (Vitest), `npm run lint` (oxlint), `npm run typecheck`, `npm run build`
  - Run `npm test` from PowerShell. From cmd or Git Bash opened at `d:\…` (lower-case drive letter), Vitest fails with
    "Vitest failed to find the runner"; `cd D:\Dev\kaaj\web` (upper-case D:) first fixes it.
- Google sign-in in dev: put GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET in .env, and register the redirect URI
  http://localhost:5173/login/oauth2/code/google in Google Cloud Console. The Vite proxy keeps the browser's Host header,
  so Spring builds its redirects for :5173 and the whole sign-in stays on the dev server.
- Secrets are in .env (never commit it). `.env.example` lists the variables: copy it to .env and fill it in.
  - Optional `KAAJ_FILES_DIR`: where uploads (documents, photos) are kept (default data/uploads, git-ignored).
  - Optional `GEMINI_API_KEY` (free key from https://aistudio.google.com/apikey): Gemini reads job seekers' licences and
    certificates (M1-1). Without it (or empty) the app still starts, logs a warning, and every document waits for an
    admin. The free tier may use what is sent: upload made-up SAMPLE documents only, never a real person's licence.

## Rules
- Modules are packages under app.kaaj (identity, shared, seeker, employer, credential, job, ...). Other modules use only a module's top-level package, never its internal/ package (`ModularityTests` checks this).
  - `credential` reads profile names through `SeekerDirectory`, so `seeker` must not use `credential` (Spring Modulith refuses the cycle). Read badges through `CredentialBadges` instead.
- API under /api/v1; errors are ProblemDetail with a "code"; messages in both messages.properties and messages_bn.properties.
- Every UI text goes in both src/i18n/bn.ts and src/i18n/en.ts. bn.ts defines the keys; en.ts is typed against it, so a missing key fails the type check.
- Flyway: never edit a merged migration. Shared setup uses V1–V9; feature MX-Y uses VXY0–VXY9.
  - M1-1's V110 and M1-2's V120 are numbered below M1-3's V130, so a database that already ran V130 needs out-of-order migration to get them. Only the dev profile turns that on (application-dev.yml): start the app once with the dev profile after pulling.
- UI style follows our Figma: blue #2459A5, light-blue banner #EDF1FA, page background #F6F5F1, white rounded cards.
- Session login with CSRF (XSRF-TOKEN cookie → X-XSRF-TOKEN header).
- Frontend conventions:
  - Call the API only through `apiFetch` in web/src/lib/api.ts (session cookie, CSRF header, Accept-Language, `ApiError` from ProblemDetail).
  - Pages reach the server only through TanStack Query hooks in `features/<feature>/api.ts` (web/src/architecture.test.ts checks this).
  - Reuse web/src/components/ui.tsx (Button, ButtonLink, TextLink, Card, Container, PageBanner, Badge, Alert, ErrorAlert, TextField, SelectField, TextAreaField, PasswordField, Spinner).
  - Also reuse `FileUpload`, `MapPicker`, `VerifiedBadge` and `VerificationStatusBadge` (web/src/components/), `checkFile` (lib/files.ts), `shrinkPhoto` (lib/images.ts), `formatDate`, `formatDay` (a calendar day such as "2028-11-30") and `localDigits` (lib/format.ts). `apiFetch` sends a `FormData` body as a file upload.
  - A job seeker's "Verified Skill/Licence" badges: `VerifiedSkillBadges` (features/documents/), with `useCodeLabel()` (codes.ts) for the words on a badge.
  - Pages for signed-in users go under `<RequireRole roles={[...]} />` in web/src/routes.tsx; load seeker, employer and admin pages lazily.
  - Header links: pages for one role go in `useRoleLinks()` in web/src/components/navLinks.ts (they also show in the account menu, which is the only menu on phones); other links go in `useNavLinks()` in web/src/components/AppLayout.tsx.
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
- M1-3 Employer profile and verification (Member-3's feature, layout from his web app, Kaaj's design); PR #2, merged 2026-11-29:
  - Flyway V130 (table `employer`, with CHECKs for the verification rules); module `employer` (public: `EmployerDirectory`,
    `EmployerSummary`, `EmployerKind`, `VerificationStatus`, events `EmployerVerified`/`EmployerRejected`, which nothing
    listens to yet). `EmployerSummary.verified()` = the "Verified" badge for job posts.
  - Profile: one per employer account. Required: name, business type (HOUSEHOLD, SME, COMPANY, AGENCY, NGO), address,
    contact person and a Bangladeshi mobile number (01… or +880…, saved without spaces or dashes). Email and map pin are
    optional. Verification also needs a document (TRADE_LICENCE or NATIONAL_ID).
  - Status flow: UNVERIFIED → PENDING (document uploaded) → VERIFIED or REJECTED (an admin decides; a rejection needs a reason).
    - VERIFIED → PENDING (badge gone) when the business name or the document changes. Other edits keep it verified.
    - REJECTED → PENDING when the employer saves the details, uploads a new document, or presses "Send for review again".
    - `trust_score` is 0.5, or 0.8 while verified.
  - Privacy: `EmployerSummary` has no contact phone or email (so job posts can't show them). The employer never gets the
    uploaded file back (only its name and type); only admins can open it.
  - API: `GET/PUT /api/v1/employer/profile` · `POST /api/v1/employer/profile/document` (multipart: file, documentType)
    · `POST /api/v1/employer/profile/submit` · `GET /api/v1/admin/employers?status=PENDING|VERIFIED|REJECTED&cursor=&size=`
    · `GET /api/v1/admin/employers/counts` · `GET /api/v1/admin/employers/{id}` · `GET /api/v1/admin/employers/{id}/document`
    · `POST /api/v1/admin/employers/{id}/verification` (`{"decision":"APPROVE"|"REJECT","reason":"..."}`; REJECT needs a reason).
    - Admin queue: oldest submission first, cursor paging, 20 per page (max 100). A decision locks the row and writes
      `audit_log` (`EMPLOYER_VERIFIED` / `EMPLOYER_REJECTED`) in the same transaction.
  - Document uploads: PDF, JPG or PNG up to 3 MB (Spring's outer limit for any upload: 4 MB per file, 5 MB per request).
    A replaced document is deleted once the change is saved.
  - Shared: `FileStore`/`FileKind` (files on disk under `kaaj.files.dir`, type checked from the bytes), `Cursor`/`CursorPage`,
    `Json`, and `ApiException.notFound` / `conflict` (409) / `tooLarge` (413). `FileStore` re-encodes images, which drops
    hidden data such as GPS, and refuses unreadable images and ones over 40 million pixels.
  - identity: new public `AuditLog` (admin decisions go to `audit_log`) and `UserDirectory`. MeController now goes through
    AuthService (MVC). SecurityConfig now sends `X-Frame-Options: SAMEORIGIN` (before: Spring's default, DENY), so the admin
    page can show a PDF in a frame.
  - web/: `/employer/profile` (form, map pin, document upload, status panel with the badge preview) and `/admin/verification`
    (queue with tabs, document preview, approve/reject). Links in the header, the account menu and the signed-in home page.
    - Map: Leaflet with OpenStreetMap tiles (the attribution must stay visible), with "Use my location".
    - Documents: choose a file or take a photo; type and size are checked in the browser first.
    - Admin: counts on the tabs, "Show more" for the next page, and ready-made rejection reasons.
  - Config and dependencies: new `.env.example`; upload limits and `kaaj.files.dir` in application.yml; `leaflet` in web/;
    web MVC test, security test and Testcontainers libraries in pom.xml (test scope).
  - MVC is checked by tests: `MvcLayersTest` (controllers never touch repositories/SQL/files) and `web/src/architecture.test.ts`
    (pages never call the server; only `features/*/api.ts` hooks do). `ModularityTests` checks the module boundaries.
  - Tests: 28 new backend tests (`EmployerTest`, `DiskFileStoreTest`, `SharedHelpersTest`, `MvcLayersTest`, `ModularityTests`,
    and 6 in `EmployerVerificationFlowTests` (Docker)); web/ went from 41 to 69 Vitest tests.
- M1-2 Job seeker profile (Member-2, Shafin; layout from the Figma "My profile" / "Edit profile" screens, Kaaj's colours);
  PR #3, merged 2026-11-30:
  - Flyway V120 (`seeker_profile`, `seeker_experience`, with CHECKs); module `seeker` (public: `SeekerDirectory` (look up
    by user id, one or many), `SeekerSummary`, enums `Language`, `EducationLevel`, `WagePeriod`, `JobType`, `WorkShift`).
    `SeekerSummary` has no phone number, work history or institution; for the photo it only has `hasPhoto`.
  - Profile: one per seeker account. Required: name, Bangladeshi mobile number (saved as 01XXXXXXXXX), home area and main
    occupation.
    - Optional: home map pin, languages, up to 4 other occupations, up to 15 skills, years of experience (the server
      accepts 0–60; the web list stops at 40), up to 10 past or current jobs, education level and institution, preferred
      area, expected wage (DAILY or MONTHLY; monthly if not said), job type (FULL_TIME, PART_TIME, TEMPORARY) and shifts
      (DAY, NIGHT, FLEXIBLE). "Open to work" is on by default.
    - Occupations are saved as `Taxonomy` codes (an unknown code gives 400 `seeker.occupation.unknown`). Skills are free
      text: a tapped suggestion is saved as the Bangla or English name on screen, so a skill can be stored in either.
    - Work history is by month. A job can't start or end in the future (Bangladesh time) or end before it starts; no end
      month means it is a current job.
  - Privacy: the web app tells seekers that only employers they apply to will see their phone number. No endpoint shows it
    to employers yet, so M2-2 has to enforce this.
  - API (SEEKER only, set in SecurityConfig): `GET/PUT /api/v1/seeker/profile` (PUT sends the whole form; empty fields are
    cleared) · `POST/DELETE/GET /api/v1/seeker/profile/photo`.
    - The profile has `completeness` (0–100) and `missing` (`[{field, points}]`, biggest gain first).
    - GET gives 404 `seeker.profile.missing` until the first save; a photo can only be added after that save.
  - Photo: JPEG or PNG up to 3 MB, re-encoded; only the owner can open it, and other modules can't read it yet. The web app
    first shrinks it to a JPEG of at most 1024 px (if the browser can read it and the result is smaller).
  - Completeness weights (Completeness.java, 100 in all; calculated, not stored): main occupation 14, photo 10, skills 10,
    education 10, expected wage 10, name 8, phone 8, experience 8 (the years, not the work history), shifts 8, home area 6,
    preferred area 6, job type 2.
  - Shared: `Taxonomy` at public `GET /api/v1/taxonomy/occupations?q=` and `/skills?occupation=&q=` (cached for an hour):
    37 occupations, searchable in Bangla, Banglish and English, and 50 skills, searchable by Bangla or English name.
    A starting list in code (`StaticTaxonomy`) until Member-3's taxonomy arrives; a code never changes once used, so keep
    the codes when merging.
    - New `FileKind.PHOTO`, with its own messages (`file.wrong-type.photo`, `file.unreadable-image.photo`).
      `DiskFileStore` now builds its key pattern from `FileKind`.
  - web/: `/seeker/profile` (profile, strength ring, and what is missing, linked to the edit page) and
    `/seeker/profile/edit` (form, photo, skills with suggestions, work history, map pin, suggested areas). Links in the
    header, the account menu and the signed-in home page.
  - Tests: 20 new backend tests (`SeekerProfileTest`, `StaticTaxonomyTest`, 5 in `SeekerProfileFlowTests` (Docker) and one
    more in `DiskFileStoreTest`) and 14 new web tests in `features/seeker-profile/`. `MvcLayersTest` also checks the seeker
    controller. No new libraries.
- M1-1 Skill certification and document verification (Member-1, Imran); built 2026-11-30, not committed yet:
  - Flyway V110 (`seeker_document`, with CHECKs for the status rules); module `credential` (public: `CredentialBadges`
    (one or many people's badges), `CredentialBadge`, `DocumentType`, events `CredentialVerified`, `CredentialExpiring`,
    `CredentialExpired`, `CredentialRemoved`, which nothing listens to yet). Shared `DocumentCode`: `DRIVING_PRO_LIGHT`,
    `DRIVING_MOTORCYCLE`, `CERT:welder`, ... with `satisfies()` for job requirements and matching.
  - Documents: driving licence, vocational certificate, training certificate. No national ID: the spec (§7, §19) gives
    NIDs to employer verification and says Kaaj never collects job seekers' NID numbers. Photo or PDF up to 3 MB.
  - Flow: upload → PENDING → checked in the background after the commit (`@ApplicationModuleListener`; no database
    transaction while the AI reads) → Gemini reads a `CredentialReading` → Java rules (`CredentialVerifier`) decide:
    - VERIFIED: the badge; the photo is deleted, the fields read from it stay.
    - NEEDS_REVIEW: anything unsure, with reason codes the web app explains. The photo stays; the person can retake it,
      or an admin verifies (with the licence classes or the trade, and the last valid day) or rejects (a note is required).
      Admin decisions go to `audit_log` (`CREDENTIAL_VERIFIED` / `CREDENTIAL_REJECTED`). Kaaj never rejects on its own.
    - EXPIRED: a confidently read expiry date in the past; refused, photo deleted.
    - Daily job (02:00 Dhaka, also at startup): `CredentialExpiring` once, 30 days or less before the last valid day;
      EXPIRED (badge gone) the day after it. Badges never show an expired document, even before the job runs.
    - Events are kept in memory only (no event publication table), so a sweep every 5 minutes picks up uploads whose
      check never ran or died.
  - Rules: the name matches the profile's `fullName` (prefixes such as Md., Mst., মোঃ removed; Bangla transliterated;
    spelling variants made equal; Jaro-Winkler at least 0.9); not expired; the number's format; the licence classes and
    professional or not, or the certificate's trade matched to a taxonomy occupation; every field used read with a
    confidence of at least 0.8; the same number not verified on another account.
    - Assumed, to confirm: the licence number format `[A-Z]{2}\d{7}[A-Z]\d{5}` (from sample BRTA smart cards; another
      format only goes to an admin), and "heavy covers medium and light, medium covers light; professional covers
      non-professional" in `DocumentCode.satisfies`.
  - Gemini: gemini-2.5-flash, temperature 0.1, JSON output, no thinking; `StructuredOutputValidationAdvisor` (2 repeats);
    prompts in `src/main/resources/prompts/credential-read*.st`; 45 s timeout; Spring AI retries cut to 2. Shared
    `GeminiClientConfig` lets the app start without a key; the unused Google GenAI embedding and image
    auto-configurations are excluded in application.yml.
  - API: SEEKER `GET/POST /api/v1/seeker/documents` (multipart: type, file; 202) · `GET .../badges` · `POST .../{id}/retake`
    · `GET .../{id}/file` · `DELETE .../{id}`; ADMIN `GET /api/v1/admin/documents?status=NEEDS_REVIEW&cursor=&size=`
    · `.../counts` · `.../{id}` · `.../{id}/file` · `POST .../{id}/decision`
    (`{"decision":"VERIFIED"|"REJECTED","note":"...","codes":["DRIVING_PRO_LIGHT"],"expiresOn":"2028-11-30"}`).
    - Paths follow this repo's /seeker and /admin prefixes (the spec has /me/documents). Someone else's document is 404.
    - 10 uploads and retakes per person in 24 hours (in memory, `kaaj.credentials.uploads-per-day`), then 429.
  - App-wide: `@EnableAsync` and `@EnableScheduling` on KaajApplication.
  - web/: `/seeker/documents` (add: type, camera or file, photo tips, a note that Gemini reads the photo; each document's
    status, reason, next step, retake and remove; polls every 2 s while checking) and `/admin/documents` (tabs with
    counts, the photo, what the AI read with its confidence, the reasons and name match, verify or reject).
    `VerifiedSkillBadges` on the profile page, under the name and in its own card (a small change to M1-2's page). Links in
    the header, the account menu and the signed-in home page.
    - Fixed 2026-11-30: the admin's home page only had a button for the employer queue ("Verify employers and documents"),
      so uploads seemed to be missing. It now has one button per queue (employers; job seekers' documents).
    - The admin queue asks again on each visit and every 15 s while open (`QUEUE_REFRESH_MS`), so new uploads show up
      without a reload. A retake reopens the review panel with the new photo.
  - Tests: 52 new backend tests (rules, Bangla and Latin names, the status flow, the checker with a mocked Gemini, the
    upload limit, `DocumentCode`, and 7 in `CredentialFlowTests` (Docker)); 18 new web tests.
- M2-3 Post and manage jobs (Member-3, Ahsan; layout from his web app's job form and "My jobs", Kaaj's design); built
  2026-12-05, not committed yet:
  - Flyway V230 (table `job`, with CHECKs so no post goes live without a wage, description, category, hours and place)
    and V231 (`job.deadline`, the closing date);
    module `job` (public: `JobDirectory`, `JobSummary` with `openForApplications(now)`, `JobStatus`, events
    `JobSubmitted` / `JobPublished`). Job type, shift and wage period reuse the seeker enums (`app.kaaj.seeker`); the
    category is a Taxonomy occupation code; required licences and certificates are `DocumentCode`s ('DRIVING_PRO_LIGHT',
    'CERT:welder'), the same codes M1-1's badges prove. `wage_monthly_max` = the highest wage per month (a day's wage × 26),
    for M2-1's wage filter.
  - Rules (`JobRules`, same in the web form): a draft needs only a title (Bangla or English; one is copied to the other
    until M3-5 writes both). Publishing also needs a description, a category, the wage range (min ≤ max) and per day or
    month, the working hours ("08:00-18:00"; a night shift may end the next morning) and, unless remote, the area and a
    map pin. Openings 1–1000, experience 0–50 years, up to 10 skills and 5 documents. A closing date (optional) is today
    or later, and at most 90 days after the post first went live (`kaaj.jobs.max-open-days`).
  - Status flow: DRAFT → IN_REVIEW → PUBLISHED ⇄ PAUSED → CLOSED → repost (a new DRAFT copy, `reposted_from`).
    - Until scam screening (M3-6) exists, a submitted post goes from IN_REVIEW to PUBLISHED at once
      (`kaaj.jobs.auto-publish: true`); `JobSubmitted` is there for M3-6 to listen to. BLOCKED is for M3-6 too.
    - An employer who isn't verified can still publish: the post waits as a draft ("waiting for verification") and is
      published by itself when an admin approves the business (a listener on `EmployerVerified`).
    - Closing: the employer may choose the last day to apply (`deadline`, a day in Bangladesh time) when posting, and set,
      change or remove it later while the post is a draft, live or paused (in the form, or `PUT .../deadline` from the
      post's page). The post closes at the end of that day (23:59:59, Asia/Dhaka). Without a date it closes 30 days
      after its first publication (`kaaj.jobs.expiry-days`). Pausing doesn't extend the time. A repost drops the old
      date and starts again. Removing the date from a post that went live more than 30 days ago is refused
      (`job.deadline.needed`), since it would close at once. A waiting draft whose date passed before the business was
      verified stays an ordinary draft. An hourly job (`kaaj.jobs.expiry-cron`) closes posts whose time is over (reason
      EXPIRED), and the public page and `JobSummary` (which has the `deadline` too) treat them as closed right away.
    - Only drafts can be deleted; anything that was ever submitted is closed instead. Every change locks the row.
  - API: `GET /api/v1/employer/jobs?status=&q=&cursor=&size=` (newest first, title search in both languages)
    · `GET /api/v1/employer/jobs/counts` · `GET /api/v1/employer/jobs/{id}`
    · `POST /api/v1/employer/jobs?submit=true|false` (`Idempotency-Key` header: a retry never makes a second post)
    · `PUT /api/v1/employer/jobs/{id}?submit=` · `PATCH /api/v1/employer/jobs/{id}` (`{"action":"SUBMIT"|"PAUSE"|"RESUME"|"CLOSE"|"REPOST"}`)
    · `PUT /api/v1/employer/jobs/{id}/deadline` (`{"deadline":"2026-12-31"}`, or `null` to remove it)
    · `DELETE /api/v1/employer/jobs/{id}` (drafts) · public `GET /api/v1/jobs/{id}` (live posts only; no contact details).
    Each employer only sees their own posts (another employer's post answers 404). Views list `allowedActions`.
  - web/: `/employer/jobs` (tabs with counts, title search, "Show more", the buttons for each status; close and delete
    ask first), `/employer/jobs/new` and `/employer/jobs/:id/edit` (four steps: the job, wage and hours, workplace,
    requirements; "Last day to apply" is on the first step; preview card; a new post starts with the business's address
    and pin), `/employer/jobs/:id` (status, days left, actions, and a "Closing date" card to set, change or remove the
    date) and `/jobs/:id` (the public page, "Open until" the last day, for M2-1's search to link to). "My jobs" in the header and the
    account menu; the employer's home page step links to it.
    - For M2-1 / M2-2: `JobCard`, `JobFacts`, `JobRequirements` (features/employer-jobs/parts.tsx) and `useJobText()`
      (jobText.ts) show a post the same way everywhere; the public page has a place for the "Apply" button.
    - `apiFetch` takes optional `headers` (used for the `Idempotency-Key`).
  - Tests: 39 new backend tests (`JobTest`, `JobRulesTest`, and 10 in `JobFlowTests` (Docker), which runs the expiry job
    every second); `MvcLayersTest` also checks the job controllers. web/ went from 101 to 126 Vitest tests.
  - Checked 2026-12-05 (with the closing date): all 140 backend tests pass (Docker running) except
    `KaajApplicationTests`, which needs the dev database on 5433. In web/: lint, type check and build pass; all 126
    tests pass, except that
    `EditSeekerProfilePage` "creates a profile" sometimes hits Vitest's 5 s limit when every file runs at once (it
    passes on its own).
- Checked 2026-11-30 with M1-1, M1-2 and M1-3 together (Docker running): all 100 backend tests pass, including the 18 Docker
  tests, except `KaajApplicationTests` (it uses the real dev database, so it wasn't run). In web/: all 101 tests, lint,
  type check and build pass. Gemini itself wasn't called (no key; sample documents only).

## Open points
- M2-3 follow-ups:
  - Scam screening (M3-6): listen to `JobSubmitted`, then publish or block, and set `kaaj.jobs.auto-publish: false`.
  - The job-post assistant (M3-5) can fill `title_en` / `description_en`; today one language is copied to the other.
  - Distance search (M2-1) can add a PostGIS point from `job.latitude` / `longitude` in its own migration.
- Google sign-in credentials and redirect URI (see "My setup").
- Build web/ into the Spring Boot jar (frontend-maven-plugin) and serve index.html for client routes; needed for deployment and for Google redirects on the deployed app.
- Agree with Member-3 (Ahsan) on the translation files: this repo uses bn.ts/en.ts, his web app uses bn.json/en.json.
- Playwright end-to-end tests for sign-up and sign-in.
- M1-1 follow-ups:
  - Try Gemini with a key and made-up sample documents; the spec's evaluation set (30 sample documents, an `ai-eval` test)
    isn't built yet.
  - Confirm the BRTA licence number format and the class rule above (with Member-3, whose job posts will ask for codes).
  - `seeker_profile.documents` and Member-2's listener (in the spec) don't exist; matching (M3-1) can read
    `CredentialBadges` directly instead (see the cycle note under "Rules").
  - Store events in the database (`spring-modulith-starter-jpa` and an `event_publication` table): shared setup work.
  - Uploads take no `Idempotency-Key` yet (creating a job post does, M2-3); a reminder from `CredentialExpiring` comes with M3-4.

## Requirements
Full spec: docs/Kaaj_The_Job_Project_Context_1.md and docs/Kaaj_Module_1_Build_Prompts.md
(not in the repo yet: copies are in D:\Courses\CSE471\Kaaj_The_Job\Kaaj_The_Job\, with the Module 2 and 3 build prompts and
Member-3's status in Kaaj_Web_App_Member3_Update.md)
