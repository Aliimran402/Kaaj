# Kaaj — Product, Architecture & Technical Reference

**Kaaj – The Job** is a Bangla-first web application connecting blue-collar and everyday workers in Bangladesh with verified employers and nearby openings.

**Team (CSE471 · Group 08):** Member-1 Md. Imran Ali · Member-2 Shafin Ahmed · Member-3 Ahsan Habib

## Contents

1. [Product overview](#1-product-overview)
2. [Tech stack, architecture & modules](#2-tech-stack-architecture--modules)
3. [Engineering rules & conventions](#3-engineering-rules--conventions)
4. [Platform core & account management](#4-platform-core--account-management)
5. [Feature specifications & APIs](#5-feature-specifications--apis)
   - [Module 1 · Profiles & verification](#module-1--profiles--verification)
   - [Module 2 · Search, jobs & applications](#module-2--search-jobs--applications)
   - [Module 3 · AI features, communication & trust](#module-3--ai-features-communication--trust)
   - [AI assistants & business reviews](#ai-assistants--business-reviews)
6. [Local setup, deployment & testing](#6-local-setup-deployment--testing)
7. [Verification & benchmarks](#7-verification--benchmarks)
8. [Design & scaling notes](#8-design--scaling-notes)
9. [Demo walkthrough](#9-demo-walkthrough)

---

## 1. Product overview

### Purpose & positioning

Kaaj serves blue-collar workers in Bangladesh who want to find safe work close to home—and employers who need to post clear vacancies, compare applicants, and hire reliably.

- **Public promise:** Always free for workers (*চাকরিপ্রার্থীদের জন্য সবসময় বিনামূল্যে*).
- **Search in everyday language:** Workers can search in Bangla, Banglish, or English (e.g., “ড্রাইভার” or “draiver”), compare daily or monthly Taka wages before applying, check distance from home, and use one saved Kaaj profile instead of a PDF CV.
- **Explainable matching:** “Jobs for you” explains why an opening matches (skills, travel radius, wage, shift, verified certificates). Employers see both strengths and gaps for every applicant while making all hiring decisions themselves.

### Core user journeys

- **Finding work:** Anyone can browse live posts at `/jobs`. Signed-in job seekers save jobs, build profiles by form or voice, check outside offers privately, apply in one click, and track status in **My applications** (withdrawing and reapplying while a post remains open).
- **Hiring:** Employers save business details and submit for admin approval, draft bilingual posts from one sentence, set deadlines, rank applicants by fit or arrival order, shortlist, schedule interviews (date, time, place), and hire or decline.
- **Communication:** Shortlisting opens a private per-application chat (read-only after decline or withdrawal) with contact details masked. Real-time notifications appear in each user's chosen language.
- **Trust & review:** Admins verify employer business/contact details and review private vocational/training certificates, flagged posts, and reported messages. Every moderation action requires a reason and records an audit entry.

### Product principles & constraints

1. **Decision-ready listings:** Always show pay period, wage range, shift, location, and employer verification status before asking a worker to apply.
2. **Human confirmation first:** Let workers and employers inspect and edit anything AI heard or drafted before saving or publishing; never invent wages or coordinates.
3. **Transparent ranking:** Ranking orders applicants and keeps everyone visible—never auto-rejects.
4. **Clear privacy boundaries:**
   - Public job posts never expose employer contact details.
   - Chat masks phone numbers, emails, and WhatsApp/IMO handles before storage.
   - A job seeker's phone number is visible only to the hiring employer inside an opened application, and hidden again if withdrawn.
   - Government-issued IDs, trade licences, and BRTA driving licences are outside Kaaj's verification scope; Kaaj verifies only private vocational/training certificates (`PRIVATE_TRAINING_CERT`, `PRIVATE_VOCATIONAL_CERT`) and employer business profiles.
   - Every AI feature is optional: without `GEMINI_API_KEY`, the full app runs via deterministic rules, templates, and admin review.

### Accessibility, brand & visual rules

- **Language:** Bangla by default (`bn`) with full English (`en`) support across UI, validation, API errors, and notifications. Accepts both Bangla and Latin digits; formats numbers in the active language with lakh grouping.
- **Mobile-first:** Every screen works down to **360 px** width with **44 px** minimum touch targets, visible keyboard focus rings, skip link, generous Bangla line heights (`1.45`–`1.65`) for vowel marks/conjuncts, and at least **4.5:1** normal text contrast.
- **Visual identity:** Primary blue `#2459A5`, soft banner `#EDF1FA`, warm page ground `#F6F5F1`, crisp white rounded cards; logo in [Logo.tsx](web/src/components/Logo.tsx) and favicon in [favicon.svg](web/public/favicon.svg).

---

## 2. Tech stack, architecture & modules

### Tech stack

- **Backend:** Java 25 (Temurin), Spring Boot 4.1.2, Spring Modulith 2.1.2 (with JDBC `event_publication` outbox), Spring Security (session cookies + SPA CSRF + Google OAuth2), Spring AI 2.0.3 (`spring-ai-starter-model-google-genai`, plus Google GenAI Java SDK for embeddings), Apache Commons Text 1.15 (Jaro-Winkler), Maven wrapper (`mvnw` / `mvnw.cmd`).
- **Database:** PostgreSQL 18 + **PostGIS** (distance search), **pgvector** (`halfvec(1024)` HNSW matching), and **`pg_trgm`** (fuzzy title/Banglish search & offer similarity); managed via Flyway (`V1`–`V390`).
- **Frontend (`web/`):** React 19.3, TypeScript 7.0, Vite 8.3, Tailwind CSS 4.3, React Router 8.5, TanStack Query 5.108, React Hook Form 7.92 + Zod 4.6, i18next 27, lucide-react 1.74, Leaflet 1.9 (OpenStreetMap), Tesseract.js 7 (local bundled Bangla + English OCR assets—no CDN).
- **Testing:** JUnit 5, MockMvc, Testcontainers (PostgreSQL 18), Spring Modulith `ModularityTests`, Vitest 5.1, oxlint, Playwright (Edge/Chromium).
- **Deployment:** Multi-stage [Dockerfile](Dockerfile) (`node:24-slim` → Temurin 25 JDK → non-root Temurin 25 JRE) and Render Blueprint ([render.yaml](render.yaml)) with `application-prod.yml`.

### Backend modules (`app.kaaj.*`)

| Module | Responsibility | Key Migrations |
| --- | --- | --- |
| `identity` | Accounts, email codes, login throttling, Google OAuth2, sessions, audit log, admin user actions, email delivery | `V1` |
| `shared` | `FileStore` (`disk` / `database`), `Taxonomy`, `ScamPatterns`, `Transliteration`, `AreaNames`, `CursorPage`, `ApiException`, `WebAppConfig`, `HealthController`, `DatabaseUrlInitializer` | `V390` |
| `credential` | M1-1 private vocational & training certificates, async Gemini reading, trade badges, expiry job | `V110`, `V111`, `V370` |
| `seeker` | M1-2 job seeker profile, completeness, photo, M3-3 voice profile & guided interview | `V120` |
| `employer` | M1-3 employer business profile & admin verification | `V130`, `V131` |
| `job` | M2-3 job posts, deadlines, expiry cron, M3-5 AI job-post assistant, demo batch seeder (`dev`) | `V230`, `V231` |
| `application` | M2-2 one-click apply, status timeline, interview scheduling, `Hiring` SPI | `V250`, `V320` |
| `matching` | M2-1 search, conversational search & saved jobs; M3-1 "Jobs for you" embeddings & feed; M3-2 ranked applicants | `V240`, `V310` |
| `messaging` | M3-4 shortlist chat, contact masking, live SSE (`/api/v1/events`), notifications & cleanup | `V340` |
| `trust` | M3-6 scam screening, post & message reports, moderation queue, private offer checks | `V360`, `V361`, `V362` |
| `review` | Public business profiles & verified-hire worker reviews | `V380` |

### Feature ownership matrix

> Feature IDs follow repository PRs and Flyway numbering (`MX-Y` → migrations `VXY0`–`VXY9`).

| ID | Feature | Owner |
| --- | --- | --- |
| Shared | Auth, roles, Gmail/Brevo/Resend mail, Google sign-in, file storage, admin user actions, Render deployment | All |
| M1-1 | Private vocational & training certificates | Member-1 · Md. Imran Ali |
| M1-2 | Job seeker profile | Member-2 · Shafin Ahmed |
| M1-3 | Employer profile & admin approval | Member-3 · Ahsan Habib |
| M2-1 | Job search, filters, saved jobs & conversational search | Member-1 · Md. Imran Ali |
| M2-2 | One-click apply & application tracking | Member-2 · Shafin Ahmed |
| M2-3 | Post & manage jobs | Member-3 · Ahsan Habib |
| M3-1 | AI job matching with reasons ("Jobs for you") | Member-1 · Md. Imran Ali |
| M3-2 | Ranked applicants for employers | Member-1 · Md. Imran Ali |
| M3-3 | AI voice profile & guided voice assistant | Member-2 · Shafin Ahmed |
| M3-4 | Messages & notifications | Member-2 · Shafin Ahmed |
| M3-5 | AI job-post assistant | Member-3 · Ahsan Habib |
| M3-6 | Scam screening, moderation & private offer checks | Member-3 · Ahsan Habib |

### Web routes

- **Public:** `/` (guest welcome or role home), `/jobs`, `/jobs/:id`, `/businesses/:id`, `/login`, `/register`, `/verify`.
- **Seeker (`SEEKER`):** `/seeker/profile`, `/seeker/profile/edit`, `/seeker/profile/voice`, `/seeker/documents`, `/seeker/saved-jobs`, `/seeker/applications`, `/seeker/offer-check`.
- **Employer (`EMPLOYER`):** `/employer/profile`, `/employer/jobs`, `/employer/jobs/new`, `/employer/jobs/:id`, `/employer/jobs/:id/edit`, `/employer/jobs/:id/applicants`.
- **Shared signed-in (`SEEKER`, `EMPLOYER`):** `/messages`, `/messages/:id`, `/notifications`.
- **Admin (`ADMIN`):** `/admin/verification`, `/admin/documents`, `/admin/cases`, `/admin/users`.

---

## 3. Engineering rules & conventions

- **Module boundaries:** Modules under `app.kaaj.*` communicate only through top-level public types/events, never `internal/` packages (verified by `ModularityTests`). Because `credential` reads names via `SeekerDirectory`, `seeker` must not depend on `credential`—consumers read badges through `CredentialBadges`.
- **MVC layer checks:** `MvcLayersTest` enforces that Spring controllers never touch repositories, SQL, or files directly; `web/src/architecture.test.ts` enforces that React pages reach the API only through TanStack Query hooks in `features/*/api.ts`.
- **API & error contract:** All endpoints live under `/api/v1`. Errors return RFC 9457 `ProblemDetail` with a `code` property and localized `detail` resolved via `messages.properties` and `messages_bn.properties` using `Accept-Language`.
- **Authentication & CSRF:** Cookie-backed sessions with Spring Security SPA CSRF (`XSRF-TOKEN` cookie → `X-XSRF-TOKEN` header). All API calls go through `apiFetch` in [api.ts](web/src/lib/api.ts).
- **Flyway discipline:** Never edit a merged migration. Shared tables use `V1`–`V9`; feature `MX-Y` uses `VXY0`–`VXY9` (or a higher version when altering a later feature's table, e.g., `V240` alters `job` from `V230`). `application-dev.yml` enables `out-of-order` upgrades for existing dev databases; fresh databases apply strictly in order.
- **Frontend standards:**
  - `web/src/i18n/bn.ts` defines the canonical translation keys and `en.ts` is type-checked against it.
  - Reuse shared components in `web/src/components/ui.tsx`, `JobResultCard`, `SaveJobButton`, `FileUpload`, `MapPicker`, `VerifiedBadge`, `VerifiedSkillBadges`, `ScoreBar`, `ReasonList`, `GapChips`, and `FindingList`.
  - Use `formatNumber` (Bangla digits + lakh grouping) for display and `toAsciiDigits` before submitting user-entered numbers. Zod errors use `validation.*` i18n keys.
  - Lazy-load role routes under `<RequireRole roles={[...]} />` in [routes.tsx](web/src/routes.tsx); declare nav/home links in `navLinks.ts`.
  - Note `lucide-react` 1.x renames: `CircleExclamationPoint`, `TriangleExclamationPoint`, `CircleQuestionMark`, `Building`, `ShieldExclamationPoint`, `WandSparkles`.
- **Credential & approval scope (`V131`, `V370`):** Employers submit profile/contact details directly without file attachments. Seekers upload only `PRIVATE_TRAINING_CERT` or `PRIVATE_VOCATIONAL_CERT`; matching uses exact trade codes (e.g., `CERT:welder`). `V370` excludes legacy out-of-scope uploads from badges and matching.

---

## 4. Platform core & account management

### Authentication, security & email delivery

- **Sign-up & login (`/api/v1/auth/**`):** Email + password sign-up sends a 6-digit HMAC-hashed verification code (valid 10 min, 60 s resend cooldown, max 5 codes/hr, max 5 wrong tries, PostgreSQL advisory-locked per address). Returning users sign in with email + password or Google OAuth2 (`/api/v1/auth/google`, mobile ID token flow `/google/challenge` + `/google/token`). Roles: `SEEKER`, `EMPLOYER`, `ADMIN` (first admin bootstrapped from `KAAJ_ADMIN_EMAIL` / `KAAJ_ADMIN_PASSWORD` when none exists; Google login is disabled for `ADMIN`).
- **Brute-force & session protection:**
  - `LoginLimit` throttles repeated failed password attempts per normalized email (`kaaj.auth.login-failures-per-window`, default 15 per 15 min) and per IP (3x cap), returning `429 auth.login.too-many` and clearing on success.
  - `UserStatusCache` (30 s TTL, evicted immediately on admin action) backs both `DeletedAccountFilter` (invalidates sessions of deleted accounts on their next API call) and `SuspendedUserFilter` (invalidates suspended or role-changed sessions with localized `403 auth.suspended` / `401 auth.role-changed` ProblemDetail responses).
- **Email transport (`MailDelivery`):** Supports `smtp` (Gmail STARTTLS 587 locally), `resend`, `brevo`, and `auto` (used in `prod`: Resend if `RESEND_API_KEY` is set, else Brevo if `BREVO_API_KEY` is set, else SMTP), plus `kaaj.mail.log-only=true` for local dev logs. HTTP delivery failures throw `MailSendException`, rolling back registration cleanly (`503 auth.code.delivery`).

### File storage & taxonomy

- **`FileStore` (`DiskFileStore` / `DatabaseFileStore`):** Validates true media type from magic bytes (JPEG, PNG, PDF), rejects files > 3 MB, re-encodes images to strip EXIF/GPS metadata and reject corrupt files or images exceeding `kaaj.files.max-pixels` (default 40 MP; 16 MP in `prod`), and serves private documents with `Cache-Control: no-store` and restrictive `Content-Security-Policy` headers.
  - `kaaj.files.store=disk` (default locally): stores under `kaaj.files.dir` (`data/uploads`).
  - `kaaj.files.store=database` (default in `prod` / Render): stores in PostgreSQL `stored_file` (`V390`).
- **`Taxonomy` (`/api/v1/taxonomy/occupations`, `/skills`):** 37 occupations and 50 skills cached for 1 hour, searchable in Bangla, Banglish, and English. `matchOccupations` normalizes Unicode NFC, transliterates Bangla (`shared/Transliteration`), and applies trigram similarity ≥ 0.45 (`Trigrams`) so misspellings like “draiver” or “plambar” resolve cleanly.

### Admin user management & account deletion

- **Page `/admin/users` & API (`/api/v1/admin/users`):**
  - `GET /api/v1/admin/users?role=SEEKER|EMPLOYER&q=&cursor=&size=20` (keyset paging, newest first, max 50) and `GET .../counts`.
  - `POST .../{id}/suspend` and `.../reactivate` (reason 10–500 chars; audit entry; `AccountSuspended` takes employer live/paused posts offline as `BLOCKED` with reason `EMPLOYER_SUSPENDED`; `AccountReactivated` restores them as `PAUSED`).
  - `PUT .../{id}/role` (`SEEKER` ↔ `EMPLOYER`, reason 10–500 chars; refused with `409 admin.user.role-has-data` if any `RoleBoundData` SPI reports existing profile, documents, saved jobs, or business; ends active session with `401 auth.role-changed`).
  - `DELETE .../{id}` with required `{"reason": "...", "blockSeconds": 30..86400}` → `204`.
- **Transactional deletion & ban mechanics:**
  - `UserAdminService.delete` locks the user and publishes synchronous `AccountDeleted` inside one transaction. Ordered `@EventListener`s clear dependent rows (`trust` `@Order(0)` → `job` `@Order(1)` → `employer` `@Order(2)`, plus `seeker` and `credential`), while child tables (`saved_job`, `job_application*`, `profile_embedding`, `job_embedding`, `match_*`, `conversation`, `message`, `notification`, `business_review`) cascade via `ON DELETE CASCADE`. Physical files delete in `afterCommit()`.
  - One `USER_DELETED` audit row records role, reason, block duration, and an HMAC `emailKey` (without plaintext email; purged every 10 min after expiry). `EmailBlocks` canonicalizes Gmail dot/`+tag`/`googlemail.com` variants and blocks re-registration (`403 auth.email.blocked`) for the chosen window. `DeletionNoticeMailer` emails the reason and ban expiry asynchronously after commit.
  - **Rule for new tables:** Any table referencing `app_user` or `job` must either use `ON DELETE CASCADE` or add a synchronous `AccountDeleted` listener and a check in `AccountDeletionFlowTests`.

---

## 5. Feature specifications & APIs

### Module 1 · Profiles & verification

#### M1-1 · Private vocational and training certificates (`credential`, `V110`, `V111`, `V370`)
- **Flow:** Seeker uploads a photo or PDF (≤ 3 MB) with optional `Idempotency-Key` header → `202` (`PENDING`) → async `@ApplicationModuleListener` invokes Gemini (`gemini-3.5-flash-lite`, temperature 0.1, JSON structured output, 45 s timeout; 5-minute sweep recovers unfinished checks) → `CredentialVerifier` evaluates:
  - Holder name matches seeker profile (Bangla transliteration, prefix stripping, Jaro-Winkler ≥ 0.90).
  - Valid number format, not expired, trade mapped to a taxonomy occupation (`CERT:<code>`), field confidence ≥ 0.80, and certificate number not already verified on another account.
- **Outcomes:** `VERIFIED` (badge granted, file deleted), `NEEDS_REVIEW` (reasons explained; seeker can retake or admin decides in `/admin/documents`), `REJECTED` (admin note or out-of-scope `WRONG_TYPE`, file deleted), `EXPIRED` (daily 02:00 Dhaka job fires `CredentialExpiring` 30 days prior and expires the day after expiry).
- **Limits:** 10 uploads/retakes per 24 h per seeker (`kaaj.credentials.uploads-per-day`; idempotent retries excluded).
- **API:** Seeker `GET/POST /api/v1/seeker/documents`, `GET .../badges`, `POST .../{id}/retake`, `GET .../{id}/file`, `DELETE .../{id}`; Admin `GET /api/v1/admin/documents`, `.../counts`, `.../{id}`, `.../{id}/file`, `POST .../{id}/decision`.

#### M1-2 · Job seeker profile (`seeker`, `V120`)
- **Fields:** Required—full name, Bangladeshi mobile (`01XXXXXXXXX`), home area, main occupation (`Taxonomy` code). Optional—home map pin, languages, up to 4 other occupations, up to 15 skills, years of experience (0–60), up to 10 work history entries (month granularity, no future dates), education level/institution, preferred area, expected wage (`DAILY`/`MONTHLY`), job type (`FULL_TIME`/`PART_TIME`/`TEMPORARY`), shifts (`DAY`/`NIGHT`/`FLEXIBLE`), open-to-work toggle, and JPEG/PNG photo (client shrinks to ≤ 1024 px).
- **Completeness (0–100):** Main occupation 14, photo 10, skills 10, education 10, expected wage 10, name 8, phone 8, experience years 8, shifts 8, home area 6, preferred area 6, job type 2. Saving publishes `ProfileUpdated` for matching.
- **API:** `GET/PUT /api/v1/seeker/profile`, `POST/DELETE/GET /api/v1/seeker/profile/photo`.

#### M1-3 · Employer profile and verification (`employer`, `V130`, `V131`)
- **Fields:** Business name, type (`HOUSEHOLD`, `SME`, `COMPANY`, `AGENCY`, `NGO`), address, optional map pin, contact person, Bangladeshi mobile, optional contact email. Contact details never appear in `EmployerSummary` or public posts.
- **Status flow:** `UNVERIFIED` → `PENDING` (submitted) → `VERIFIED` (`trust_score` 0.8, badge shown, `EmployerVerified` releases waiting job drafts) or `REJECTED` (reason required, `EmployerRejected`). Changing business name resets `VERIFIED` → `PENDING`; saving/resubmitting moves `REJECTED` → `PENDING`.
- **API:** Employer `GET/PUT /api/v1/employer/profile`, `POST .../submit`; Admin `GET /api/v1/admin/employers`, `.../counts`, `.../{id}`, `POST .../{id}/verification` (`APPROVE`/`REJECT`, audit-logged).

---

### Module 2 · Search, jobs & applications

#### M2-1 · Job search, filters and saved jobs (`matching`, `V240`)
- **Search (`GET /api/v1/jobs`, public):** Queries live (`PUBLISHED`, unexpired) posts; 20/page with keyset cursors for `NEWEST`, `NEAREST` (remote last), and `WAGE` (highest monthly wage).
  - Keyword matching (`q`, up to 5 words ≥ 2 chars, filler words dropped): AND across words; each word matches Bangla/English title, area (NFC), fuzzy title `pg_trgm` `word_similarity` ≥ 0.5 (words ≥ 4 chars), or `Taxonomy.matchOccupations`.
  - Filters: `occupation`, `area` (≤ 120 chars, bilingual variants including numbered sectors), distance `radiusKm` (1–100 km via PostGIS `ST_DWithin` on stored generated `job.location` from `lat`/`lng` or signed-in seeker home pin; remote posts pass), `wageMin` + `wagePeriod` (daily × 26; `guaranteed=true` checks lower bound, otherwise upper bound), `type`, `shift` (`DAY`/`NIGHT` include `FLEXIBLE`).
  - Rate limit: 60 requests/min per account or guest IP (`kaaj.search.per-minute`).
- **Saved jobs (`SEEKER`):** `GET /api/v1/seeker/saved-jobs`, `GET .../ids`, `PUT/DELETE .../{jobId}` (max 200 per seeker; paused/closed jobs remain visible with `state` and `viewable`).

#### M2-2 · One-click apply and application tracking (`application`, `V250`, `V320`)
- **Rules:** Requires saved seeker profile (`409 application.profile.missing`) and open job (`409 application.job.closed`). Idempotent apply (`201` new, `200` existing); max 30/day per seeker (`kaaj.applications.per-day`, DB-counted).
- **Status flow:** `APPLIED` → `VIEWED` (auto-set when employer opens details) → `SHORTLISTED` → `INTERVIEWED` (requires `interview: {date, time, place}` in Dhaka time, not past, ≤ 60 days ahead) → `HIRED` or `NOT_SELECTED`. Employer moves forward only; `HIRED`/`NOT_SELECTED` are final. Seeker may withdraw (`WITHDRAWN`) before a final decision and reapply while open. Phone number is visible to the employer only on an opened non-withdrawn application.
- **API:** Seeker `GET/POST /api/v1/seeker/applications`, `.../counts`, `.../{id}`, `.../job/{jobId}`, `POST .../{id}/withdraw`; Employer `GET /api/v1/employer/jobs/{jobId}/applications`, `.../counts`, `GET /api/v1/employer/applications/{id}`, `.../counts-by-job`, `POST /api/v1/employer/applications/{id}/status`.

#### M2-3 · Post and manage jobs (`job`, `V230`, `V231`)
- **Rules:** Drafts require only a title in Bangla or English; publishing requires description, occupation category, wage range (`min ≤ max`), working hours (night shifts may cross midnight), area + map pin (unless remote), 1–1,000 openings, 0–50 yrs experience, ≤ 10 skills, ≤ 5 trade certificates. Optional `deadline` (today through +90 days from first publication; default expiry 30 days; hourly cron closes expired posts as `EXPIRED`).
- **Status flow:** `DRAFT` → `IN_REVIEW` (M3-6 screening via `JobSubmitted`) → `PUBLISHED` ⇄ `PAUSED` → `CLOSED` → `REPOST` (new draft). Unverified employers' submitted posts wait until `EmployerVerified`. Public `GET /api/v1/jobs/{id}` returns `OPEN`, `PAUSED`, or `CLOSED` for previously published jobs (omitting contact details) and `404` for drafts/held/blocked posts.
- **API:** Employer `GET/POST /api/v1/employer/jobs` (`Idempotency-Key` supported), `.../counts`, `GET/PUT/PATCH/DELETE .../{id}`, `PUT .../{id}/deadline`; Public `GET /api/v1/jobs/{id}`.

---

### Module 3 · AI features, communication & trust

#### M3-1 · AI job matching with reasons (`matching`, `V310`)
- **Embeddings:** Gemini `gemini-embedding-2` (1024-dim `halfvec`, HNSW cosine index on `profile_embedding`) generated from contact-free profile/post summaries (`EmbeddingText`) on `ProfileUpdated`, credential changes, and `JobPublished`, with a 5-min catch-up sweep (SHA-256 `text_hash` skips unchanged rows). Falls back to neutral similarity without a key.
- **Scoring:** Hard-filters live posts within seeker travel radius (default 10 km, configurable 1–100 km) or remote, not yet applied, and meeting required trade certificates (counts excluded jobs as `needDocuments`). Weighted score: **skills 30%**, **AI similarity 20%** (scaled 0.75–0.95), **distance 15%**, **wage 15%**, **experience 8%**, **shift 7%**, **employer trust 5%**, plus decaying +0.05 new-post boost (14 days), +0.05 verified-document boost, and max 3 posts per employer in top 10.
- **Explanations & notices:** Reason codes (`NEAR_HOME`, `SKILLS_MATCH`, etc.) render via i18n templates—never free-form AI prose. New posts scoring ≥ 0.7 notify up to 50 matching open-to-work seekers (max 3/day per seeker via `NewMatchesFound` / `match_notice`).
- **API:** `GET /api/v1/seeker/recommendations`, `PUT /api/v1/seeker/recommendations/radius`.

#### M3-2 · Ranked applicants for employers (`matching` + `application`, `V320`)
- Scores every applicant on the same formula with **no hard filters** so nobody is hidden (withdrawn applicants sort last with name only). Shows score bar, match reasons, and gap chips (`MISSING_DOCUMENT`, `MISSING_SKILL`, `LESS_EXPERIENCE`, `BEYOND_RADIUS`, `NO_HOME_AREA`, `WAGE_ABOVE_OFFER`, `SHIFT_MISMATCH`).
- **API:** `GET /api/v1/employer/jobs/{jobId}/applicants?sort=match|applied&status=&cursor=`, `GET /api/v1/employer/applications/{id}/match`.

#### M3-3 · AI voice profile (`seeker`)
- Records up to 90 s (≤ 3 MB 16 kHz mono WAV) with live browser speech transcription (Chrome/Edge) or typed input in Bangla/English. `VoiceFacts` parses Bangla/Banglish/English rules; with `GEMINI_API_KEY`, Gemini also listens to the WAV (40 s timeout) and Java validates every extracted field (`VoiceDraft`) before merging. Recordings are never stored.
- **Limits:** `kaaj.voice.per-day` (default 10) for AI/single-note readings; review screen requires confirmation before populating `/seeker/profile/edit`.
- **API:** `GET /api/v1/seeker/voice-profile/settings`, `POST /api/v1/seeker/voice-profile` (multipart: `audio`, `transcript`, `language`, optional `question`).

#### M3-4 · Messages and notifications (`messaging`, `V340`)
- **Chat:** One conversation per shortlisted application (`SHORTLISTED`, `INTERVIEWED`, `HIRED`; read-only after `NOT_SELECTED` or `WITHDRAWN`). `ScamPatterns.removeContacts` masks phones (Bangla & Latin digits), emails, and WhatsApp/IMO handles before persistence. Max 1,000 chars/message, 20 messages/min/person.
- **Notifications & live updates:** Event-driven (`@ApplicationModuleListener`) for messages, applications, withdrawals, decisions, `NewMatchesFound`, `JobRemovedAsScam`, `CredentialExpiring`, `EmployerVerified`, `EmployerRejected`. Real-time refresh signals stream over Server-Sent Events (`GET /api/v1/events`, 25 s keep-alive, max 5 tabs/user, plus 30 s client poll). Read notifications clean up nightly after 90 days (03:30 Dhaka).
- **API:** `/api/v1/conversations` (`GET`, `POST`, `/{id}`, `/{id}/messages`, `/{id}/read`), `/api/v1/notifications` (`GET`, `/unread-count`, `/{id}/read`, `/read-all`), `GET /api/v1/events`.

#### M3-5 · AI job-post assistant (`job`)
- `POST /api/v1/employer/jobs/drafts` (`text` 3–500 chars) strips contacts, extracts employer-stated numbers via `SentenceFacts` (which always override AI numbers), calls Gemini (9 s timeout → `DraftTemplate` fallback), runs `JobRuleChecks`, and returns bilingual titles/descriptions, category, skills, up to 8 follow-up questions, and findings (`blocked: true` on `BLOCK` hits). Works on new posts and saved drafts; 20 drafts/day/employer with 200-entry in-memory sentence cache.

#### M3-6 · Scam screening and moderation (`trust`, `V360`, `V361`, `V362`)
- **Screening (`kaaj.jobs.auto-publish=false`):** Rules (`shared/ScamPatterns` + `JobRuleChecks`) immediately block (`SCREENING_BLOCKED`), hold (`SCREENING_REVIEW`), or forward clean posts to async `GeminiScamReviewer` (30 s timeout, 5-min sweep; AI advises high-risk posts to admin review, never auto-blocks; `when-ai-fails=REVIEW`). Live edits re-run rule checks.
- **Reports (`POST /api/v1/reports`):** Signed-in users report live/paused jobs (`ASKED_FOR_MONEY`, `FAKE_JOB`, `HARASSMENT`, `OTHER`; 3 reports auto-hold post as `REPORTED`) or the other party's chat messages (`subjectType: "MESSAGE"` via `MessageModeration` SPI; case shows 5 preceding messages). Limit: 10 reports/24 h.
- **Moderation (`/admin/cases`):** `GET /api/v1/admin/cases`, `.../counts`, `.../{id}`, `POST .../{id}/decision` (`REMOVE_POST`, `SUSPEND_EMPLOYER`, `REMOVE_MESSAGE`, `SUSPEND_SENDER`, `DISMISS`; note 3–500 chars required; audit-logged; `REMOVE_POST` emits `JobRemovedAsScam`). Employer sees screening status via `GET /api/v1/employer/jobs/{id}/screening` without reporter identities.

---

### AI assistants & business reviews

#### Conversational job search (`matching`, M2-1 extension)
- `POST /api/v1/jobs/interpret` (1–500 chars + optional `useAi` for seekers; `GET .../settings`) returns a single filter edit plus clarification flags (area, pay period, map pin, or choice after shift/job-type exclusion). Guests use local rules; opted-in seekers may send contact-masked text to Gemini (8 s timeout, semaphore-capped, local fallback). Separates schedules/hours from pay and preserves confirmed filters in URL params across turns.

#### Guided interactive voice profile (`seeker`, M3-3 extension)
- Extends `POST /api/v1/seeker/voice-profile` with an optional `question` field ID. Builds a temporary draft from the saved profile, reads questions aloud via browser `speechSynthesis`, skips filled/declined items, keeps missing experience distinct from an explicit `0` (“No experience”), omits audio if the worker edits the transcript, and requires explicit checkboxes for phone, pay, and replacements before opening the editor. Allows up to 50 guided text turns/day per seeker after the 10-call AI allowance.

#### Private job offer checks (`trust`, M3-6 extension)
- At `/seeker/offer-check`, seekers paste text or select a JPG/PNG (≤ 4 MB, ≤ 16 MP), mask private details locally, run bundled in-browser Tesseract.js OCR (Bangla + English—images stay on device), edit the transcript, and submit via `POST /api/v1/seeker/offer-check` (≤ 3,000 chars, optional `answer`: `I_PAY` / `COMPANY_PAYS` / `UNSURE`, optional `useAi`; `GET .../settings`; 30 req/hr/account).
- Combines local rules with optional Gemini review (`KAAJ_OFFER_AI_ENABLED=true`, 12 s timeout, contacts redacted) and `OfferExamples` (`pg_trgm` `word_similarity` ≥ 0.62 against 13 fictional templates; similarity does not alter risk). Returns `HIGH`, `MEDIUM`, `LOW`, or `UNCLEAR` with grounded quotes and an optional payment follow-up. Checks are never stored, added to examples, or reported.

#### Public business profiles & verified-hire reviews (`review`, `V380`)
- `/businesses/:id` displays verification status, join date, up to 3 open jobs, and anonymous worker ratings for active employers that are verified or have published jobs.
- Public `GET /api/v1/businesses/{id}/reviews?page=0` (10/page, count, average, eligibility) and `GET /api/v1/reviews/latest` (up to 6; browser-only labelled examples shown when empty).
- Seeker `PUT/DELETE /api/v1/seeker/businesses/{id}/review` (`204`): server verifies a `HIRED` application with that employer, enforces 1–5 stars, 10–600 char comment, and one review per `(employer_id, seeker_id)`.

---

## 6. Local setup, deployment & testing

### Local development

- **One-command launcher:** `.\start.cmd` (Windows) or `sh start.sh` (macOS/Linux). Checks/installs Node 24+, JDK 25+, and Docker, repairs damaged caches, starts PostgreSQL 18 (`5433`), Spring Boot `dev` (`8080`/`8081`), and Vite (`5173`), preserving an existing `.env`.
- **Manual run:** Copy [.env.example](.env.example) to `.env`, set `DB_PASSWORD` and `KAAJ_CODE_SECRET` (16+ chars), start `docker compose up -d db`, then run `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"` and `cd web && npm ci && npm run dev`.
- **Single packaged jar:** `.\mvnw.cmd -Pweb -DskipTests package` bundles `web/dist` into `static/` served by `WebAppConfig` (`Cache-Control: no-cache` on SPA routes).
- **Sample data (`dev` profile):** `node scripts/generate-jobs.mjs` submits 20 distinct bilingual jobs for a local employer account.
- **Email & Google sign-in helpers (Windows):** `.\configure-gmail.ps1` and `.\configure-google.ps1` write credentials into the git-ignored `.env`.

### Render deployment (`prod` profile)

- **Files:** [Dockerfile](Dockerfile), [.dockerignore](.dockerignore), [render.yaml](render.yaml), [application-prod.yml](src/main/resources/application-prod.yml).
- **How `prod` behaves:**
  - `DatabaseUrlInitializer` translates Render's `DATABASE_URL` (`postgresql://...`) into JDBC properties with `sslmode=require`.
  - Binds `${PORT:8080}`, enables `server.forward-headers-strategy: framework` and `cookie.secure: true`, disables Docker Compose and Swagger/OpenAPI, exposes `GET /api/v1/health` (`SELECT 1`), trims Hikari pool size to 5, caps image decoding at 16 MP, and configures JVM `SerialGC` + `MaxRAMPercentage=60.0` for Render Free's 512 MB RAM.
  - Persists uploads in PostgreSQL `stored_file` (`KAAJ_FILES_STORE=database`) and sends verification/deletion emails over HTTPS via **Brevo** or **Resend** (`KAAJ_MAIL_PROVIDER=auto`), working around Render Free's ephemeral disk and blocked SMTP ports 465/587.
- **Required Render env vars:** `KAAJ_ADMIN_EMAIL`, `KAAJ_ADMIN_PASSWORD`, `KAAJ_MAIL_FROM` + `BREVO_API_KEY` (disable Brevo IP blocking under **Security → Authorized IPs**) or `RESEND_API_KEY` (or `KAAJ_MAIL_LOG_ONLY=true` for log-only testing), plus optional `GEMINI_API_KEY`, `GOOGLE_CLIENT_ID`, and `GOOGLE_CLIENT_SECRET` (register `https://<service>.onrender.com/login/oauth2/code/google` in Google Cloud Console).

### Running tests

- **Backend (requires Docker for Testcontainers):** `.\mvnw.cmd test "-Dai-eval=false" "-Dspring.ai.google.genai.api-key="`
- **Opt-in live Gemini evaluations (uses quota, fictional samples):** `.\mvnw.cmd test "-Dtest=*EvalTests" "-Dai-eval=true"`
- **Frontend (`web/`):** `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`
- **Launcher & generator:** `node --test scripts/jobs/generate.test.mjs scripts/jobs/startup.test.mjs`
- **Playwright E2E:** See [web/e2e/README.md](web/e2e/README.md) (runs packaged jar against disposable `kaaj_e2e` database with Gemini off).

---

## 7. Verification & benchmarks

### Core automated verification (19 December 2026)

| Suite | Result | Notes |
| --- | --- | --- |
| Backend (Maven + Testcontainers) | **358 passed** | Unit, PostgreSQL 18 integration, `ModularityTests`, `MvcLayersTest` |
| Frontend (Vitest) | **304 passed** | Across 57 files (`lint`, `typecheck`, `build`, and `npm audit` clean) |
| Launcher & generator (Node) | **18 passed** | Setup, repair, rollback, and 20-job batch generation |
| Browser E2E (Playwright / Edge) | **13/13 passed** | Account access, mobile/conversational search, guided voice, apply, ranking, certificates, chat, moderation, local OCR |
| Offer checker benchmarks | **47/50** frozen validation (0/50 false alarms) | 49/50 after rule fixes on known sets; 20/20 closest-example retrieval |
| Live Gemini evaluations | **7/7 passed** (0 skipped) | 30/30 certificates, 8/8 top-1 matching, 10/10 voice transcripts (63/63 facts) + 3 guided replies, 15/15 drafts (93/93 facts, 0 invented wages), 12/12 outside offers, 24/24 screening posts (12/12 scams, 0/12 false holds) |
| Search & feed latency (1,000 jobs) | **42 ms** search p95 · **193 ms** feed p95 | Target: < 500 ms (local PostgreSQL 18, excluding live AI latency) |

### Render hosting & hardening verification (21 December 2026)

- **14 additional backend tests passed:** `DatabaseUrlInitializerTest` (5), `MailDeliveryTest` (5, Resend/Brevo/SMTP), `LoginLimitTest` (2), and `DatabaseFileStoreTests` (2, booted under `@ActiveProfiles("prod")` on PostgreSQL 18.7, verifying all 19 Flyway migrations through `V390`, `DatabaseFileStore`, `GET /api/v1/health` = `200 UP`, and `/v3/api-docs` = `404`), alongside full regression runs of `ModularityTests`, `GmailRegistrationTests`, `AccountDeletionNoticeTests`, `AccountDeletionFlowTests`, `AdminUserActionsFlowTests`, and `CredentialFlowTests`.

---

## 8. Design & scaling notes

- **Module decoupling:** Matching reads `CredentialBadges` directly to avoid duplicating documents on `seeker_profile` or creating a module cycle. Keep `Taxonomy.matchOccupations` if replacing `StaticTaxonomy` so spelling variants remain searchable.
- **Model upgrades:** Changing `kaaj.matching.embedding-model` automatically triggers background re-embedding in batches of up to 10 × 50 texts every 5 minutes.
- **Scaling past one instance:** In-memory state—Tomcat sessions, `LiveEvents` SSE emitters, `UserStatusCache`, `FeedCache`, draft cache, and rate limiters (`LoginLimit`, `SearchLimit`, `UploadLimit`, `VoiceProfileService`, `OfferCheckService`, chat rate limit)—works cleanly on a single server (and Render Free). Horizontal scaling requires Spring Session JDBC/Redis, shared Redis rate limits, and Redis pub/sub or PostgreSQL `LISTEN`/`NOTIFY` for SSE fan-out, plus swapping `FileStore` to S3/R2 when upload volume outgrows PostgreSQL `stored_file`.

---

## 9. Demo walkthrough

One end-to-end story through all 12 core features (~15 minutes), plus optional demos for the three AI assistants and verified-hire business reviews. Cast (fictional): **Karim** (transport employer needing a pickup driver), **Rahim** (nearby pickup driver), **Jamal** (cook in Sylhet, poor fit), and an **Admin**.

### Preparation

1. Start Kaaj locally (`.\start.cmd` or `sh start.sh`) or open the live Render deployment (`https://kaaj-rz0l.onrender.com`).
2. For live AI features, set `GEMINI_API_KEY` privately and restart the backend; use fictional data throughout.
3. Open separate browser sessions for Karim, Rahim, Jamal, and Admin (Chrome or Edge for Rahim's microphone test):
   - **Karim:** employer account.
   - **Rahim:** fresh test email for sign-up; have [Rahim's fictional private training certificate](demo/rahim-training-certificate.pdf) ready and use **Rahim Uddin** as his profile name.
   - **Jamal:** cook profile in Sylhet (no applications yet).
   - **Admin:** existing admin account + one spare empty account for testing role switching.
4. In local log-only mode, read 6-digit verification codes from `target/generator-backend.log` under `[DEV EMAIL]`; with Brevo/Resend/Gmail enabled, check the inbox.

### Core 10-step story

1. **Sign-up and Bangla first (Module 1):** Rahim opens Kaaj in Bangla, toggles English and back, shows **How Kaaj works** (worker vs employer) and **Latest jobs** type filter, registers as a job seeker, and confirms with the 6-digit code.
2. **Profile by voice (M3-3, M1-2):** Rahim opens **My profile → Fill by voice** and speaks: *"Amar nam Rahim Uddin. Ami 5 bochor pickup chalai. Tongi te thaki. Mashe 18 hajar taka chai, diner shift."* Show that extracted fields are editable suggestions; pin home on the map, add **Light vehicle driving**, and save.
3. **Private training certificate (M1-1):** Rahim uploads [demo/rahim-training-certificate.pdf](demo/rahim-training-certificate.pdf) as **Private training certificate**. Show the extracted holder, course, number, and verified badge (or approve it in **Documents to review** as Admin if AI is off).
4. **Verified business (M1-3):** Karim saves business & contact details on **Business profile** and clicks **Submit profile for review**. Admin approves **Karim Transport** in **Employer verification**; Karim's page shows **Verified**.
5. **One-sentence bilingual post & scam screening (M3-5, M2-3, M3-6):** Karim opens **My jobs → Post a job**, enters *"Need 2 pickup drivers in Tongi, Tk 16,000-20,000 a month, 8am to 4pm"*, reviews the bilingual draft and follow-up questions, sets the map pin, and submits—screening publishes it. Next, submit a scam post (*"Registration fee Tk 2,000 before joining"*) to show it is immediately **blocked** and queued for Admin.
6. **Search, matching & apply (M2-1, M3-1, M2-2):** Show public `/jobs` filters and map in a guest window. In Rahim's session, open **Jobs for you** (show match reasons and adjust travel radius). Have **Jamal apply first**, then **Rahim** clicks **Apply with my Kaaj profile** and checks **My applications**.
7. **Ranked applicants (M3-2):** Karim opens **My jobs → Applicants**: Rahim ranks #1 above Jamal despite applying second (showing match score, strengths, and certificate vs Jamal's gap chips). Switch to **Applied first** to compare, then **Shortlist** Rahim.
8. **Live notifications & contact-masked chat (M3-4):** Rahim's notification bell updates live without reload and opens the chat. Karim sends *"Call me on 01712-999888"* (masked automatically), then sends *"Pay a registration fee of Tk 500 before you start"*.
9. **Moderation & account actions (M3-6):** Rahim clicks **Report** on the fee request. Admin opens **Moderation** (`/admin/cases`), reviews the message with surrounding context (and separately shows the blocked scam post case), and chooses **Remove the message** (both participants see the removal notice). In **Users** (`/admin/users`), switch the spare account's role, suspend Karim (his session ends and live posts go offline), then reactivate him (posts return as `PAUSED`).
10. **Closed post visibility:** Karim closes the post; Rahim opens it from **My applications** or **Saved jobs** and sees the closed notice with applying disabled.

### Optional assistant & review demos

#### Build a profile one question at a time
With a blank seeker profile, open **Fill by voice → Guide me step by step** (`/seeker/profile/voice`), choose Bangla, test **Read aloud** and typing after denying mic access, and answer with Rahim's three lines (see [README.md](README.md#2-guided-voice-profile)). Verify six years, day shift, Mirpur preferred area, untouched home field, and Tk 20,000–25,000 monthly pay on **Review answers**; leave without saving to confirm the saved profile stays unchanged.

#### Change only the distance (conversational search)
On **Find jobs → Describe the job you want**, send *"Mirpur e diner shift e driver er kaj chai. Mashe kom pokkhe 20 hajar taka."* (verifying a Tk 16,000–22,000 listing is excluded). Follow up with *"৫ কিলোমিটারের মধ্যে দেখাও।"*, pin a spot in Mirpur, then send *"3 km"* and verify all other filters stay intact. Send *"বেতন বাদ দিন"* to clear only pay.

#### Check an outside job offer
Open **Check a job offer** (`/seeker/offer-check`) with Gemini off and paste or screenshot:
> মিরপুরে প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।

1. Click **Check offer** → shows **More information needed** asking who pays.
2. Choose **Yes, I have to pay first** → switches to **High risk**, quoting screenshot text and the worker's answer separately.
3. Choose **Edit offer → Check offer → No, the employer covers it** → payment warning clears while **Check carefully** stays for the same-day deadline.

#### Review a business after a hire
1. In **Applicants**, Karim selects **Hire** on Rahim's application.
2. Rahim opens **My applications → Hired → Review this business**, selects 4 stars, writes *"The shift matched the advertised hours."*, and publishes.
3. Open the business profile signed out to confirm the rating and comment show anonymously alongside the separate admin verification badge.

### Demo troubleshooting

- **Gemini is slow or unavailable:** Show the template draft, rule-based matching, or admin document review—every fallback works without an API key.
- **No sign-up code:** Check `target/generator-backend.log`, Render logs (if `KAAJ_MAIL_LOG_ONLY=true`), or Brevo/Gmail inbox; **Send a new code** unlocks after 60 seconds.
- **Ranking looks off:** Confirm Rahim's home map pin, skills, expected wage, and shift are saved on his profile.
- **Benchmarks to cite at the end:** See [Section 7 · Verification & benchmarks](#7-verification--benchmarks).
