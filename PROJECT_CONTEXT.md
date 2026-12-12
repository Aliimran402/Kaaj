# Kaaj – The Job: project context and progress

Kaaj is a Bangla-first web app that connects job seekers in Bangladesh, mainly blue-collar workers, with verified
employers and jobs nearby. CSE471, Group 08: Member-1 Md. Imran Ali, Member-2 Shafin Ahmed, Member-3 Ahsan Habib.

This file shows where the project stands on **6 December 2026**, plus admin account deletion, added on 8 December
2026: what is built, what is still to do, and what each pending feature can build on. How each built feature works in detail (rules, API, tests) is in
[requirement.md](requirement.md), together with the setup and the coding rules.

Feature IDs follow this repository, as the pull requests and Flyway versions do: MX-Y is module X, feature Y, and its
migrations are VXY0–VXY9. Two other documents number things differently:
- The original spec (the project context file) has Member-3's features the other way round: there, M1-3 is post and
  manage jobs and M2-3 is employer verification.
- The submitted CSE471 functional requirements document counts sign-up and login as Member-1's Module 1 feature instead
  of skill certification, and lists applicant review in Module 2.

## At a glance

| ID | Feature | Member | Status |
|---|---|---|---|
| – | Shared setup: sign-up, login, roles, file storage, admin account deletion | All | Merged (PR #1); account deletion on branch `feat/employer-user-delete`, not merged yet; suspend and role change pending |
| M1-1 | Skill certification and document verification | Member-1: Imran | Merged (PR #4) |
| M1-2 | Job seeker profile | Member-2: Shafin | Merged (PR #3) |
| M1-3 | Employer profile and verification | Member-3: Ahsan | Merged (PR #2) |
| M2-1 | Job search and filters | Member-1: Imran | Built on branch `feat/m2-1-job-search`, not committed yet |
| M2-2 | One-click apply and application tracking | Member-2: Shafin | Pending |
| M2-3 | Post and manage jobs | Member-3: Ahsan | Merged (PR #5) |
| M3-1 | AI job matching with reasons | Member-1: Imran | Pending |
| M3-2 | Ranked applicants for employers | Member-1: Imran | Pending |
| M3-3 | AI voice profile | Member-2: Shafin | Pending |
| M3-4 | Messages and notifications | Member-2: Shafin | Pending |
| M3-5 | AI job-post assistant | Member-3: Ahsan | Pending |
| M3-6 | Scam screening and moderation | Member-3: Ahsan | Pending |

**4 of 12 features are merged, 1 is built but not committed yet (M2-1), and 7 are pending** ("pending" means not in
this repository yet). Module 1 is complete; in Module 2, M2-3 is merged, M2-1 is built and M2-2 is still to do.

## What the code looks like now

- **Backend:** Spring Boot 4.1 (Java 25) with Spring Modulith. Modules under `app.kaaj`: `identity` (accounts),
  `shared` (file storage, occupation and skill lists, errors, paging), `seeker` (M1-2), `credential` (M1-1),
  `employer` (M1-3), `job` (M2-3) and `matching` (M2-1's search and saved jobs; M3-1 and M3-2 go here too). Other
  modules use only a module's top-level package; `ModularityTests` checks this. When an admin deletes an account,
  each module removes its own rows by listening to `identity.AccountDeleted` (see
  [Admin account deletion](#admin-account-deletion)).
- **Database:** PostgreSQL 18 with PostGIS, pg_trgm and pgvector, in Docker (`compose.yaml`, port 5433). Flyway
  migrations: `V1__core`, `V110__seeker_document`, `V120__seeker_profile`, `V130__employer`, `V230__job`,
  `V231__job_deadline` and `V240__saved_job_and_search` (M2-1: a PostGIS point on `job`, and `saved_job`).
- **Web:** `web/`, with React 19, TypeScript, Vite, Tailwind, TanStack Query and i18next (Bangla by default, and English).
  Each feature is a folder under `web/src/features/`.
- **AI so far:** Gemini, through Spring AI, reads job seekers' documents in M1-1. Nothing else calls an AI service yet.
- **Pages:**
  - sign-up, login and the email code;
  - `/seeker/profile` and its edit page, and `/seeker/documents`;
  - `/employer/profile`, and `/employer/jobs` (list, new post, a post, edit);
  - `/admin/verification` (employers), `/admin/documents` (job seekers' documents) and `/admin/users` (delete job
    seekers and employers);
  - job search `/jobs` and the public job page `/jobs/:id` (open to everyone), and `/seeker/saved-jobs`.

## Shared setup

**All members · Merged (PR #1), with parts added by M1-2 and M1-3**

Done:
- Sign-up with an email and password confirmed by a 6-digit code sent by email (Bangla digits work, resend after 60 s),
  or with Google.
- Login and logout, with a session cookie and CSRF protection. Roles: SEEKER, EMPLOYER and ADMIN; the first admin comes
  from `.env`.
- Layout with the বাংলা/English switch, the account menu, pages limited by role, and a notice when the server can't be
  reached.
- File storage (`FileStore`, added with M1-3): every upload is checked by its real type, images are re-encoded, and files
  stay private on the server's disk.
- Occupation and skill lists (`Taxonomy`, added with M1-2): 37 occupations and 50 skills, searchable in Bangla, Banglish
  and English. M2-1 adds matching for misspelt words ("draiver", "plambar") for job search.

Pending:
- **The rest of admin user management:** suspend or reactivate an account from `/admin/users`, and change a user's
  role, with an audit entry. Deleting job seekers and employers is built (next section). Suspending and reactivating
  exist in `UserAdminService` behind `identity.UserAdmin`, which M3-6 uses to suspend an employer from the case queue,
  but the users page has no button for them yet.
- Google sign-in needs a client ID and secret in `.env` on each machine.
- **Deployment:** build `web/` into the Spring Boot jar and serve it from there.
- **Events:** keep them in the database (an `event_publication` table), so none is lost if the app stops.
- End-to-end browser tests (Playwright) for sign-up and sign-in.

### Admin account deletion

**Member-3 (Ahsan) · Committed on branch `feat/employer-user-delete` (66e06be), not merged yet**

Done:
- **Page `/admin/users`** (admins only, "Users" in the menu):
  - tabs for job seekers and employers, with counts, a search by email, and 20 accounts at a time;
  - each row shows the email, the join date, the sign-in methods (Google, password) and whether the email is confirmed;
  - **Delete** first shows what will be removed. Nothing is deleted until the admin writes a reason (required, at
    least 10 characters; ready-made reasons for each account type fill the field, which stays editable), chooses how
    long the email is blocked (30 seconds to 1 day; ready-made 30 seconds, 1 hour, 1 day, or a number of seconds,
    minutes or hours; 1 day to start with) and confirms.
- **API** (admins only):
  - `GET /api/v1/admin/users?role=SEEKER|EMPLOYER&q=&cursor=&size=20`: newest first, keyset paging, at most 50 a page;
  - `GET /api/v1/admin/users/counts`: `{ "SEEKER": n, "EMPLOYER": n }`;
  - `DELETE /api/v1/admin/users/{id}` with the body `{"reason": "...", "blockSeconds": 3600}`: 204. The reason is
    required, trimmed and 10–500 characters: 400 `admin.user.reason-required`, `admin.user.reason-too-short` or
    `admin.user.reason-too-long` otherwise. `blockSeconds` is required, 30–86400: 400 `admin.user.block-required` or
    `admin.user.block-range`. Nothing is deleted after a 400. An admin account answers 403 `admin.user.protected`; an
    unknown id answers 404 `admin.user.not-found`.
- **The person is emailed** the reason and how long their email is blocked (`DeletionNoticeMailer`,
  `mail/account-deleted.html`, Bangla and English like the code email). It is sent after the deletion commits, on
  another thread: a mail problem never undoes the deletion, and a rolled-back deletion sends nothing. In dev with
  `KAAJ_DEV_MAIL_LOG_ONLY` (the default) the notice, reason included, is written to the log instead, like the codes.
- **The email is blocked** from making a new account until the chosen time ends (`EmailBlocks`). Email sign-up answers
  403 `auth.email.blocked`: "You have been banned by an admin. Try again after 12 minutes." (in Bangla too; the time
  left is in seconds under a minute, otherwise in minutes rounded up, with hours from 60 minutes). The sign-up page
  shows it as a warning. Google sign-up redirects to `/login?error=auth.email.blocked&wait=<seconds>`, and the login
  page shows the same warning (`features/auth/banWait.ts` words the time). Gmail spellings of one mailbox count as one
  (dots and "+anything" in the name, googlemail.com).
  - Stored in the deletion's own `USER_DELETED` audit row (`details.blockSeconds`, `details.blockedUntil` and
    `details.emailKey`, an HMAC of the email with `KAAJ_CODE_SECRET`), so there is no new table: a shared-range
    migration (V2) would be out of order on every existing database. Every 10 minutes a sweep removes `emailKey` from
    blocks that have ended.
- **What is deleted**, in one transaction (if any step fails, nothing is deleted):
  - **Employer:** the account, the business profile and its licence file, every job post (reposts too), and every
    application to those posts and saved copy of them.
  - **Job seeker:** the account, the profile and photo, the documents and their files, applications, saved jobs and
    email codes.
  - Audit rows about the deleted business profile and documents. One new `USER_DELETED` row records the admin, the
    account's role and the admin's reason (`details->>'reason'`), not the email. The reason is not written to the
    application log, since an admin's free text may name people.
  - Other people's data stays: deleting a job seeker leaves the posts they applied to.
- A person whose account is deleted while signed in is signed out: their next request gets 401
  (`DeletedAccountFilter`, after `SecurityContextHolderFilter`).
- Tests: `AccountDeletionFlowTests` (6, one of them for the moderation cases and reports) and
  `identity/internal/AccountDeletionNoticeTests` (5: the email, the block with email and Google sign-up, a mail
  failure, Gmail spellings), both against the real database;
  `AdminUsersPage.test.tsx` (11), `banWait.test.ts` (3), and new ban warnings in `LoginPage.test.tsx` and
  `RegisterPage.test.tsx`.

How it works, and **what every new module must do**:
- `UserAdminService.delete` locks the account and publishes `AccountDeleted(userId, role, deletedBy, at)`, a public
  type of the `identity` module. Each module deletes its own rows in a plain synchronous `@EventListener`, not an
  `@ApplicationModuleListener` (that one runs after the commit), so the whole deletion is one transaction. Then the
  email codes and the `app_user` row go.
- **Listeners today:**
  - `trust`, `@Order(0)`: the moderation cases (M3-6) about the employer's posts, open or decided, found before the
    posts go (a case about a missing post could never be decided); and for any account, the reports it sent, taken
    out of their cases' report counts;
  - `job`, `@Order(1)`: the employer's posts;
  - `employer`, `@Order(2)`: the business profile, after the posts that point to it;
  - `seeker`: the profile;
  - `credential`: the documents.
- Rows that reference `app_user` or `job` with `ON DELETE CASCADE` need no listener. `saved_job`, `job_application`
  and `job_application_step` go this way.
- Delete files only after the commit (a `TransactionSynchronization`, as `credential/internal/FileCleanup` does), so
  a rollback never leaves a row without its file.
- **A new table that keeps anything of a user or a job** must reference `app_user` or `job` with
  `ON DELETE CASCADE`, or its module must add an `AccountDeleted` listener. Otherwise the foreign key stops the deletion
  and the admin sees an error. This applies, for example, to M3-1 match data, M3-3 voice notes and audio, M3-4 messages
  and notifications, and M3-6 reports.
- A listener whose rows other modules' rows point to needs a later `@Order`, as `employer` has after `job`.
- `audit_log.actor_id` references `app_user` without a cascade. Today only admins are recorded as actors. A feature
  that records a job seeker or an employer as the actor (M3-6 reports, for example) must remove those rows in its
  listener.
- Add a check for the new rows to `AccountDeletionFlowTests`.

Not built:
- Job seekers and employers can't delete their own account. That would publish the same event.
- No undo: deletion is final.
- No page shows the audit log yet, so a deletion's reason is only in the database (`audit_log`, action `USER_DELETED`)
  and in the email to the person.
- An admin can't end a block early. The notice is lost if the app stops before sending it (events are kept in memory).
- The sign-up error tells anyone who tries that email that an admin deleted its account in the last day; the person
  themselves already knows from the email.

## Module 1: Profiles and verification (complete)

### M1-1 Skill certification and document verification

**Member-1 (Imran) · Merged (PR #4)**

Done:
- Job seekers add a driving licence, or a vocational or training certificate, as a photo or PDF.
- Gemini reads the name, the number, the licence classes or trade, and the dates.
- Java rules then decide:
  - the name matches the profile (Bangla and English spellings count);
  - the document hasn't expired;
  - the number has the right format;
  - the same number isn't verified on another account.
- **Results:**
  - VERIFIED: the person gets the badge, and the photo is deleted;
  - NEEDS_REVIEW: the person retakes the photo, or an admin decides in `/admin/documents`;
  - EXPIRED.
- "Verified" licence and skill badges show on the profile. A daily job removes a badge when its document expires, and
  raises a reminder event 30 days before.
- Shared `DocumentCode` ("DRIVING_PRO_LIGHT", "CERT:welder") with `satisfies()`, which job posts (M2-3) and matching
  (M3-1) use.

Pending:
- Try it with a real Gemini key and made-up sample documents. So far only a stand-in for Gemini has been tested.
- The spec's evaluation set: 30 sample documents and an `ai-eval` test.
- Confirm the BRTA licence number format and the licence class rule.
- The expiry reminder reaches the person only once notifications (M3-4) exist.

### M1-2 Job seeker profile

**Member-2 (Shafin) · Merged (PR #3)**

Done:
- **Profile fields:**
  - name, phone and photo;
  - home area and map pin;
  - main and other occupations, skills, years of experience and work history;
  - education, preferred area and expected wage (per day or month);
  - job type, shifts, and "open to work".
- A completeness meter (0–100) shows what is missing, biggest gain first.
- Pages `/seeker/profile` and `/seeker/profile/edit`. The verified badges from M1-1 show on the profile.

Changed by M2-1 (Imran, on its branch, not merged yet): additions only, and the profile pages work as before.
- `WagePeriod.monthly()`;
- spelling-tolerant `Taxonomy.matchOccupations` in `StaticTaxonomy`;
- `useSeekerProfile({ enabled })`.

Pending:
- The spec also has a travel radius for the work area, and a `ProfileUpdated` event that refreshes matching. Neither is
  built, and matching (M3-1) needs one of them.
- The phone number is hidden. Employers may see it only after the person applies to them, which M2-2 has to enforce.

### M1-3 Employer profile and verification

**Member-3 (Ahsan) · Merged (PR #2)**

Done:
- Business profile: name, type (household, small business, company, agency, NGO), address and map pin, contact person
  and phone.
- Upload a trade licence or national ID (PDF, JPG or PNG, up to 3 MB). Only admins can open it.
- **Status flow:** UNVERIFIED → PENDING → VERIFIED or REJECTED.
  - Admins decide in `/admin/verification`, and every decision goes to the audit log.
  - A rejection has a reason that the employer sees.
- A "Verified" badge on the business and on its job posts. The contact details never appear on posts.
- The `EmployerVerified` event, which M2-3 now uses to publish posts that were waiting for verification.

Pending: nothing for this feature. `EmployerRejected` has no listener yet; M3-4 could use it to tell the employer.

## Module 2: Job posts, search and applications

### M2-1 Job search and filters

**Member-1 (Imran) · Built on branch `feat/m2-1-job-search`, not committed yet**

Done:
- **Search** (`GET /api/v1/jobs`, open to everyone; only live posts; 20 a page):
  - Words in Bangla, Banglish or English. Every word must be in a title or the area name, be spelled nearly like a
    title word (`pg_trgm`), or name the post's occupation: "driver", "draiver" and "ড্রাইভার" find the same posts.
  - **Filters:** category, distance up to 100 km (PostGIS `ST_DWithin`) from a place on the map or the job seeker's
    home pin, lowest pay per day or month (compared as monthly amounts), job type and shift.
  - **Sort:** newest, nearest or highest wage, with keyset paging for each order.
  - 60 searches a minute per person (or per network address for guests).
- **Saved jobs** for job seekers: save or remove with one tap, at most 200. Closed and paused posts stay in the list,
  marked.
- **Pages:**
  - `/jobs`: the search box, a filter sheet that slides up on phones, sort, the number of results, infinite scroll,
    and suggestions when nothing is found. The search lives in the URL, so it can be shared and the back button works.
  - `/seeker/saved-jobs`.
  - On `/jobs/:id`: save, and the distance from the job seeker's home area.
- New module `matching`; migration V240 (V240 rather than V21x, because it changes M2-3's `job` table).
- 1,000 posts: p95 12–13 ms per search (target 500 ms).
- **Changes in teammates' code:** small additions that search needs. Their pages work as before and their tests pass.
  The changes are kept on purpose.
  - **Shafin's M1-2:**
    - `WagePeriod.monthly()`, which turns a day's wage into a monthly amount;
    - spelling-tolerant `Taxonomy.matchOccupations` in `StaticTaxonomy`;
    - `useSeekerProfile({ enabled })`.
  - **Ahsan's M2-3:**
    - `Job.monthly()` uses `WagePeriod.monthly()`;
    - the public job page got the save button, the distance from home, and marked places for the Apply (M2-2) and
      Report (M3-6) buttons.
- Nothing of M2-2 is built. Only a comment on the job page marks where Shafin's `ApplyButton` goes.

Pending:
- Commit, open the pull request (listing the changes in Shafin's and Ahsan's code), and merge.
- The spec wants `/jobs/{id}` to show a "closed" state instead of 404, so saved links still make sense. That endpoint
  is M2-3's (Ahsan); until then, saved jobs mark closed posts and don't link to them.
- Paths differ from the spec: `/api/v1/seeker/saved-jobs` (this repo's prefix, like `/seeker/documents`) instead of
  `/me/saved-jobs`, and the page `/seeker/saved-jobs` instead of `/saved`.

### M2-2 One-click apply and application tracking

**Member-2 (Shafin) · Pending**

To build (from the spec):
- **Apply** with the Kaaj profile, which needs a name and an occupation.
  - One application per job and person.
  - An `Idempotency-Key` makes retries safe.
- **Withdraw** an application.
- **"My applications":** shows each application's status (applied, viewed, shortlisted, interview, hired, not
  selected) and its timeline.

Ready to use:
- `JobSummary.openForApplications(now)` and `SeekerDirectory`.
- A marked place for the `ApplyButton` in the side card of the public job page (`web/src/features/jobs/PublicJobPage.tsx`),
  and `JobResultCard` (`web/src/features/jobs/`) for the jobs in "My applications".
- A migration that references `job` must be numbered above V230 (a V22x would run before `job` exists on a new
  database).

Employers change statuses in M3-2, so test with statuses from test data until then.

### M2-3 Post and manage jobs

**Member-3 (Ahsan) · Merged (PR #5)**

Done:
- **A four-step form:**
  1. The job: title in Bangla and/or English, category, openings, description, last day to apply.
  2. Wage and hours. The wage is required.
  3. The workplace: map pin and area, or remote.
  4. Requirements: experience, skills, and a driving licence or trade certificate.

  A preview card shows the post as job seekers will see it.
- A draft can be saved with only a title. Publishing needs the complete post.
- **"My jobs":** tabs with counts and a title search. Employers can publish, edit, pause, resume, close and repost
  posts, and delete drafts.
- **Closing:**
  - The employer can choose a last day to apply when posting, and set, change or remove it later.
  - The post closes at the end of that day (Bangladesh time). Without a date, it closes 30 days after it was first
    published.
  - The date can be at most 90 days after the post first went live.
  - An hourly job closes the posts whose time is over.
- An unverified employer can prepare and publish a post. It waits, and goes live by itself when an admin verifies the
  business.
- **Public job page `/jobs/:id`:** the wage up front and the "Verified" badge, never the contact details.
- API under `/api/v1/employer/jobs` and `/api/v1/jobs/{id}`; migrations V230 and V231.

Changed by M2-1 (Imran, on its branch, not merged yet):
- `Job.monthly()` calls `WagePeriod.monthly()`;
- the public job page has the save button and the distance from home;
- `features/jobs/api.ts` has the search hooks.

Pending:
- `/api/v1/jobs/{id}` answers 404 for a closed post; M2-1's spec wants a "closed" state there (see M2-1).
- Hooks for later features:
  - scam screening (M3-6) listens to `JobSubmitted`, then sets `kaaj.jobs.auto-publish: false`;
  - the assistant (M3-5) fills the second language; for now the first language is copied.

## Module 3: AI features, communication and trust (not started)

### M3-1 AI job matching with reasons

**Member-1 (Imran) · Pending**

To build:
- A "Jobs for you" feed that ranks jobs by skills, distance, wage and shifts, using BGE-M3 embeddings (Ollama) and
  pgvector.
- Two or three short reasons for each job, such as "4 km from your area" or "matches your driving licence".

Ready to use:
- profiles (`SeekerDirectory`);
- verified badges (`CredentialBadges`, `DocumentCode.satisfies`);
- job posts (`JobDirectory`);
- the distance SQL of M2-1 (`matching/internal/SearchQuery`, in the same module) and `JobResultCard` for the feed;
- pgvector, already in the database image.

### M3-2 Ranked applicants for employers

**Member-1 (Imran) · Pending**

To build:
- Each job's applicants, sorted by match score, with the skills they match and the requirements they lack.
- Actions: shortlist, call for an interview (date, time, place), hire or decline.

Build shortlisting first, because M3-4's chat opens on it. Needs M2-2 (applications) and M3-1 (scores).

### M3-3 AI voice profile

**Member-2 (Shafin) · Pending**

To build:
- Record a voice note of up to 90 seconds in Bangla or English.
- Whisper (on Groq) writes down the speech, and Gemini fills a profile draft.
- The person checks every field before anything is saved.
- Audio is deleted after 30 days.

Ready to use: the profile (M1-2), `FileStore` for the audio, and the Gemini setup from M1-1.

### M3-4 Messages and notifications

**Member-2 (Shafin) · Pending**

To build:
- One chat per shortlisted application, in real time (WebSocket), without showing phone numbers.
- In-app notifications, with an unread count, for messages, status changes and new matching jobs.

Needs M3-2 (shortlisting) and M3-1 (matches). It can also deliver events that are already raised: document expiry
reminders (`CredentialExpiring`) and employer verification results.

### M3-5 AI job-post assistant

**Member-3 (Ahsan) · Pending**

To build:
- The employer describes the job in one sentence.
- Gemini drafts the full post in Bangla and English, and asks about anything missing.
- Java checks flag a missing wage, very long days, fee requests and phone numbers.
- The employer edits the draft and publishes it through the M2-3 form.

Needs M2-3 merged.

### M3-6 Scam screening and moderation

**Member-3 (Ahsan) · Pending**

To build:
- Check every submitted post with rules in Bangla and English, plus an optional Gemini check, then publish it, hold it
  for review, or block it.
- Users can report a post.
- An admin queue, where admins remove a post or suspend the employer.

Ready to use:
- M2-3 already sends every post through `IN_REVIEW` and raises `JobSubmitted`.
- The `BLOCKED` status exists.

Deleting an account handles this feature's rows: the `trust` module's `AccountDeleted` listener removes the cases about
an employer's posts and the reports an account sent (see [Admin account deletion](#admin-account-deletion)).

## Suggested order from here

1. Commit and merge M2-1 (Imran). M2-2 (Shafin) can start now: job posts are merged.
2. The closed-post page for `/jobs/{id}` (Ahsan), which saved jobs and applications both link to.
3. Module 3: M3-1, then M3-2 (shortlisting first), then M3-4. M3-3 needs only the profile and can start at any time.
   M3-5 and M3-6 need only M2-3.

## Checks (8 December 2026, branch `feat/employer-user-delete`)

- **Backend:** 205 tests, all passing with Docker and the dev database running.
- **Web:** 184 tests, all passing. Lint and type check pass.

## Checks (6 December 2026, branch `feat/m2-1-job-search`)

- **Backend:** 184 tests. All pass with Docker running, except `KaajApplicationTests`, which needs the dev database on
  port 5433.
- **Web:** 162 tests, all passing twice in a row. Lint, type check and build pass. Tests may now take up to 15 seconds
  (and `findBy…` waits up to 3 seconds), because a slow seeker profile test sometimes passed the old 5-second limit
  when every test file ran at once.

## Running it

1. Copy `.env.example` to `.env` and fill it in. Never commit `.env`.
2. Start the database: `docker compose up -d` (port 5433).
3. Start the backend: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`. For email codes delivered by Gmail, follow the [sender setup](README.md#email-verification-with-gmail). Local console-only mode is also available.
4. Start the web app: `cd web`, then `npm ci` (first time only), then `npm run dev`. It runs on http://localhost:5173.
5. If port 8080 is taken (by Apache, for example), start the backend with `$env:SERVER_PORT = '8081'` first, and the
   web app with `$env:KAAJ_BACKEND = 'http://localhost:8081'` (or put `KAAJ_BACKEND` in `web/.env.local`).

More in the "My setup" section of [requirement.md](requirement.md).
