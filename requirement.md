# Kaaj – The Job (CSE471, Group 08)

AI-powered job search web app for blue-collar workers in Bangladesh. Bangla is the default language, English second.

## Implementation status

The **19 December 2026** submission check used `conjob-intvoice` at `b1fb21e`. It includes all 12
course features, the [December additions](#december-feature-log) through `7f9bc36`, conversational
search and guided profile questions. The original features landed by PR #12.
PR #13 added the bilingual job generator. [PR #14](https://github.com/Aliimran402/Kaaj/pull/14)
merged at `1579bf4` with the audit fixes, private certificate workflow, employer profile review and startup scripts.

Use the [submission test report](TEST_REPORT.md) for the measured results and their limits.
The [open points](#open-points) cover submission and optional follow-up.

## Stack
- Backend: Spring Boot 4.1.2, Java 25 (Temurin), Maven wrapper (.\mvnw.cmd), Spring Modulith; tests also use MockMvc and Testcontainers
  - M1-1 added Spring AI 2.0.3 with Gemini (`spring-ai-starter-model-google-genai`; 2.0.x is the line built on Boot 4.1,
    2.1.x needs Boot 4.2), `spring-modulith-events-api` (`@ApplicationModuleListener`) and Apache Commons Text 1.15
    (Jaro-Winkler for the name check).
  - M3-1's embeddings call Gemini through the Google GenAI Java SDK (`com.google.genai`), which the Spring AI starter
    already brings in: no new dependency.
- Database: PostgreSQL 18 + pgvector + PostGIS + pg_trgm in Docker (compose.yaml, docker/db/Dockerfile), Flyway migrations
  (V1 creates the three extensions; M2-1's search uses PostGIS and pg_trgm, M3-1's matching pgvector)
- Frontend: web/ — React 19.3 + TypeScript 7.0 (Vite 8.3), Tailwind CSS 4.3, React Router 8.5, TanStack Query 5.108, React Hook Form 7.92 + Zod 4.6, i18next 27 (bn/en), lucide-react 1.74, Leaflet 1.9 (OpenStreetMap tiles), Vitest 5.1, oxlint
  - `web/package.json` pins the versions. For manual development, run `npm ci` in `web/`.
    The Maven `-Pweb` build runs `npm install` and `npm run build` automatically.
  - Tesseract.js 7 reads screenshots in the browser with Bangla and English language data served by Kaaj.

## Local setup and tests

- Run `.\start.cmd` in Windows PowerShell or `sh start.sh` on macOS or Linux from the repository root.
  The launcher checks runtimes and dependencies, repairs broken installations, starts Docker and PostgreSQL,
  then starts Spring Boot and Vite. Use the printed frontend URL. See [setup and repair](README.md#start-kaaj-locally)
  and [manual startup](README.md#manual-startup).
- Backend tests run with `.\mvnw.cmd test`. Start Docker for full coverage. `KaajApplicationTests` imports
  `TestDatabase` and uses isolated PostgreSQL through Testcontainers. A populated development database is unnecessary.
- The standard test configuration clears the Gemini API key. Tests use stubs such as `StubCredentialReader`
  and `FakeEmbedder` or run the local rules. The seven live tests in six classes are opt-in.
- To run all six classes with fictional samples, set `GEMINI_API_KEY` in the environment or root `.env` and run
  `.\mvnw.cmd test "-Dtest=*EvalTests" "-Dai-eval=true"`. See [live results](PROJECT_CONTEXT.md#live-gemini-evaluations).
- Run the launcher and generator tests with `node --test scripts/jobs/generate.test.mjs scripts/jobs/startup.test.mjs`.
- Follow the [Playwright guide](web/e2e/README.md) for the packaged app and isolated browser database.
- Frontend checks (in web/): `npm test` (Vitest), `npm run lint` (oxlint), `npm run typecheck`, `npm run build`
  - On Windows, if Vitest reports “failed to find the runner”, open PowerShell in the repository using an uppercase drive letter.
- For optional [Google sign-in](README.md#sign-in-with-google), use `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`.
  Register the callback for the origin you open, such as `http://localhost:5173/login/oauth2/code/google`.
- The launcher preserves an existing root `.env` and generates missing database and code secrets for a fresh checkout.
  Keep `.env` private. See [local settings](README.md#local-settings) for first admin creation and port selection.
  - Optional `KAAJ_FILES_DIR`: where uploads (documents, photos) are kept (default data/uploads, git-ignored).
  - `GEMINI_API_KEY` enables private certificate extraction, voice profile assistance, job drafting, scam review
    and matching embeddings. Use fictional data for tests and demos. Without the key, private certificates wait for
    review, and the other features use rules, templates and profile facts.
  - Optional `GEMINI_MODEL`: another Gemini model (default gemini-3.5-flash-lite).
  - The [outside offer checker](#private-job-offer-checks) also requires `KAAJ_OFFER_AI_ENABLED=true`
    and a worker's opt-in before using Gemini.

## Rules
- Modules are packages under app.kaaj (identity, shared, seeker, employer, credential, job, ...). Other modules use only a module's top-level package, never its internal/ package (`ModularityTests` checks this).
  - `credential` reads profile names through `SeekerDirectory`, so `seeker` must not use `credential` (Spring Modulith refuses the cycle). Read badges through `CredentialBadges` instead.
- API under /api/v1; errors are ProblemDetail with a "code"; messages in both messages.properties and messages_bn.properties.
- Every UI text goes in both src/i18n/bn.ts and src/i18n/en.ts. bn.ts defines the keys; en.ts is typed against it, so a missing key fails the type check.
- Flyway: never edit a merged migration. Shared setup uses V1–V9; feature MX-Y uses VXY0–VXY9.
  - A migration that changes another feature's table needs a version above that table's, because a new database runs the versions in order: M2-1's search migration is V240, since it alters M2-3's `job` (V230). The same goes for M2-2 (V22x would run before `job` exists).
  - When upgrading an existing database, enable out-of-order migration if a lower version is missing.
    Examples include V110 and V120 after V130, V310 and V320 after V360, and PR #14's V111 and V131
    after later migrations. The `dev` profile enables this in `application-dev.yml`. Fresh databases run in order.
- UI style follows our Figma: blue #2459A5, light-blue banner #EDF1FA, page background #F6F5F1, white rounded cards.
- Session login with CSRF (XSRF-TOKEN cookie → X-XSRF-TOKEN header).
- Frontend conventions:
  - Call the API only through `apiFetch` in web/src/lib/api.ts (session cookie, CSRF header, Accept-Language, `ApiError` from ProblemDetail).
  - Pages reach the server only through TanStack Query hooks in `features/<feature>/api.ts` (web/src/architecture.test.ts checks this).
  - Reuse web/src/components/ui.tsx (Button, ButtonLink, TextLink, Card, Container, PageBanner, Badge, Alert, ErrorAlert, TextField, SelectField, TextAreaField, PasswordField, Spinner).
  - Job cards: `JobResultCard` and `SaveJobButton` (features/jobs/) for search results, saved jobs and the feed (M3-1); distances in the browser with `distanceKm` (lib/geo.ts).
  - A match's score, reasons and gaps (M3-1, M3-2): `ScoreBar`, `ReasonList` and `GapChips` (features/matching/parts.tsx),
    with the words from i18n templates through `useMatchText()` (matchText.ts), never from the AI.
  - Also reuse `FileUpload`, `MapPicker`, `VerifiedBadge` and `VerificationStatusBadge` (web/src/components/), `checkFile` (lib/files.ts), `shrinkPhoto` (lib/images.ts), `formatDate`, `formatDay` (a calendar day such as "2028-11-30") and `localDigits` (lib/format.ts). `apiFetch` sends a `FormData` body as a file upload.
  - Use `VerifiedSkillBadges` in `features/documents/` and `useCodeLabel()` in `codes.ts` for private trade certificate badges.
  - Pages for signed-in users go under `<RequireRole roles={[...]} />` in web/src/routes.tsx; load seeker, employer and admin pages lazily.
  - Define role links in `useRoleLinks()` and homepage sections in `useHomeLinks()`, both in
    `web/src/components/navLinks.ts`. `AppLayout` selects the primary links. The account menu lists all role links.
  - Numbers on screen: `formatNumber` in web/src/lib/format.ts (Bangla digits and lakh grouping); `toAsciiDigits` before sending typed numbers to the API.
  - Zod messages are i18n keys (validation.*), so form errors follow the language switch.
  - Mobile-first: every page must work at 360 px wide, with touch targets of at least 44 px.
  - Findings of the rule checks (scam screening, the job-post assistant): `FindingList` (web/src/components/) and
    `sortFindings`, `highlightParts` (lib/trust.ts).
- lucide-react 1.x renamed some icons: CircleExclamationPoint (not CircleAlert), TriangleExclamationPoint, CircleQuestionMark, Building (not Building2), ShieldExclamationPoint (not ShieldAlert), WandSparkles (not Wand2).

## Credential and employer approval scope

Kaaj accepts private vocational and training certificates. Employers submit their saved business profile and contact details
for admin approval. Government document retrieval and verification, including BRTA driving licences, trade licences
and national IDs, are outside the project scope.

- `V131` supports direct profile submission. The employer attachment and admin attachment endpoints were removed.
- `V370` excludes legacy uploads with unknown issuers from review, badges and matching, removes old driving licence
  requirements from jobs and clears obsolete reminders and embeddings. Legacy attachments remain available for account cleanup.
- The seeker API accepts `PRIVATE_TRAINING_CERT` and `PRIVATE_VOCATIONAL_CERT`. Matching uses exact trade badges
  such as `CERT:welder`.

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
    `EmployerSummary`, `EmployerKind`, `VerificationStatus`). M3-4 listens to `EmployerVerified` and `EmployerRejected`.
    M2-3 uses approval to release waiting posts for screening. `EmployerSummary.verified()` controls the badge on job posts.
  - Profile: one per employer account. Required: name, business type (HOUSEHOLD, SME, COMPANY, AGENCY, NGO), address,
    contact person and a Bangladeshi mobile number (01… or +880…, saved without spaces or dashes). Email and map pin are
    optional. The employer submits the saved profile for approval.
  - Status flow: UNVERIFIED → PENDING (profile submitted) → VERIFIED or REJECTED (an admin decides; a rejection needs a reason).
    - VERIFIED → PENDING (badge gone) when the business name changes. Other edits keep it verified.
    - REJECTED → PENDING when the employer saves the details or submits the profile again.
    - `trust_score` is 0.5, or 0.8 while verified.
  - Privacy: `EmployerSummary` has no contact phone or email (so job posts can't show them). Admins review the submitted profile details.
  - API: `GET/PUT /api/v1/employer/profile`
    · `POST /api/v1/employer/profile/submit` · `GET /api/v1/admin/employers?status=PENDING|VERIFIED|REJECTED&cursor=&size=`
    · `GET /api/v1/admin/employers/counts` · `GET /api/v1/admin/employers/{id}`
    · `POST /api/v1/admin/employers/{id}/verification` (`{"decision":"APPROVE"|"REJECT","reason":"..."}`; REJECT needs a reason).
    - Admin queue: oldest submission first, cursor paging, 20 per page (max 100). A decision locks the row and writes
      `audit_log` (`EMPLOYER_VERIFIED` / `EMPLOYER_REJECTED`) in the same transaction.
  - Shared: `FileStore`/`FileKind` (files on disk under `kaaj.files.dir`, type checked from the bytes), `Cursor`/`CursorPage`,
    `Json`, and `ApiException.notFound` / `conflict` (409) / `tooLarge` (413). `FileStore` re-encodes images, which drops
    hidden data such as GPS, and refuses unreadable images and ones over 40 million pixels.
  - identity: new public `AuditLog` (admin decisions go to `audit_log`) and `UserDirectory`. MeController now goes through
    AuthService (MVC). `X-Frame-Options: SAMEORIGIN` allows the private certificate review page to display a PDF.
  - web/: `/employer/profile` (form, map pin, profile submission, status panel with the badge preview) and `/admin/verification`
    (queue with tabs, profile details, approve/reject). Links in the header, the account menu and the signed-in home page.
    - Map: Leaflet with OpenStreetMap tiles (the attribution must stay visible), with "Use my location".
    - Employers submit the saved business profile directly. This flow has no file upload.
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
  - Privacy is enforced by M2-2. An employer sees a phone number only for an application to their own post.
    Withdrawing the application hides the number again.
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
- M1-1 Private certificate review (Member-1, Imran). PR #4 merged on 2026-11-30. PR #14 limited review to private certificates.
  - Flyway V110 (`seeker_document`, with CHECKs for the status rules); module `credential` (public: `CredentialBadges`
    (one or many people's badges), `CredentialBadge`, `DocumentType`, events `CredentialVerified`, `CredentialExpiring`,
    `CredentialExpired`, `CredentialRemoved`). Matching refreshes after verification, expiry or removal.
    Messaging sends expiry reminders. Shared `DocumentCode` values use the trade code, for example `CERT:welder`.
  - Private certificates may be uploaded as a photo or PDF up to 3 MB.
  - Flow: upload → PENDING → checked in the background after the commit (`@ApplicationModuleListener`; no database
    transaction while the AI reads) → Gemini reads a `CredentialReading` → Java rules (`CredentialVerifier`) decide:
    - VERIFIED: the badge; the photo is deleted, the fields read from it stay.
    - NEEDS_REVIEW: anything unsure, with reason codes the web app explains. The photo stays; the person can retake it,
      or an admin verifies (with the trade and optional expiry date) or rejects (a note is required).
      Admin decisions go to `audit_log` (`CREDENTIAL_VERIFIED` / `CREDENTIAL_REJECTED`).
    - REJECTED applies to a confirmed out-of-scope upload (`WRONG_TYPE`) or an admin rejection.
      Kaaj releases the file for a recognized out-of-scope upload.
    - EXPIRED: a confidently read expiry date in the past; refused, photo deleted.
    - Daily job (02:00 Dhaka, also at startup): `CredentialExpiring` once, 30 days or less before the last valid day;
      EXPIRED (badge gone) the day after it. Badges never show an expired document, even before the job runs.
    - Spring Modulith persists pending listener deliveries in `event_publication`. A sweep every five minutes
      picks up uploads whose checks did not finish.
  - Rules: the name matches the profile's `fullName` (prefixes such as Md., Mst., মোঃ removed; Bangla transliterated;
    spelling variants made equal; Jaro-Winkler at least 0.9); not expired; the number's format; the certificate's trade matched to a taxonomy occupation; every field used read with a
    confidence of at least 0.8; the same number not verified on another account.
  - Gemini: gemini-3.5-flash-lite (`GEMINI_MODEL`), temperature 0.1, JSON output, `thinking-level: minimal`;
    `StructuredOutputValidationAdvisor` (2 repeats); prompts in `src/main/resources/prompts/credential-read*.st`; 45 s
    timeout; Spring AI retries cut to 2. Shared `GeminiClientConfig` lets the app start without a key; the unused Google
    GenAI embedding and image auto-configurations are excluded in application.yml.
    - Changed 2026-12-12 (Member-3, first run with a real key; until then no Gemini call had ever worked):
      `GeminiClientConfig` reads the key from the `Environment`, because its `@Value` parameter got the placeholder
      text "${spring.ai.google.genai.api-key:}" instead of the key (the bean is made before placeholders are filled in)
      and Google refused every call as "API key not valid". gemini-2.5-flash is closed to new keys (404 "no longer
      available to new users"), and Gemini 3 models refuse `thinking-budget: 0` (400), so the model and
      `thinking-level` changed.
  - API: SEEKER `GET/POST /api/v1/seeker/documents` (multipart: type, file; 202) · `GET .../badges` · `POST .../{id}/retake`
    · `GET .../{id}/file` · `DELETE .../{id}`; ADMIN `GET /api/v1/admin/documents?status=NEEDS_REVIEW&cursor=&size=`
    · `.../counts` · `.../{id}` · `.../{id}/file` · `POST .../{id}/decision`
    (`{"decision":"VERIFIED"|"REJECTED","note":"...","codes":["CERT:welder"],"expiresOn":"2028-11-30"}`).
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
- M2-3 Post and manage jobs (Member-3, Ahsan; layout from his web app's job form and "My jobs", Kaaj's design); PR #5,
  merged 2026-12-06:
  - Flyway V230 (table `job`, with CHECKs so no post goes live without a wage, description, category, hours and place)
    and V231 (`job.deadline`, the closing date);
    module `job` (public: `JobDirectory`, `JobSummary` with `openForApplications(now)`, `JobStatus`, events
    `JobSubmitted` / `JobPublished`). Job type, shift and wage period reuse the seeker enums (`app.kaaj.seeker`); the
    category is a Taxonomy occupation code; required private certificates use trade codes ('CERT:welder'), the same codes M1-1's badges prove. `wage_monthly_max` = the highest wage per month (a day's wage × 26),
    for M2-1's wage filter.
  - `JobRules` and the web form allow a draft with just a title in either language. The M3-5 assistant can
    write both titles. Publishing requires a description, category, daily or monthly wage range (min ≤ max),
    working hours and, for on-site jobs, an area and map pin. Night shifts can end the next morning.
    A post allows 1–1,000 openings, 0–50 years of experience, up to 10 skills and up to 5 private certificate requirements.
    An optional closing date must be today or later and within 90 days of first publication (`kaaj.jobs.max-open-days`).
  - Status flow: DRAFT → IN_REVIEW → PUBLISHED ⇄ PAUSED → CLOSED → repost (a new DRAFT copy, `reposted_from`).
    - `kaaj.jobs.auto-publish` is false. M3-6 handles `JobSubmitted` and publishes, holds or blocks the post after screening.
    - A post awaiting employer approval stays in draft. `EmployerVerified` releases it for screening.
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
    · `DELETE /api/v1/employer/jobs/{id}` (drafts) · public `GET /api/v1/jobs/{id}`.
    The public view includes previously published closed or paused posts and omits employer contact details.
    Never-published, held and blocked posts return 404.
    Each employer only sees their own posts (another employer's post answers 404). Views list `allowedActions`.
  - web/: `/employer/jobs` (tabs with counts, title search, "Show more", the buttons for each status; close and delete
    ask first), `/employer/jobs/new` and `/employer/jobs/:id/edit` (four steps: the job, wage and hours, workplace,
    requirements; "Last day to apply" is on the first step; preview card; a new post starts with the business's address
    and pin), `/employer/jobs/:id` (status, days left, actions, and a "Closing date" card to set, change or remove the
    date) and `/jobs/:id` (the public page, "Open until" the last day, for M2-1's search to link to). "My jobs" in the header and the
    account menu; the employer's home page step links to it.
    - `JobCard`, `JobFacts`, `JobRequirements` and `useJobText()` share the post display across pages.
      The public job page includes the M2-2 application action and M3-6 reporting action.
    - `apiFetch` takes optional `headers` (used for the `Idempotency-Key`).
  - Tests: 39 new backend tests (`JobTest`, `JobRulesTest`, and 10 in `JobFlowTests` (Docker), which runs the expiry job
    every second); `MvcLayersTest` also checks the job controllers. web/ went from 101 to 126 Vitest tests.
  - The 2026-12-05 check recorded 140 backend tests. The old `KaajApplicationTests` setup depended on a local database.
    In `web/` lint, type check and build passed. The 126-test suite had one timing issue at the time.
    `EditSeekerProfilePage` occasionally exceeded the former five-second limit in a full run.
- M2-1 Job search and filters (Member-1, Imran). Built on `feat/m2-1-job-search` and merged in PR #6.
  - The `matching` module covers search, the job feed and ranked applicants. Search reads
    posts through its own SQL on `job` and `employer` (read only), and uses `JobDirectory`, `SeekerDirectory` and
    `Taxonomy`.
  - Flyway V240: `job.location`, a PostGIS geography point generated from `latitude`/`longitude` (stored, so it always
    follows them), with a GiST index on published posts; table `saved_job` (user, job, saved_at; both deleted with the
    account or the post). V240, not V21x: see "Rules".
  - Search, `GET /api/v1/jobs?q=&occupation=&area=&lat=&lng=&radiusKm=&wageMin=&wagePeriod=&guaranteed=&type=&shift=&sort=&cursor=`, open
    to everyone (SecurityConfig already allowed `GET /api/v1/jobs/**`):
    - Only live posts: PUBLISHED and `expires_at` still ahead, even before the hourly job closes them.
    - Words (`q`): up to 5, each of 2 letters or more; fillers such as "job", "kaaj", "চাকরি", "lagbe" are dropped. Every
      word must match (AND) one of: the Bangla or English title or the area name (contains, any letter case); a title
      word spelled nearly the same (`pg_trgm` `word_similarity` ≥ 0.5, `kaaj.search.similarity`; only for words of 4
      letters or more, since trigrams of "car" find "Cashier"); or the post's occupation through the taxonomy. Titles,
      areas and words are compared in Unicode NFC, so য় typed as one character or as two matches.
    - `Taxonomy.matchOccupations(word)` makes the taxonomy part spelling-tolerant: "driver", "draiver", "DRIVERS",
      "ড্রাইভার" and "ড্রাইভারের" all reach the driver occupations; "plambar" and "প্লাম্বার" reach plumber. Bangla names are
      compared in Latin letters too (`shared/Transliteration`, moved out of M1-1's `NameMatcher`), with trigram similarity
      ≥ 0.45 on "spelling keys" (`shared/internal/Trigrams`).
    - Filters: category (a taxonomy code; unknown → 400 `search.occupation.unknown`); distance 1–100 km (`ST_DWithin` on
      geography; remote posts always pass); lowest pay in taka with its period, compared as a monthly amount
      (`WagePeriod.monthly` uses 26 working days, with the advertised minimum for `guaranteed=true` and maximum otherwise), job type, shift (DAY or NIGHT also include
      FLEXIBLE posts; FLEXIBLE means flexible posts only).
    - Distances are measured from `lat`/`lng` (a place on the map) or, for a signed-in job seeker who sends none, from
      their profile's home pin. With neither, a distance limit or nearest-first is refused (400
      `search.location.needed`); `lat` without `lng` is 400 `search.location.incomplete`.
    - Sort: NEWEST (default), NEAREST (remote posts last), WAGE (highest monthly wage first). Keyset paging for each sort
      (the cursor names its sort; another sort's cursor is 400 `error.bad-cursor`), 20 per page; `total` (all pages)
      only comes with the first page.
    - A card: titles, occupation, employer name and "Verified" flag, wage (min, max, period, monthly max), area, remote,
      `distanceKm` (to 100 m), job type, shift, hours, openings, `publishedAt`, `deadline`. Never contact details.
    - 60 searches a minute per account, or per network address for guests (`kaaj.search.per-minute`, in memory), then
      429 `search.too-many`. A parameter of the wrong type gets `typeMismatch` in `errors`.
  - Saved jobs (SEEKER only): `GET /api/v1/seeker/saved-jobs?cursor=` (most recently saved first, 20 a page, each with
    `state` OPEN, PAUSED (paused or in review) or CLOSED (closed, expired or blocked); closed posts stay in the list)
    · `GET .../ids` (for the bookmark on every card) · `PUT .../{jobId}` (live posts only, else 404 `job.not-found`; at
    most 200 per person, `kaaj.search.max-saved`, else 409 `search.saved.too-many`) · `DELETE .../{jobId}`. Saving twice
    or removing a job that isn't saved changes nothing. Paths use this repo's /seeker prefix (the spec has /me/saved-jobs).
  - Search introduced the following changes in shared code and teammates' modules.
    - Member-2 (Shafin), from M1-2:
      - `WagePeriod.monthly()`: a day's wage × 26, for the lowest-pay filter (new `WagePeriodTest`).
      - `Taxonomy.matchOccupations`: a default method (test taxonomies keep compiling), and its spelling-tolerant
        version in `StaticTaxonomy`, with 3 more tests in `StaticTaxonomyTest`.
      - `useSeekerProfile({ enabled })` in web/src/features/seeker-profile/api.ts, so pages open to everyone don't load
        a profile for guests and employers.
    - Member-3 (Ahsan), from M1-3 and M2-3:
      - `Job.monthly()` now calls `WagePeriod.monthly()` (same result).
      - The public job page (`PublicJobPage.tsx` and its test) and `features/jobs/api.ts`: see "web/" below.
      - The job seeker's links in `navLinks.ts`; `TestDatabase` is public; `MvcLayersTest` and `SharedHelpersTest`
        check the new code.
    - Member-1's own M1-1: `NameMatcher` now uses `shared/Transliteration`, which moved out of it.
    - Shafin's M2-2 `ApplyButton` handles one-click applications on the public job page.
  - Speed: `JobSearchTimingTests` (Docker) loads 1,000 live posts and times 5 kinds of search 20 times each: p95 12–13 ms
    and the slowest 15–16 ms in two runs (target: under 500 ms). It writes the query plan to `target/search-explain.txt`; with 1,000 posts
    PostgreSQL reads the whole table (about 3 ms), and the GiST index is there for when there are many more.
  - web/:
    - `/jobs` (everyone): a search box (Bangla, Banglish or English); a "Filters" sheet that slides up on phones and in
      from the side from 640 px (category; distance from the home pin or a place on the map, with a slider from 1 km to
      100 km and "any distance"; lowest pay per month or day, Bangla digits accepted; job type; shift); the filters in
      use as chips that remove one at a time; sort (nearest-first is offered only with a place to measure from); the
      number of results and where distances are measured from; skeleton cards while loading; 20 at a time, more as the
      list scrolls and with "Show more"; when nothing is found, one-tap suggestions (look farther, any pay, without a
      filter or the words, remove all filters).
    - The search is the URL (`/jobs?q=draiver&radiusKm=10&sort=NEAREST`, the API's own parameter names), so a search can
      be shared and the back button returns to the previous one. Values the server would refuse are dropped when read.
    - `JobResultCard`: the title in the current language, the employer and `VerifiedBadge`, the wage in taka (Bangla
      digits in Bangla), the area and distance, job type, shift and hours, and "Posted 3 days ago"; the whole card opens
      `/jobs/:id`. `SaveJobButton`: job seekers only; it changes at once and goes back, with the server's message, if
      saving is refused.
    - `/seeker/saved-jobs` marks paused and closed jobs. Entries with `viewable` link to the job page.
      The bookmark removes a saved job.
    - `/jobs/:id` shows the save button, distance from the seeker's home pin (`lib/geo.ts`), `ApplyButton`
      and `ReportButton` where available. Closed and paused posts show a notice and disable applications.
    - The header includes “Find jobs” for guests and job seekers and “Saved jobs” for job seekers.
      On narrower screens the account menu holds the links.
    - Test helpers: a `mockApi` key without a query string answers that path with any query (an exact key still wins),
      and a handler function gets the URL. Tests may take 15 s and `findBy…` waits 3 s: with every file running at once,
      the long profile form test used to pass Vitest's 5 s limit now and then.
  - Tests: backend `KeywordsTest`, `SearchCursorTest`, `SearchLimitTest`, `SearchQueryTest`, `WagePeriodTest`, more in
    `StaticTaxonomyTest` and `SharedHelpersTest`, 17 in `JobSearchFlowTests` and `JobSearchTimingTests` (Docker);
    `MvcLayersTest` also checks the search controllers. web/ went from 126 to 162 Vitest tests (filters, card, filter
    sheet, search page, saved jobs, job page, geo).
  - The 2026-12-06 search check recorded 184 backend tests. The application smoke test still depended on the
    dev database at the time. All 162 frontend tests passed twice along with lint, type checking and the build.
- M2-2 One-click apply and tracking (Member-2, Shafin). Built on `one-click-apply-M2-2` and merged in PR #7.
  - New module `application` (public: `ApplicationStatus` with the rules, events `ApplicationSubmitted` and
    `ApplicationStatusChanged` for notifications, M3-4). It reads posts through `JobDirectory`, profiles through
    `SeekerDirectory`, employers through `EmployerDirectory` and badges through `CredentialBadges`.
  - Flyway V250: `job_application` (one row per job seeker and post) and `job_application_step` (the timeline, with the
    employer's note). V250, not V22x: it references `job` (V230), and V240 is taken by M2-1 (see "Rules").
  - Statuses: APPLIED → VIEWED (set when the employer opens the application) → SHORTLISTED → INTERVIEWED → HIRED, or
    NOT_SELECTED; the employer only moves forward and may skip steps; HIRED and NOT_SELECTED are final. The job seeker can
    withdraw (WITHDRAWN) until a decision, and apply again while the post is open (the same row goes back to APPLIED).
  - Applying needs a saved profile (409 `application.profile.missing`) and a post that is open for applications
    (`JobSummary.openForApplications`; a post that never went live is 404 `job.not-found`, a closed, paused or expired
    one 409 `application.job.closed`). Applying twice returns the same application (200), so a double tap is safe.
    30 applications a day per job seeker (`kaaj.applications.per-day`, counted in the database), then 429.
  - Privacy (the M1-2 promise): the employer sees the phone number only by opening an application to their own post,
    and not after the job seeker withdrew. New `SeekerDirectory.phoneOf` (M1-2) is for this only; lists never have it.
  - API: SEEKER `GET /api/v1/seeker/applications?group=ALL|ACTIVE|HIRED|NOT_SELECTED|WITHDRAWN&cursor=` (newest first)
    · `GET .../counts` · `GET .../{id}` · `GET .../job/{jobId}` (404 when not applied) · `POST .../` (`{"jobId": ...}`;
    201 new, 200 existing) · `POST .../{id}/withdraw`; EMPLOYER `GET /api/v1/employer/jobs/{jobId}/applications?status=&cursor=`
    (repeatable `status`, earliest first) · `GET .../applications/counts` · `GET /api/v1/employer/applications/{id}`
    (marks it VIEWED; has the phone) · `POST /api/v1/employer/applications/{id}/status`
    (`{"status":"SHORTLISTED"|"INTERVIEWED"|"HIRED"|"NOT_SELECTED","note":"..."}`, note up to 300 characters).
    Someone else's application or post answers 404.
  - web/: `ApplyButton` on `/jobs/:id` (in M2-1's marked place): guests sign in; a job seeker without a profile is sent to
    create one; a thin profile (under 60%) gets a nudge; after applying, the status and a link to "My applications".
    `/seeker/applications` (tabs with counts, a tracker Applied → Viewed → Shortlisted → Interviewed → Hired, the
    employer's latest message, the full timeline, withdraw with a confirmation, apply again). Employers:
    `/employer/jobs/:id/applicants` (tabs, the list, the opened application with the phone number, badges, profile
    facts, the decisions with an optional note, the history) and an "Applicants" card on `/employer/jobs/:id`.
    "My applications" in the job seeker's header links.
  - Changes in teammates' code (small): `PublicJobPage.tsx` (the `ApplyButton` in its marked place), `JobDetailPage.tsx`
    (the applicants card), `navLinks.ts` and its test in `AppLayout.test.tsx`, `routes.tsx`. The header links now show
    from 1280 px (`AppLayout.tsx`; a job seeker has six, which wrapped at 1024 px), and header link texts and "Your
    account" (`UserMenu.tsx`) stay on one line.
  - Tests: backend `JobApplicationTest` and 6 in `ApplicationFlowTests` (Docker); web 15 in `features/applications/`.
  - Checked 2026-12-06 (Docker running, dev database on 5433 too): all 195 backend tests pass, `KaajApplicationTests`
    included; in web/ all 177 tests, lint, type check and build pass. Also clicked through in Chrome on the running app:
    apply, the employer opens (viewed, phone shown) and shortlists with a note, the job seeker follows it (English and
    Bangla, phone width), withdraws (the phone number is hidden again) and applies again.
- M3-5 AI job-post assistant and M3-6 scam screening and moderation (Member-3, Ahsan).
  The web implementation from `feat/m3-5-m3-6-assistant-and-screening` merged in PR #11.
  - Shared rules: `shared/ScamPatterns` (Bangla, Banglish and English patterns from Member-3's app: money requests, phone
    numbers, emails and WhatsApp/IMO IDs, unfair requirements, easy money, overseas jobs without a licence number; Bangla
    digits count too). `job.JobRuleChecks` turns them into `Finding`s (BLOCK, REVIEW, QUESTION, NUDGE, REMOVED, each with
    the words it is about); a working day over 8 hours and a missing wage are questions, never blocks.
  - M3-5 `POST /api/v1/employer/jobs/drafts` (`{"text": "..."}`, 3–500 characters) answers a draft in both languages:
    titles, descriptions, category (a Taxonomy code, spelling-tolerant through `matchOccupations`), openings, wage and
    period, hours, shift, job type, area, skills (Taxonomy names in both languages), questions and findings. Nothing is saved.
    - Gemini (`GeminiJobDrafter`, prompts in `resources/prompts/job-draft*.st`, through Spring AI) writes the text, but the
      employer's own numbers win: wage, hours, openings and place are read from the sentence first (`SentenceFacts`),
      and a wage per hour, week or piece is never turned into a day or month wage. Without a key, or after
      `kaaj.jobs.draft-timeout` (9 s), the draft comes from templates (`DraftTemplate`, source "TEMPLATE"). This repo has
      no Groq, so the chain is Gemini → templates.
    - Phone numbers and other contacts are taken out before anything is read or sent to Gemini (a REMOVED finding says
      so). A draft that hits a BLOCK rule comes back with `blocked: true`.
    - Questions by code (title, openings, wage, hours, overtime, place, holiday, duties for
      template drafts), then the AI's own questions (code "ai") that don't repeat a topic; at most 8.
    - 20 drafts a day per employer (`kaaj.jobs.drafts-per-day`, counted in memory per Bangladesh day, then 429
      `job.draft.limit`); answers are cached by sentence (200 entries) so a retry costs no Gemini call.
  - M3-6 screening: `kaaj.jobs.auto-publish` is now false. When a post is submitted (or a live post is changed), the
    rules decide in the same transaction (`trust.internal.Screening` listens to `JobSubmitted`): a BLOCK hit blocks it
    (reason SCREENING_BLOCKED), a REVIEW hit holds it for an admin (SCREENING_REVIEW); a clean post goes live at once
    unless the AI check is on, then it waits (reason SCREENING) for `GeminiScamReviewer` after the commit. The AI only
    advises: a HIGH risk or a money request sends the post to the admins, never straight to BLOCKED; if the call fails,
    `kaaj.screening.when-ai-fails` (REVIEW) applies. A sweep (`kaaj.screening.sweep-every`) picks up posts whose check
    never ran. Edits of live posts are checked by the rules only.
  - Reports: `POST /api/v1/reports` (any signed-in user; `{"subjectType":"JOB","subjectId":...,"reason":
    "ASKED_FOR_MONEY"|"FAKE_JOB"|"HARASSMENT"|"OTHER","details":...}`) on a live or paused post. One report per person and
    post (409 `report.duplicate`), not one's own post (400), 10 a day (`kaaj.trust.reports-per-day`, 429). After 3 reports
    (`kaaj.trust.reports-to-hold`) the post is hidden (IN_REVIEW, reason REPORTED) until an admin decides.
  - Flyway V360: `trust_case` (one OPEN case per post, with the findings, the AI's answer, the decision and note) and
    `report` (who reported stays in the table, never in any view). New module `trust` (public event `JobRemovedAsScam`).
  - Admin API: `GET /api/v1/admin/cases?status=OPEN|REMOVED|DISMISSED&cursor=` (open: most reported first) ·
    `GET .../counts` · `GET .../{id}` · `POST .../{id}/decision` (`{"decision":"REMOVE_POST"|"SUSPEND_EMPLOYER"|"DISMISS",
    "note":"..."}`, a note of 3–500 characters for every decision; 409 `case.closed`). Each decision writes an audit entry.
    REMOVE_POST blocks the post (reason REMOVED); SUSPEND_EMPLOYER also suspends the owner's account through the new
    `identity.UserAdmin` (not an admin, not oneself); DISMISS puts a held-back post online.
  - Suspended accounts: `SuspendedUserFilter` (after the security context is loaded) ends the session of a suspended user
    on their next request (403 `auth.suspended`); the status is cached for 30 s (`UserStatusCache`).
  - Employer API: `GET /api/v1/employer/jobs/{id}/screening` (why the post is held back, and the admin's note once it
    was removed; never who reported it).
  - `AssistantPanel.tsx` helps employers start a new post or finish a saved draft. It shows example sentences, Bangla and English
    side by side (a switch on phones), the facts, tap answers for the weekly holiday and overtime (added to both descriptions), the findings in plain words, and "Use this draft",
    which fills the form (`draft.ts`) for the employer to check step by step; it is off for a blocked draft.
    "Report this post" (`features/jobs/ReportButton.tsx`) in M2-3's marked place on `/jobs/:id`; guests sign in first.
    The employer's badges and post page say "Being checked" / "Admin review" / "Reported" / "Blocked" / "Removed by
    Kaaj" with the reasons (`FindingList`, the admin note); the page refreshes every 5 s while the check runs. The admin
    queue `/admin/cases` (“Moderation” in the admin links) handles job posts and reported chat messages. Post cases show
    highlighted text (`highlightParts` in `lib/trust.ts`, including Bangla digits), rule hits, any recorded AI assessment,
    reports and the employer. Each decision requires a note.
  - Changes in teammates' code (small): `JobService` (implements `JobModeration`; publishes only when auto-publish is
    on), `Job` (hold, block), `JobRepository` (a row lock, waiting posts), `JobViews` (the draft view), `AppUser`
    (`changeStatus`), `SecurityConfig` (the filter); web `PublicJobPage.tsx`, `JobFormPage.tsx`, `JobDetailPage.tsx`,
    `MyJobsPage.tsx`, `parts.tsx` (the badge takes the reason), `notices.ts`, `navLinks.ts`, `routes.tsx`, and
    `features/auth/api.ts` (a suspended user's `auth.suspended` counts as signed out).
  - Tests: backend `ScamPatternsTest`, `JobRuleChecksTest`, `JobDraftsTest`, `ScreeningTest`, and (Docker)
    `JobDraftFlowTests`, `TrustFlowTests`, `ScreeningAiFlowTests` (a stub reviewer); `MvcLayersTest` also checks the new
    controllers. web/ went from 177 to 201 Vitest tests (trust helpers, the draft mapping, the assistant, reports,
    the employer's screening view, the admin queue).
  - The first 2026-12-12 check recorded 260 backend tests, with the old smoke test dependent on a local database.
    All 201 frontend tests, lint, type checking and the build passed. This run used templates and a stub.
  - Checked again 2026-12-12 with a real free-tier key and made-up posts (a throwaway test, not kept):
    - Assistant: 4 sentences (Banglish pickup driver, Bangla night guard, English riders, garments helper with a phone
      number) all came back from the AI in 1–3 s (the timeout is 9 s), with the right occupation, wage, hours, shift and
      area, both languages, and the phone number taken out (REMOVED finding).
    - Screening: an honest post was PUBLISHED after the AI check. A post asking applicants to buy a uniform and ID card
      and keeping original certificates went to an admin (`ai-high-risk`, asksApplicantsForMoney, both phrases quoted).
    - The earlier credential experiment predates the private-only scope. The current evaluation covers 30 private certificates.
    - `scam-review-system.st` now asks for an empty `licenceNumber` instead of null: a null cost one validation retry.
- M3-1 “Jobs for you” with match reasons and M3-2 ranked applicants (Member-1, Imran).
  The work from `feat/m3-1-m3-2-matching` reached `main` in `3289241`.
  - Flyway V310 for `matching` (`profile_embedding` and `job_embedding`: a `halfvec(1024)` with an HNSW index, the
    model's name and a hash of the text; `match_preference`: how far the job seeker travels; `match_notice`: new-match
    notices sent) and V320 for `application` (an interview's day, time and place on `job_application_step`). The first
    public API of `matching` is the event `NewMatchesFound(jobId, seekerUserIds, at)`.
  - Embeddings (M3-1): Gemini `gemini-embedding-2` (1024 numbers, `SEMANTIC_SIMILARITY`) instead of the spec's BGE-M3
    on Ollama (§13.1), with the same key as M1-1, M3-5 and M3-6, so nothing else has to run. One text recipe for
    profiles and posts (`EmbeddingText`): occupation, skills, verified documents, shifts and job type, with taxonomy
    names in both languages; a post adds its title and the first 400 characters of the duties, contacts taken out.
    - Made again after the commit when a profile is saved (new seeker event `ProfileUpdated`), a document is verified,
      expires or is removed, or a post goes live (`JobPublished`). A sweep every 5 minutes catches up. Only a changed
      text (SHA-256) or a new model is sent again.
    - Without a key, or when Gemini fails, nothing breaks: the similarity counts as neutral, the feed is ordered by the
      facts and how new the post is, and the page says the AI hasn't matched the profile yet.
  - The ranking (§10.5; `Candidates`, `MatchScorer`, `Ranking`):
    - Hard filters in one SQL statement: live posts within the travel radius (`ST_DWithin`) or remote, not applied
      to; up to 300 candidates, the most similar first. Private certificates are matched by trade code; the posts left out are counted ("N jobs need a document").
    - Score: skills 0.30, similarity 0.20, distance 0.15, wage 0.15, experience 0.08, shift 0.07, employer trust 0.05.
      New posts get +0.05 that fades over 14 days, verified documents that meet the post +0.05, and one employer has at
      most 3 posts in the top 10. Where the formulas differ from §10.5: see docs/plans/M3-1.md.
    - Reasons and gaps are codes with values (`NEAR_HOME {km}`, `SKILLS_MATCH {matched, asked}`, `MISSING_SKILL
      {skill}`, ...). The web app turns them into Bangla or English with i18n templates, never AI text.
    - Speed: the ranked list is kept 10 minutes for "Show more" (the first page is always ranked afresh).
      `FeedTimingTests` (1,000 live posts): p95 74 ms, slowest 99 ms (target: under 500 ms).
  - New matches: when a post published in the last 48 hours gets its vector, the 200 nearest profiles are scored, and
    up to 50 people (open to work, within their radius, with the documents, a score of at least 0.7) are announced
    with `NewMatchesFound`, at most 3 a day for each job seeker (`match_notice`). M3-4 delivers the notifications.
  - M3-2: every applicant is scored with the same scorer when the list opens, with no hard filters, so nobody is
    hidden; new profiles get a small boost. Gaps: `MISSING_DOCUMENT`, `MISSING_SKILL`, `LESS_EXPERIENCE`,
    `BEYOND_RADIUS`, `NO_HOME_AREA`, `WAGE_ABOVE_OFFER`, `SHIFT_MISMATCH`. A withdrawn applicant shows only the name,
    last. `matching` reads applications through the application module's new public `Hiring` API (read only);
    opening (VIEWED) and the decisions stay with M2-2's endpoints and rules.
    - An interview needs a day, a time and a place (else 400 `application.interview.required`; with another status
      400 `application.interview.not-allowed`), in Bangladesh time: not in the past (to the minute), at most 60 days
      ahead, a place of 2–200 characters. The job seeker sees them on "My applications" and in the timeline.
    - Declining first shows the employer the polite message the job seeker will get. The statuses keep their names
      (INTERVIEWED, NOT_SELECTED); the screens now say "Interview" and "Decline".
  - API: SEEKER `GET /api/v1/seeker/recommendations?cursor=` (20 a page, with `ready`, `personalised`, `radiusKm`,
    `origin`, `missing` and `needDocuments`) · `PUT .../radius` (`{"radiusKm": 20}`, 1–100 km, else 400
    `matching.radius.invalid`); EMPLOYER `GET /api/v1/employer/jobs/{jobId}/applicants?sort=match|applied&status=&cursor=`
    (20 a page; another sort is 400 `matching.sort.invalid`) · `GET /api/v1/employer/applications/{id}/match` (doesn't
    mark it viewed) · `GET /api/v1/employer/applications/counts-by-job` (for "My jobs"); M2-2's
    `POST /api/v1/employer/applications/{id}/status` also takes `"interview": {"date": "2026-12-15", "time": "10:30",
    "place": "..."}`. Another employer's post or application is 404.
  - Settings: `kaaj.matching` in application.yml (the model, the sweep, the default radius of 10 km, the similarity
    floor 0.75 and ceiling 0.95, the boosts, the employer cap, the new-match threshold and caps).
  - web/:
    - Home (`/`) for job seekers: "Jobs for you" first (loaded lazily), the account and next steps beside it. Each card
      is `JobResultCard` with the save button and its top three reasons; "Why this job?" shows the score and every
      reason. Distance chips (5, 10, 20, 50 km) once the home pin is set; tips that link to the missing profile parts
      and to documents; a note while the AI hasn't matched the profile yet; a card to create the profile; an empty
      state with a link to search. Saving the profile refreshes the feed.
    - `/employer/jobs/:id/applicants` (M2-2's page, rewritten): best match first or applied first, the status tabs with
      counts, and on each row a score bar, two reasons and two gap chips. The opened applicant shows the whole match
      (every reason, the post's skills they have, every gap), the profile and badges, and the decisions: shortlist,
      call for an interview (a form for the day, time and place, checked like the server), hire, and decline (with the
      preview). The “Message” button opens the M3-4 conversation after shortlisting.
    - "My jobs": how many applied to each post and how many are new, linking to the list. The employer's home page
      step 3 links to "My jobs".
    - `/seeker/applications`: the interview's day, time and place; after a decline, a link to "Jobs for you".
    - New `features/feed/`, `features/matching/` (reason and gap texts, score bar) and `features/employer-applicants/`
      (the ranked list's hooks, the interview form, the decision panel, the match section).
  - Matching and ranking changes in teammates' modules
    - Member-2 (Shafin), `seeker` (M1-2): `SeekerSummary.createdAt` (for the new-profile boost; `toSummary` fills it),
      and `SeekerProfileService` publishes the new public event `ProfileUpdated` (in `package-info`); web
      `useSaveSeekerProfile` also refreshes the feed.
    - Member-2 (Shafin), `application` (M2-2): V320, `Interview`, the interview in `ApplicationStep`,
      `JobApplication.decide` and `EmployerApplicationController`'s decision, `counts-by-job`
      (`ApplicantService.countsByJob`), the views, new repository queries, the public `Hiring` API with
      `ApplicationSummary` and `HiringService`, `package-info`, the messages; tests `JobApplicationTest` and
      `ApplicationFlowTests`.
    - Member-2 (Shafin), web `features/applications/`: `ApplicantsPage` (rewritten for the ranked list) and its test,
      `MyApplicationsPage` and its test, `parts.tsx` (`InterviewDetails`, also in the timeline), `steps.ts`, `types.ts`,
      `api.ts` (`useApplicants` replaced by the ranked list, `useDecide` sends the interview, `useApplicantCountsByJob`);
      texts: "Interview" for INTERVIEWED, a politer decline message.
    - Member-3 (Ahsan): `MyJobsPage` and its test (the counts); `AccountDeletionFlowTests` (the new rows go with the
      account or the post); `.env.example` (the key's new uses).
    - Shared: `HomePage` and its test.
    - Member-1's own: `SearchQuery` and `JobSearch` (M2-1; the feed reads the same card columns with the same row
      reader), `DocumentCheckerTest` (M1-1; `SeekerSummary` has one more field).
  - Tests: backend `MatchScorerTest`, `RankingTest`, `EmbeddingTextTest`, more in `JobApplicationTest`, and (Docker)
    10 in `MatchingFlowTests`, `FeedTimingTests`, more in `ApplicationFlowTests` and `AccountDeletionFlowTests`;
    `MatchingEvalTests` (the real key, off by default). web/: `features/matching/parts.test.tsx` (every reason and gap
    in both languages), `features/feed/JobsForYou.test.tsx`, `features/employer-applicants/interview.test.ts`, and
    more in the applicants, my applications, my jobs and home page tests.
  - The 2026-12-13 matching check recorded 300 backend tests with the live test disabled by default.
    The smoke test was omitted under the old database setup. A separate live matching run placed all eight
    expected jobs in the top three. All 245 frontend tests, lint, type checking and the build passed.
- M3-3 AI voice profile and M3-4 messages and notifications (Member-2, Shafin).
  The work from `feat/m3-3-m3-4-voice-messaging` merged in PR #12.
  - M3-3 voice profile (`seeker` module, no migration):
    - `/seeker/profile/voice`: choose Bangla or English, record up to 90 seconds (timer, stops by itself); Chrome and
      Edge write the words as the person speaks, and the person corrects them or types instead. "Fill my profile from
      this" shows every field that was heard next to the current value, with a tick to keep it, and what wasn't heard;
      "Fill my profile form" puts the kept values into the edit form (M1-2), and only Save saves. Linked from the
      profile page, the empty profile and the edit page.
    - Reading: without an AI key, Kaaj's rules (`VoiceFacts`; Bangla, Banglish and English): name (with "Md."/"Mst."),
      phone, occupations through `Taxonomy.matchOccupations`, skills, years of experience (an age is not taken for
      experience), wage and period, home and preferred area, education, languages, shifts, job type. With
      `GEMINI_API_KEY`, Gemini hears the recording (made a 16 kHz mono WAV in the browser) with the words and answers
      structured values; Java checks every value (`VoiceDraft`: taxonomy codes, ranges, enums, the phone format) and the
      rules fill what the AI left empty. If the AI fails or takes over 40 s, the rules read the words.
    - Different from the spec: no Whisper on Groq (the team has no Groq key; the browser and Gemini write the words
      down), and the recording is never stored, which is stronger than "deleted after 30 days" (no `FileStore`, nothing
      to delete).
    - API SEEKER `GET /api/v1/seeker/voice-profile/settings` · `POST /api/v1/seeker/voice-profile` (multipart: `audio`,
      optional WAV of at most 3 MB and 90 s; `transcript`, at most 3,000 characters; `language` bn|en and optional `question`) → transcript,
      source (AI|RULES), fields, heard, notHeard. Errors `voice.*`. The [guided profile](#interactive-voice-profile)
      shares the configured single-note allowance when using Gemini.
  - M3-4 messages and notifications (new module `messaging`, Flyway V340):
    - Chat: shortlisting opens one conversation per application for both people. It stays open while the application
      is shortlisted, called for an interview or hired, and is only readable after a decline or a withdrawal. Phone
      numbers (Bangla digits too), e-mail addresses and WhatsApp/IMO names become "…" before a message is stored
      (`ScamPatterns.removeContacts`, M3-6), with a "hidden" note; the original is never stored. Only the two people
      reach it (anyone else gets 404). 1–1,000 characters, 20 messages a minute per person (in memory), then 429.
    - Notifications, in the reader's language (the server stores values, the web app writes the sentence): a new message
      (one unread per conversation, counting), a new applicant (one unread per post, counting) and a withdrawal
      (employers); the employer's decisions (job seekers; the shortlist one leads to the chat); new matching jobs
      (M3-1's `NewMatchesFound`, at most 3 a day, with the distance from home); a post removed as a scam (M3-6's
      `JobRemovedAsScam`, to everyone who applied); a document about to expire (M1-1's `CredentialExpiring`); the
      verification result (M1-3's `EmployerVerified` and `EmployerRejected`). All from `@ApplicationModuleListener`s,
      after the other module's commit. Applications are read through M3-2's `Hiring`.
    - Real time with Server-Sent Events (`GET /api/v1/events`) instead of the spec's WebSocket: the server only has to
      say "something changed", sending stays a normal POST with the session and CSRF checks, and it works through the
      Vite proxy. The page then reloads what changed; the counts are also checked every 30 seconds.
    - V340 (M3-4's range, after V250, V310 and V320): `conversation`, `message`, `notification`. Every table goes with
      the account, the post or the application (`ON DELETE CASCADE`), so deleting an account needs no listener.
    - API (signed-in job seekers and employers): `GET /api/v1/conversations` · `POST .../` (`{"applicationId"}`: the
      conversation, opened if needed; 409 `chat.not-open` before the shortlist) · `GET .../{id}` ·
      `GET .../{id}/messages?cursor=` (50, oldest first; the cursor loads older ones) · `POST .../{id}/messages`
      (`{"body"}`; 409 `chat.closed`, 400 `chat.message.empty` / `chat.message.too-long`, 429 `chat.too-fast`) ·
      `POST .../{id}/read`; `GET /api/v1/notifications?cursor=` · `GET .../unread-count` (`{notifications, messages}`)
      · `POST .../{id}/read` · `POST .../read-all`; `GET /api/v1/events` (`text/event-stream`).
    - web/: messages and bell icons with unread counts in the header (job seekers and employers); `/notifications`;
      `/messages` and `/messages/:id` (the conversations beside the chat on wide screens, one at a time on phones;
      Enter sends, Shift + Enter starts a new line, Bangla keyboards included); "Message the employer" on "My
      applications" from the shortlist on; "Message" in M3-2's decision panel.
  - Voice and messaging changes in teammates' modules
    - Member-1 (Imran), M3-2: `DecisionPanel.tsx` (the "Message" button in its marked place; for a hired applicant,
      with nothing left to decide, the panel shows just the button); the `Hiring` API and `HiringService` (new
      `applicationForSeeker`, for the job seeker's side of a chat); `application/package-info` ("M3-3" → "M3-4").
    - Shared: `AppLayout.tsx` (the icons), `UserMenu.tsx` (from 1280 px the account button shows only the avatar: with
      the icons, the job seeker's header was 90 px too wide in both languages), `routes.tsx`, `application.yml`
      (`kaaj.voice`), both messages files, `bn.ts`/`en.ts`.
    - Member-3 (Ahsan), account deletion: `AccountDeletionFlowTests` also checks that a chat, its messages and the
      deleted person's notifications go with the account, and the other person keeps theirs (PROJECT_CONTEXT asks
      every new table for this check).
    - Member-2's own: the profile pages (M1-2: "Fill by voice", and the edit form takes the voice values) and "My
      applications" (M2-2).
  - Tests: backend `VoiceFactsTest` (8), `NotificationListenersTest`, and (Docker) 4 in `VoiceProfileFlowTests` and 6
    in `MessagingFlowTests`; web 7 in `features/voice-profile/` and 10 in `features/messaging/`.
  - Checked 2026-12-13 after merging main (M3-1 / M3-2) into the branch (Docker running, dev database on 5433):
    `mvnw test` 320 tests, 0 failures (1 skipped: M3-1's eval with a real key, off by default). In web/: all 262 tests,
    lint, type check and build pass. In Chrome on the running app (dev profile; the AI wasn't used, so the rules read
    the voice note): a voice note with a fake microphone, the words corrected, the review, the form filled ("Md. Rakib
    Hasan" came out as "Md": fixed, with a test). Karim shortlists Rakib; Rakib's bell changes without a reload; the
    notification leads to the chat; Karim's message with a phone number arrives live with the number hidden; Rakib
    answers in Bangla with a number in Bangla digits (hidden too) and Karim sees it live; phone width; Rakib withdraws,
    and the chat closes for Karim at once and he is told. No errors in the console.
- [PR #14](https://github.com/Aliimran402/Kaaj/pull/14) merged the following audit fixes into `main` on 2026-12-14.
  - Closed-post page (M2-3, M2-1, M2-2): `GET /api/v1/jobs/{id}` now answers for a closed or paused post too, with
    `state` (OPEN, PAUSED, CLOSED) and `closedAt`. It still answers 404 for a post that was never live, or that is held
    or blocked. `/jobs/:id` shows a notice instead of the apply button. "My applications" and "Saved jobs" link to
    every post that has a page (`viewable` in their views).
  - Admin account actions (M3-6, identity):
    - `POST /api/v1/admin/users/{id}/suspend` and `.../reactivate` (a reason of 10–500 characters, an audit entry,
      events `AccountSuspended` / `AccountReactivated`).
    - `PUT .../{id}/role` (`{"role", "reason"}`, job seeker ↔ employer). It is refused with 409
      `admin.user.role-has-data` while the account has data that belongs to its role. Each module tells `identity`
      through the new SPI `identity.RoleBoundData` (seeker, credential, employer, matching).
    - A session whose role has changed answers 401 `auth.role-changed`, so the person signs in again.
    - `/admin/users` has the actions (`AccountActionPanel`).
  - A suspended employer's posts (M3-6, M2-3): suspending an employer takes all their live and paused posts offline
    (BLOCKED, reason `EMPLOYER_SUSPENDED`, `AccountStatusJobsListener`). Reactivating gives them back as PAUSED, the one
    new transition (BLOCKED → PAUSED). A post an admin removed stays removed.
  - Reporting chat messages (M3-6, M3-4):
    - V361: `message.removed_at`. V362: the case decisions add REMOVE_MESSAGE and SUSPEND_SENDER.
    - The SPI `trust.MessageModeration` is implemented by messaging (`MessageModerationService`).
    - `POST /api/v1/reports` takes `subjectType: "MESSAGE"`. Only the other person in the chat can report a message,
      once (codes `report.own-message`, `report.message-removed`, `report.message-duplicate`, `message.not-found`).
    - The case shows the message, both people, the post and the 5 messages before it. The admin can remove the message
      (both people see "Kaaj removed this message after a report"), remove it and suspend the sender, or dismiss.
    - Deleting an account removes the cases about its chats.
    - web: a Report button on the other person's messages, and message cases in `/admin/cases`.
  - The admin home links the moderation queue and the users page (no more "Coming soon").
  - One app to deploy: `.\mvnw.cmd -Pweb -DskipTests package` builds web/ (frontend-maven-plugin, its own Node 24) into
    the jar's `static/`. `shared/internal/WebAppConfig` serves index.html for the app's pages (never for /api,
    /oauth2, /login/oauth2, Swagger, /actuator or files) with `Cache-Control: no-cache`. See README "Run as one app".
  - The assistant also helps finish a saved draft (M3-5); a submitted post still has no assistant.
  - Read notifications are deleted after 90 days (`NotificationCleanup`, every night at 03:30 Dhaka time;
    `kaaj.notifications.keep-read-days`, `kaaj.notifications.cleanup-cron`).
  - Events are stored (`spring-modulith-starter-jdbc`):
    - Spring Modulith creates the `event_publication` table at start; it is not a Flyway migration.
    - An event for an `@ApplicationModuleListener` is saved with the transaction and deleted once the listener has
      run. A failed one stays, and is sent again when the app restarts.
    - So `AccountDeletionNotice` (an email address and the reason) is kept until its mail is sent.
  - Uploads can be sent twice safely (M1-1): V111 `seeker_document.upload_key`. Upload and retake take an
    `Idempotency-Key` header. The same key returns the first document, and does not count against the daily limit.
    A key used by someone else, or on another document, answers 409 `credential.idempotency-key-used`. The web app
    keeps one key per upload until it succeeds.
  - All five opt-in Gemini evaluations passed on 14 December 2026. The following acceptance criteria apply to the
    fictional sample sets. See [measured scores](PROJECT_CONTEXT.md#live-gemini-evaluations).
    - M1-1 `CredentialReadingEvalTests` requires at least 27/30 correctly read private certificates, including
      rotated and blurred examples.
    - M3-1 `MatchingEvalTests` requires the expected job in the top three for all eight profiles by both
      the combined score and embedding similarity alone.
    - M3-3 `VoiceReadEvalTests` requires at least 9/10 transcripts read and 85% of checked facts correct.
    - M3-5 `JobDraftEvalTests` requires at least 13/15 answers, 90% of checked facts correct and no invented wages.
    - M3-6 `ScamReviewEvalTests` requires at least 22/24 answers, 11/12 scams flagged, 6/7 subtle scams found
      by Gemini and no more than two legitimate posts held.
    - `CredentialEvalSamplesTest` and `ScamEvalSamplesTest` validate the samples in the regular suite without Gemini.
  - The original five [Playwright scenarios](web/e2e/README.md) grew to 13 default tests by 19 December.
    Coverage includes account access, discovery, hiring, certificate review, chat, moderation, both assistants
    and screenshot reading. Two opt-in tests score fictional offers and replay their transcripts.
    The default test configuration runs the bundled jar on port 8092 and recreates `kaaj_e2e`.
    Mail stays local and Gemini is off in the Playwright suite.
  - Module 3 together: `ModuleThreeFlowTests` (one story through M3-5, M3-6, M3-3, M3-1, M2-2, M3-2, M3-4 and M3-6
    again), and the demo script `DEMO.md`.
  - Employer review uses business and contact details. Government documents are outside the project scope.
  - Changes by member in PR #14
    - Member-1 (Imran):
      - M1-1: `SeekerDocument`, `SeekerDocumentRepository`, `DocumentService` and `SeekerDocumentController` (the
        upload key), new `CredentialRoleData`, `CredentialFlowTests` (+1 test), and the web `documents/api.ts` with its
        test.
      - M2-1: `SearchQuery`, `JobSearch` and `SearchViews` (saved jobs' `viewable`), `SavedJobsPage`,
        `SaveJobButton` (`onlyIfSaved`), and `JobSearchFlowTests`.
      - M3-1: new `MatchingRoleData` (saved jobs count as a job seeker's data).
    - Member-2 (Shafin):
      - M1-2: new `SeekerRoleData`.
      - M2-2: `ApplicationViews.JobBrief.viewable`, `MyApplicationsPage`, `ApplyButton` (`open`), and the applications
        `types.ts` / `testData.ts`.
      - M3-4: `ConversationStore` (`removed`, `findMessage`, `removeMessage`, `messageIdsInConversationsOf`; the list's
        last message skips removed ones), `MessagingViews.MessageView.removed`, `NotificationStore.deleteReadBefore`,
        new `MessageModerationService` and `NotificationCleanup`, and `MessagesPage` (Report, the removed state) with
        its test and test data.
    - Member-3 (Ahsan): the job, trust and employer changes above, `JobFlowTests`, `JobTest` and `TrustFlowTests`.
      The admin users page and the account services in `identity`.
    - Shared: `pom.xml` (the `web` profile, the JDBC event registry), `application.yml`, both messages files,
      `bn.ts`/`en.ts`, `HomePage`, README, and Playwright in `web/package.json`.
  - The job generator published 20 sample jobs in isolation, including all three driving roles without licence requirements.
  - Windows startup and repair checks passed for missing and broken runtimes, damaged frontend packages, a broken
    Maven installation, offline rollback and healthy restarts. A Debian trial reached Docker installation.

## December feature log

### Conversational job search

**19 December 2026 · Imran · M2-1**

- `POST /api/v1/jobs/interpret` accepts a CSRF-protected message of 1–500 characters in `text` and
  optional `useAi`. It returns filter changes and clarification flags. Guests can use the local parser.
  `GET /api/v1/jobs/interpret/settings` reports Gemini availability to signed-in job seekers.
  When selected for this message, Gemini receives contact-masked text. Provider failure or an
  eight-second timeout leaves the local edit available. Interpretation has its own per-minute counter.
- The server checks taxonomy codes and numeric ranges. The browser asks for one area, a pay period
  or a starting point when needed. It keeps confirmed filters in the URL across follow-ups.
  Starting over clears all filters. The keyword form and filter sheet remain available.
  Commit `0fcd3e3` separates working hours and days from pay. It also keeps rejected shifts and job
  types out of the proposed filters and offers a choice when no replacement was supplied.
- `GET /api/v1/jobs` also accepts `area` (up to 120 characters) and `guaranteed=true`. Known area names
  match Bangla and Latin variants, including numbered sectors. An area name never supplies coordinates.
  The guaranteed minimum compares against the lowest advertised pay using the same 26-day conversion.
- [Parser tests](src/test/java/app/kaaj/matching/internal/SearchInterpreterTest.java),
  [provider tests](src/test/java/app/kaaj/matching/internal/SearchAssistantTest.java) and
  [database tests](src/test/java/app/kaaj/JobSearchFlowTests.java) cover validation, fallback and real posts.

### Interactive voice profile

**19 December 2026 · Shafin · M3-3**

- The existing multipart voice endpoint accepts an optional `question` naming a supported profile field.
  The browser sends only this question ID and the current answer, language and optional recording.
  Short replies use the question for context. Editing the transcript excludes the recording.
- A temporary draft starts from the saved profile, skips answered questions and accepts corrections.
  Browser speech synthesis can read the current question. Typing and skipping work without a microphone.
  Review requires a tick for mobile number, pay and replacements. Only the profile editor saves changes.
  Commit `b1fb21e` keeps missing experience separate from a confirmed zero. A name or occupation
  alone must leave the experience question open. “No experience” is an explicit answer.
- The daily allowance (`kaaj.voice.per-day`, default 10) covers single notes and guided Gemini calls.
  Guided answers can continue with text after the allowance runs out, up to 50 guided turns per seeker
  per Bangladesh day. Counters live in server memory. No new database tables are needed.
- [Voice API tests](src/test/java/app/kaaj/VoiceProfileFlowTests.java) exercise the Bangla example,
  simulated audio and provider failures. [Browser tests](web/e2e/assistants.e2e.ts) exercise both assistants.

### Discovery, account access and job drafts

**16 December 2026 · PR #15 and commits `5852a10`, `6a3d346`, `a87ec62` and `ec1b16a`**

- Guests can search from `/`, filter **Latest jobs** by job type and keep the filter when opening
  all results and returning. On `/jobs`, a tap or Enter sets a map pin. Clearing the pin disables
  the radius slider until a new point is selected.
- The homepage banner and three-step **How Kaaj works** guide support keyboard navigation and pausing.
  The guide switches between seeker and employer steps. Registration links preselect the role.
  Login and registration have new illustrations. The entry animation respects reduced motion.
- Employers see up to four recent posts and links to applicants. Admins see pending business and
  certificate counts and open cases. Both application lists support Left, Right, Home and End on status tabs.
- The M3-5 template recognizes Baridhara in Bangla and English and accepts a standalone monthly amount
  without a currency marker. `JobDraftsTest` checks that sales targets and fuel costs stay out of wages.

### Public business profiles and worker reviews

**16 December 2026 · `5852a10` · `review` module · [V380](src/main/resources/db/migration/V380__business_reviews.sql)**

- `/businesses/:id` shows verification, membership dates, up to three live openings and worker feedback.
  The owner must be active. A business must be verified or have a previously published job currently
  in `PUBLISHED`, `PAUSED` or `CLOSED` status. A private draft alone cannot make the profile public.
- Public `GET /api/v1/businesses/{id}/reviews?page=0` returns up to ten reviews per page, count, average,
  `hasMore` and viewer eligibility. Public `GET /api/v1/reviews/latest` returns up to six recently
  updated reviews. Review entries include feedback from active authors and omit worker and job identifiers.
  The homepage uses labelled browser-only examples when the latest list is empty.
- **My applications** uses `job.employerId` to link hired workers to the business.
  `PUT /api/v1/seeker/businesses/{id}/review` requires a `HIRED` application with that business,
  a rating from 1 to 5 and a comment of 10–600 characters. A repeat submission updates the same row.
  `DELETE` on the same path removes only the signed-in worker's review. Both writes return 204.
- `business_review` enforces one row per employer and seeker. Deleting either referenced record
  cascades to its reviews. See [ApplicationFlowTests](src/test/java/app/kaaj/ApplicationFlowTests.java)
  and [BusinessPage tests](web/src/features/reviews/BusinessPage.test.tsx).

### Private job offer checks

**18 December 2026 · `7f9bc36` · Ahsan Habib · `trust` module**

- At `/seeker/offer-check`, a signed-in seeker can paste Bangla, Banglish or English text or select
  one JPG or PNG up to 4 MB and 16 megapixels. The worker can cover details before local OCR,
  compare uncertain amounts against the masked preview and edit the transcript before submission.
- `GET /api/v1/seeker/offer-check/settings` returns `aiEnabled` and `maxLength`.
  `POST /api/v1/seeker/offer-check` accepts `text` (1–3,000 characters, excluding blank input),
  optional `answer` and `useAi`. Each check and follow-up counts toward 30 requests per account
  per hour per server by default. Invalid text returns `offer.text` and excess requests return `offer.limit`.
- Java returns `HIGH`, `MEDIUM`, `LOW` or `UNCLEAR` with quoted evidence and `aiUsed`.
  An ambiguous charge can trigger `askPayment`. Resubmit the text with `I_PAY`, `COMPANY_PAYS`
  or `UNSURE`. Employer coverage removes the ambiguous cost warning while independent signals remain.
- `OfferExamples` uses PostgreSQL `pg_trgm` to compare normalized wording against 13 fictional examples.
  It displays only the closest match with `word_similarity` of at least 0.62. Similarity does not set risk.
- Screenshots stay on the device. Kaaj neither saves the submitted message nor files a moderation report.
  With the server flag, API key and per-offer consent, Gemini receives text with recognizable contacts
  masked. Remove personal details manually first. The default timeout is 12 seconds, with local rules
  available if the provider fails. See the [evaluation instructions](web/e2e/README.md#job-offer-evaluation).

## Current verification

A clean export of `b1fb21e` on 19 December passed **358 regular backend tests, 304 frontend tests
on rerun, 18 script tests and 13 default Edge scenarios**. Both offer datasets and the replay passed.
All 18 migrations applied through V380. Search and feed p95 stayed below 500 ms on 1,000 jobs.

The [submission test report](TEST_REPORT.md) covers the separate live evaluation classes, synthetic audio,
the initial frontend failure, the supplemental closing-date and review workflows and the generator profile.
All seven live Gemini methods passed in six classes with no skips. The two current voice methods cover
ten transcripts and three short guided answers. The outside checker obtained 12/12 expected decisions.
See [earlier runs](PROJECT_CONTEXT.md#full-run-on-14-december) for the populated migration rehearsal.

## Open points

### Submission

1. Share the tested code and updated report. Verify that the submission includes `0fcd3e3` and
   `b1fb21e` or their equivalent changes. See [revision details](TEST_REPORT.md).
2. Rehearse the [full demo](DEMO.md) with fictional accounts, the private training certificate, a real
   microphone in Chrome or Edge, chat and moderation.
3. Check the report and slides against the course rubric. State which datasets were fictional.

### Deployment and optional follow-up

- If deploying Google sign-in, register the deployed redirect URI and verify login on that origin.
- Verify end-to-end startup on Linux and macOS. The Debian container restricted the nested Docker daemon.
- If integrating the older web app, agree how to import its `bn.json`/`en.json` into this repository's `bn.ts`/`en.ts`.
  The current submission covers the web app. Android is outside its scope.

### Design and scaling notes

- Matching reads `CredentialBadges` directly, avoiding a duplicate `seeker_profile.documents` store and a module cycle.
- Preserve `matchOccupations` if replacing `StaticTaxonomy` so misspellings such as “draiver” continue to work.
- Changing `kaaj.matching.embedding-model` triggers re-embedding in batches of up to 10 calls of 50 texts every five minutes.
  Use fictional profiles and posts for evaluations.
- Upload, draft, search, voice, offer check and chat limits, draft caching, the ten-minute feed list and live streams use one
  server's memory. A multi-server deployment would need shared storage and a channel for live updates.
  Applicant scores are calculated when a list opens. Revisit caching if lists grow large.

## Original requirements

The original course materials include `Kaaj_The_Job_Project_Context_1.md`, the Module 1–3 build prompts
and `Kaaj_Web_App_Member3_Update.md`. These are separate from the tracked project documentation.

### Module 3 responsibilities for Imran Ali

- **Feature 7 · AI job matching and reasons (M3-1).** Rank jobs in “Jobs for you” by skills, location, wage and shift.
  Show short reasons such as distance, matched skills and private training certificates.
- **Feature 8 · Ranked applicants (M3-2).** Sort applicants by match score, show matched skills and gaps,
  and offer actions to shortlist, interview, hire or decline.

