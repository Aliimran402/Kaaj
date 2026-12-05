# Kaaj – The Job: project context and progress

Kaaj is a Bangla-first web app that connects job seekers in Bangladesh, mainly blue-collar workers, with verified
employers and jobs nearby. CSE471, Group 08: Member-1 Md. Imran Ali, Member-2 Shafin Ahmed, Member-3 Ahsan Habib.

This file shows where the project stands on **5 December 2026**: what is built, what is still to do, and what each
pending feature can build on. How each built feature works in detail (rules, API, tests) is in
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
| – | Shared setup: sign-up, login, roles, file storage | All | Merged (PR #1); admin user management pending |
| M1-1 | Skill certification and document verification | Member-1: Imran | Merged (PR #4) |
| M1-2 | Job seeker profile | Member-2: Shafin | Merged (PR #3) |
| M1-3 | Employer profile and verification | Member-3: Ahsan | Merged (PR #2) |
| M2-1 | Job search and filters | Member-1: Imran | Pending |
| M2-2 | One-click apply and application tracking | Member-2: Shafin | Pending |
| M2-3 | Post and manage jobs | Member-3: Ahsan | Built; PR #5 open, waiting to be merged |
| M3-1 | AI job matching with reasons | Member-1: Imran | Pending |
| M3-2 | Ranked applicants for employers | Member-1: Imran | Pending |
| M3-3 | AI voice profile | Member-2: Shafin | Pending |
| M3-4 | Messages and notifications | Member-2: Shafin | Pending |
| M3-5 | AI job-post assistant | Member-3: Ahsan | Pending |
| M3-6 | Scam screening and moderation | Member-3: Ahsan | Pending |

**3 of 12 features are merged, 1 is waiting to be merged, and 8 are pending** ("pending" means not in this repository
yet). Module 1 is complete; Module 2 has its first feature in review.

## What the code looks like now

- **Backend:** Spring Boot 4.1 (Java 25) with Spring Modulith. Modules under `app.kaaj`: `identity` (accounts),
  `shared` (file storage, occupation and skill lists, errors, paging), `seeker` (M1-2), `credential` (M1-1),
  `employer` (M1-3) and `job` (M2-3). Other modules use only a module's top-level package; `ModularityTests` checks this.
- **Database:** PostgreSQL 18 with PostGIS and pgvector, in Docker (`compose.yaml`, port 5433). Flyway migrations:
  `V1__core`, `V110__seeker_document`, `V120__seeker_profile`, `V130__employer`, `V230__job` and `V231__job_deadline`
  (the last two come with PR #5).
- **Web:** `web/`, with React 19, TypeScript, Vite, Tailwind, TanStack Query and i18next (Bangla by default, and English).
  Each feature is a folder under `web/src/features/`.
- **AI so far:** Gemini, through Spring AI, reads job seekers' documents in M1-1. Nothing else calls an AI service yet.
- **Pages:**
  - sign-up, login and the email code;
  - `/seeker/profile` and its edit page, and `/seeker/documents`;
  - `/employer/profile`, and `/employer/jobs` (list, new post, a post, edit);
  - `/admin/verification` (employers) and `/admin/documents` (job seekers' documents);
  - the public job page `/jobs/:id`.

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
  and English.

Pending:
- **Admin user management:** suspend or reactivate an account and change a user's role, with an audit entry. Login
  already refuses suspended accounts, but nothing can suspend one yet. M3-6 needs this to suspend an employer.
- Google sign-in needs a client ID and secret in `.env` on each machine.
- **Deployment:** build `web/` into the Spring Boot jar and serve it from there.
- **Events:** keep them in the database (an `event_publication` table), so none is lost if the app stops.
- End-to-end browser tests (Playwright) for sign-up and sign-in.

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

**Member-1 (Imran) · Pending**

To build (from the spec):
- Keyword search in Bangla and English (`pg_trgm`).
- Filters for category, distance (PostGIS `ST_DWithin`), wage range, job type and shift.
- Sort by newest, nearest or highest wage.
- Saved jobs.
- 20 results per page, and only open posts.

Ready to use:
- **Job posts from M2-3, once PR #5 is merged:**
  - `job.wage_monthly_max` lets day and month wages be compared;
  - `latitude` and `longitude` give the place; M2-1 can add a PostGIS point in its own migration (V210–V219);
  - `JobSummary.openForApplications(now)` says whether a post is still open.
- `JobDirectory` only looks posts up by id, so search needs its own query.
- `JobCard` and `useJobText()` in `web/src/features/employer-jobs/` show a post. Results can link to `/jobs/:id`.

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
- A place for the "Apply" button on the public job page (`web/src/features/jobs/PublicJobPage.tsx`).

Employers change statuses in M3-2, so test with statuses from test data until then.

### M2-3 Post and manage jobs

**Member-3 (Ahsan) · Built; PR #5 open (branch `feat/post-manage-jobs`)**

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

Pending:
- Imran merges PR #5.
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
- the distance query from M2-1, once it exists;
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

Suspending an employer needs the admin user management from the shared setup.

## Suggested order from here

1. Merge PR #5 (M2-3). Search, applying, the assistant and screening all build on job posts.
2. Module 2: M2-1 (Imran) and M2-2 (Shafin), at the same time.
3. Module 3: M3-1, then M3-2 (shortlisting first), then M3-4. M3-3 needs only the profile and can start at any time.
   M3-5 and M3-6 need only M2-3.

## Checks (5 December 2026, branch `feat/post-manage-jobs`)

- **Backend:** 140 tests. All pass with Docker running, except `KaajApplicationTests`, which needs the dev database on
  port 5433.
- **Web:** 126 tests. Lint, type check and build pass. One slow seeker profile test can hit the 5-second limit when every
  test runs at once; it passes on its own.

## Running it

1. Copy `.env.example` to `.env` and fill it in. Never commit `.env`.
2. Start the database: `docker compose up -d` (port 5433).
3. Start the backend: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`. Email codes are printed in the
   terminal.
4. Start the web app: `cd web`, then `npm ci` (first time only), then `npm run dev`. It runs on http://localhost:5173.

More in the "My setup" section of [requirement.md](requirement.md).
