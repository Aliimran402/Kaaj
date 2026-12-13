# Kaaj – The Job: project context and progress

Kaaj is a Bangla-first web app that connects job seekers in Bangladesh, mainly blue-collar workers, with verified
employers and jobs nearby. CSE471, Group 08: Member-1 Md. Imran Ali, Member-2 Shafin Ahmed, Member-3 Ahsan Habib.

This file shows where the project stands on **13 December 2026**: what is built, what is still to do, and what each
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
| – | Shared setup: sign-up, login, roles, file storage, admin account deletion | All | Merged (PR #1); Gmail verification and Google sign-in (PR #8); account deletion with the email notice and ban (PR #11); suspend and role change on the users page pending |
| M1-1 | Skill certification and document verification | Member-1: Imran | Merged (PR #4) |
| M1-2 | Job seeker profile | Member-2: Shafin | Merged (PR #3) |
| M1-3 | Employer profile and verification | Member-3: Ahsan | Merged (PR #2) |
| M2-1 | Job search and filters | Member-1: Imran | Merged (PR #6) |
| M2-2 | One-click apply and application tracking | Member-2: Shafin | Merged (PR #7) |
| M2-3 | Post and manage jobs | Member-3: Ahsan | Merged (PR #5) |
| M3-1 | AI job matching with reasons | Member-1: Imran | On main (commit 3289241) |
| M3-2 | Ranked applicants for employers | Member-1: Imran | On main (commit 3289241) |
| M3-3 | AI voice profile | Member-2: Shafin | Built on branch `ai-voice-profile-M3-2`, not committed yet |
| M3-4 | Messages and notifications | Member-2: Shafin | Built on branch `ai-voice-profile-M3-2`, not committed yet |
| M3-5 | AI job-post assistant | Member-3: Ahsan | Merged (PR #11; web only) |
| M3-6 | Scam screening and moderation | Member-3: Ahsan | Merged (PR #11; web only) |

**10 of 12 features are on main, and 2 are built but not committed yet (M3-3 and M3-4, on branch
`ai-voice-profile-M3-2`; the branch was named before the feature numbers were settled).** Modules 1 and 2 are
complete; in Module 3, M3-1, M3-2, M3-5 and M3-6 are on main.

## What the code looks like now

- **Backend:** Spring Boot 4.1 (Java 25) with Spring Modulith. Modules under `app.kaaj`: `identity` (accounts),
  `shared` (file storage, occupation and skill lists, errors, paging), `seeker` (M1-2), `credential` (M1-1),
  `employer` (M1-3), `job` (M2-3), `application` (M2-2), `trust` (M3-6), `matching` (M2-1's search and saved jobs,
  M3-1's "Jobs for you" and M3-2's ranked applicants) and, on M3-4's branch, `messaging` (chat and notifications).
  Other modules use only a module's top-level package; `ModularityTests` checks this. When an admin deletes an
  account, each module removes its own rows by listening to `identity.AccountDeleted` (see
  [Admin account deletion](#admin-account-deletion)).
- **Database:** PostgreSQL 18 with PostGIS, pg_trgm and pgvector, in Docker (`compose.yaml`, port 5433). Flyway
  migrations: `V1__core`, `V110__seeker_document`, `V120__seeker_profile`, `V130__employer`, `V230__job`,
  `V231__job_deadline`, `V240__saved_job_and_search` (M2-1: a PostGIS point on `job`, and `saved_job`),
  `V250__job_application` (M2-2), `V310__matching` (M3-1: the pgvector embeddings), `V320__application_interview`
  (M3-2) and `V360__trust` (M3-6); on M3-4's branch, `V340__messages_and_notifications`.
- **Web:** `web/`, with React 19, TypeScript, Vite, Tailwind, TanStack Query and i18next (Bangla by default, and English).
  Each feature is a folder under `web/src/features/`.
- **AI so far:** Gemini reads job seekers' documents (M1-1), drafts job posts (M3-5), checks posts for scams (M3-6)
  and, on M3-3's branch, listens to voice notes, through Spring AI, and makes the embeddings that match profiles and
  posts (M3-1). Without a key each feature falls back to rules, templates or an admin.
- **Pages:**
  - sign-up, login and the email code;
  - `/seeker/profile` and its edit page, and `/seeker/documents`;
  - `/employer/profile`, and `/employer/jobs` (list, new post, a post, edit);
  - `/admin/verification` (employers), `/admin/documents` (job seekers' documents) and `/admin/users` (delete job
    seekers and employers);
  - job search `/jobs` and the public job page `/jobs/:id` (open to everyone), and `/seeker/saved-jobs`;
  - "Jobs for you" on the home page `/` for job seekers, and `/seeker/applications`;
  - `/employer/jobs/:id/applicants` (ranked applicants) and the moderation queue `/admin/cases`;
  - on M3-3 and M3-4's branch: `/seeker/profile/voice`, `/messages`, `/messages/:id` and `/notifications`.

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

**Member-3 (Ahsan) · Merged (PR #11)**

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
  and `job_application_step` go this way, and so do M3-1's `profile_embedding` (through `seeker_profile`),
  `job_embedding`, `match_preference` and `match_notice`.
- Delete files only after the commit (a `TransactionSynchronization`, as `credential/internal/FileCleanup` does), so
  a rollback never leaves a row without its file.
- **A new table that keeps anything of a user or a job** must reference `app_user` or `job` with
  `ON DELETE CASCADE`, or its module must add an `AccountDeleted` listener. Otherwise the foreign key stops the deletion
  and the admin sees an error. M3-1's match data and M3-4's chats and notifications cascade; M3-6's reports have the
  `trust` listener; M3-3 stores no voice notes.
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
- Tried once with a real Gemini key and a drawn sample licence (12 December 2026: read correctly). The spec's
  evaluation set (30 sample documents and an `ai-eval` test) isn't built yet.
- Confirm the BRTA licence number format and the licence class rule.
- The expiry reminder reaches the person as a notification once M3-4 (built on its branch) is merged.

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

Changed by M2-1 (Imran, merged with PR #6): additions only, and the profile pages work as before.
- `WagePeriod.monthly()`;
- spelling-tolerant `Taxonomy.matchOccupations` in `StaticTaxonomy`;
- `useSeekerProfile({ enabled })`.

Changed by M3-1 (Imran, on main since commit 3289241):
- `SeekerSummary.createdAt` (new profiles get a small boost among applicants);
- `SeekerProfileService` publishes the spec's `ProfileUpdated` event, which refreshes matching, and saving the profile
  refreshes "Jobs for you";
- the spec's travel radius is kept by matching (`match_preference`) and chosen on the feed.

M3-3 (Shafin, on its branch) adds "Fill by voice" to the profile pages: the edit form takes the values the person
kept from a voice note.

Pending: nothing for this feature. M2-2 keeps the phone number hidden: employers see it only on an application to
their own post.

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

Pending: nothing for this feature. M3-4 (built on its branch) tells the employer the result (`EmployerVerified`,
`EmployerRejected` with the reason).

## Module 2: Job posts, search and applications

### M2-1 Job search and filters

**Member-1 (Imran) · Merged (PR #6)**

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
- M2-2 has since put Shafin's `ApplyButton` in the place marked on the job page.

Pending:
- The spec wants `/jobs/{id}` to show a "closed" state instead of 404, so saved links still make sense. That endpoint
  is M2-3's (Ahsan); until then, saved jobs mark closed posts and don't link to them.
- Paths differ from the spec: `/api/v1/seeker/saved-jobs` (this repo's prefix, like `/seeker/documents`) instead of
  `/me/saved-jobs`, and the page `/seeker/saved-jobs` instead of `/saved`.

### M2-2 One-click apply and application tracking

**Member-2 (Shafin) · Merged (PR #7)**

Done:
- **Apply** with one tap on `/jobs/:id` (`ApplyButton`), with a saved profile, while the post is open. Applying twice
  returns the same application; 30 applications a day per person.
- **Statuses:** applied → viewed (the employer opened it) → shortlisted → interview → hired, or not selected. The
  employer only moves forward; hired and not selected are final. The job seeker can withdraw until a decision, and
  apply again while the post is open.
- **"My applications"** (`/seeker/applications`): tabs with counts, a tracker, the employer's latest message, the
  timeline, withdraw and apply again.
- **Employers** (`/employer/jobs/:id/applicants`): the applicants, and the opened application with the phone number
  (only there, and not after a withdrawal), the badges, the profile and the decisions with an optional note.
- New module `application` (events `ApplicationSubmitted` and `ApplicationStatusChanged`); migration V250.

Changed by M3-2 (Imran, on main since commit 3289241):
- an interview needs a day, time and place (V320), which the job seeker sees;
- a read-only public `Hiring` API for matching, and applicant counts for each post on "My jobs";
- the applicants page shows the ranked list, the match and the interview and decline forms (see M3-2).

Changed by M3-4 (Shafin, on its branch): "Message the employer" on "My applications" from the shortlist on; `Hiring`
has `applicationForSeeker` for the job seeker's side of a chat.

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

Changed by M2-1 (Imran, merged with PR #6):
- `Job.monthly()` calls `WagePeriod.monthly()`;
- the public job page has the save button and the distance from home;
- `features/jobs/api.ts` has the search hooks.

Pending:
- `/api/v1/jobs/{id}` answers 404 for a closed post; M2-1's spec wants a "closed" state there (see M2-1).
- The hooks for M3-5 and M3-6 are used now: screening listens to `JobSubmitted` (`kaaj.jobs.auto-publish` is
  false), and the assistant fills both languages for new posts.

## Module 3: AI features, communication and trust (in progress)

### M3-1 AI job matching with reasons

**Member-1 (Imran) · On main (commit 3289241, 13 December 2026)**

Done:
- **"Jobs for you"** on the home page (`/`) for job seekers: live posts ranked by how well they fit the person's
  skills, home area, expected wage and shifts, 20 at a time.
  - Each card shows its top three reasons, such as "বাসা থেকে ৪ কিমি" ("4 km from home") or "Has the required
    licence"; "Why this job?" shows the score and every reason. The words come from Bangla and English templates,
    never from the AI.
  - The person chooses how far they will travel (5, 10, 20 or 50 km). Tips link to the profile parts that would help,
    and say how many jobs need a document the person hasn't added.
- **How it ranks** (spec §10.5): only live posts within the travel radius (or remote), not applied to, whose required
  licences or certificates the person holds (`DocumentCode.satisfies`). Then the score: skills 30%, AI similarity 20%,
  distance 15%, wage 15%, experience 8%, shift 7%, employer trust 5%, with small boosts for new posts and verified
  documents, and at most 3 posts of one employer in the top 10.
- **AI:** Gemini embeddings (`gemini-embedding-2`) of profiles and posts, stored with pgvector, instead of the spec's
  BGE-M3 on Ollama: the team's Gemini key is enough. They are made again when a profile is saved, a document changes
  or a post goes live, and a sweep every 5 minutes catches up. Without a key everything works, ranked by the facts.
- **New matches:** a new post is announced to up to 50 job seekers it suits (a score of 0.7 or more), at most 3 a day
  for each person, through the public event `NewMatchesFound`, for M3-4's notifications.
- API `GET /api/v1/seeker/recommendations` and `PUT .../radius`; migration V310. With 1,000 live posts: p95 74 ms
  (target 500 ms).
- **Changes in teammates' code** (all listed in requirement.md): Shafin's `SeekerSummary.createdAt` and the
  `ProfileUpdated` event (M1-2), and the profile save refreshes the feed; Ahsan's account deletion test checks the
  new rows.

Pending:
- M3-4 (Shafin) turns `NewMatchesFound` into notifications: built on its branch, not merged yet.
- The plan is in `docs/plans/M3-1.md`, which stays local (`docs/` is git-ignored).

### M3-2 Ranked applicants for employers

**Member-1 (Imran) · On main (commit 3289241, 13 December 2026)**

Done:
- **`/employer/jobs/:id/applicants`** (M2-2's page): every applicant, best match first (or applied first), with a
  score bar, two reasons ("Lives 4 km away") and what they lack as chips ("Missing skill: Forklift driving"); status
  tabs with counts. Nobody is hidden: ranking only sets the order. A withdrawn applicant shows only the name, last.
- **The applicant:** the whole match (every reason, the post's skills they have, every gap), the profile and verified
  badges, and the phone number. Opening the application marks it viewed for the job seeker.
- **Actions:** shortlist; call for an interview (a day, time and place, all required: not in the past and at most 60
  days ahead); hire; decline, after a preview of the polite message the job seeker gets. The job seeker sees the
  interview on "My applications" and in the timeline.
- "My jobs" shows how many applied to each post and how many are new, linking to the list.
- API `GET /api/v1/employer/jobs/{id}/applicants?sort=match|applied`, `GET /api/v1/employer/applications/{id}/match`
  and `GET /api/v1/employer/applications/counts-by-job`; M2-2's status endpoint takes the interview. Migration V320.
- **Changes in teammates' code** (all listed in requirement.md): Shafin's `application` module (the interview, a
  read-only public `Hiring` API, counts for each post) and pages (applicants, my applications, the timeline); Ahsan's
  "My jobs".

Pending:
- Chat on shortlisting and the "Message" button: built in M3-4 on its branch, not merged yet.
- The plan is in `docs/plans/M3-2.md` (local, like M3-1's).

### M3-3 AI voice profile

**Member-2 (Shafin) · Built on branch `ai-voice-profile-M3-2` (13 December 2026), not committed yet**

Done:
- **`/seeker/profile/voice`:** the job seeker chooses Bangla or English and records up to 90 seconds. In Chrome and
  Edge the words appear as they speak; they can correct them, or type instead.
- **Reading:** Kaaj's rules (`VoiceFacts`) read name, phone, occupations, skills, years of experience, wage, home and
  preferred area, education, languages, shifts and job type from Bangla, Banglish or English. With a Gemini key,
  Gemini also hears the recording, and Java checks every value it gives (occupation codes, ranges, the phone format).
  Without a key, or if the AI fails or takes over 40 seconds, the rules alone read the words.
- **Review:** every field that was heard sits next to the current value, with a tick to keep it. "Fill my profile
  form" puts the kept values into M1-2's edit form, and only Save saves.
- Linked from the profile page, the empty profile and the edit page. 10 voice notes a day per job seeker.
- API `GET /api/v1/seeker/voice-profile/settings` and `POST /api/v1/seeker/voice-profile`. No migration.
- **Different from the spec:** no Whisper on Groq (the team has no Groq key; the browser and Gemini write the words
  down). The recording is never stored, which is stronger than "deleted after 30 days".

Pending:
- Commit, open the pull request, and merge.
- Not tried with a real Gemini key yet; use a made-up voice note.
- The words appear as you speak only in Chrome and Edge; in Firefox and Safari people type them.

### M3-4 Messages and notifications

**Member-2 (Shafin) · Built on branch `ai-voice-profile-M3-2` (13 December 2026), not committed yet**

Done:
- **Chat:**
  - Shortlisting opens one chat per application for the employer and the job seeker ("Message" in M3-2's decision
    panel, "Message the employer" on "My applications").
  - The chat stays open while the application is shortlisted, called for an interview or hired. After a decline or a
    withdrawal it can only be read.
  - Phone numbers (Bangla digits too), e-mail addresses and WhatsApp/IMO names become "…" before a message is
    stored (`ScamPatterns.removeContacts`, M3-6). Only the two people can open the chat.
  - Up to 1,000 characters a message and 20 messages a minute.
- **Notifications** (bell icon with a count, `/notifications`), written in the reader's language:
  - new messages;
  - employers: a new applicant and a withdrawal;
  - job seekers: the employer's decisions, new matching jobs (M3-1's `NewMatchesFound`) and a post removed as a scam
    (M3-6's `JobRemovedAsScam`);
  - a document about to expire (M1-1);
  - the verification result (M1-3).
- **Real time:** Server-Sent Events (`GET /api/v1/events`) instead of the spec's WebSocket. The server only says
  "something changed", and the page reloads it; sending stays a normal request with the session and CSRF checks.
- New module `messaging`; migration V340 (`conversation`, `message`, `notification`, all deleted with the account,
  the post or the application). API under `/api/v1/conversations` and `/api/v1/notifications`.
- **Changes in teammates' code** (all listed in requirement.md): Imran's decision panel (the "Message" button in its
  marked place) and `Hiring` (`applicationForSeeker`); Ahsan's `AccountDeletionFlowTests` (checks the chat and
  notification rows); the shared header (`AppLayout`, `UserMenu`) and routes.

Pending:
- Commit, open the pull request, and merge.
- Reporting a message (M3-6's queue takes only posts) isn't built; old read notifications are never cleaned up.
- The chat limit and the live streams are kept in one server's memory. With more than one server, the live updates
  need a shared channel (for example PostgreSQL `LISTEN`/`NOTIFY`).

### M3-5 AI job-post assistant

**Member-3 (Ahsan) · Merged (PR #11; web only)**

Done:
- On "Post a job", the employer describes the job in one sentence, and Gemini drafts the full post in Bangla and
  English and asks about anything missing (without a key, or after 9 seconds, templates write it). The employer's own
  numbers (wage, hours, openings, place) win over the AI's.
- Contacts are taken out before anything is sent; the shared rule checks (`shared/ScamPatterns`, `job.JobRuleChecks`)
  flag fee requests, contacts, unfair requirements and very long days.
- "Use this draft" fills the M2-3 form for the employer to check. 20 drafts a day per employer.

Pending: the spec's evaluation set; the assistant for editing an existing draft.

### M3-6 Scam screening and moderation

**Member-3 (Ahsan) · Merged (PR #11; web only)**

Done:
- Every submitted post is checked by rules in Bangla and English, then published, held for an admin or blocked; with a
  key, Gemini checks clean posts too, but only advises (a high risk goes to the admins).
- Users report a post (`/jobs/:id`); after 3 reports it is hidden until an admin decides.
- The admin queue `/admin/cases`: the post with the red flags highlighted, the rule hits, the AI's answer and the
  reports; admins remove the post, suspend the employer (their session ends) or dismiss, each with a note and an audit
  entry.
- New module `trust` (event `JobRemovedAsScam`); migration V360.

Pending: the spec's evaluation set; suspending an employer blocks only the reported post. M3-4 (built on its branch)
tells everyone who applied when a post is removed (`JobRemovedAsScam`).

Deleting an account handles this feature's rows: the `trust` module's `AccountDeleted` listener removes the cases about
an employer's posts and the reports an account sent (see [Admin account deletion](#admin-account-deletion)).

## Suggested order from here

1. Commit and merge M3-3 and M3-4 (Shafin, branch `ai-voice-profile-M3-2`; it already contains M3-1 and M3-2 from
   main).
2. The closed-post page for `/jobs/{id}` (Ahsan), which saved jobs and applications both link to.
3. Then `M3-WRAP` (Module 3 integration and the demo story) and `FINAL`, together.

## Checks (13 December 2026, branch `ai-voice-profile-M3-2`, after merging main 3289241)

- **Backend:** 320 tests, all passing with Docker and the dev database running (1 skipped: `MatchingEvalTests`, off
  by default). `ModularityTests` passes with the new `messaging` module.
- **Web:** 262 tests, all passing. Lint, type check and build pass.
- **In Chrome** (dev profile, without the AI): a voice note filled the profile form; Karim shortlisted Rakib, Rakib's
  bell changed without a reload, and the chat opened from the notification; messages with phone numbers (English and
  Bangla digits) arrived live with the numbers hidden; after Rakib withdrew, Karim's chat closed at once and he was
  told. Phone width checked; no console errors.

## Checks (13 December 2026, branch `feat/m3-1-m3-2-matching`)

- **Backend:** 300 tests, all passing with Docker running (1 skipped: `MatchingEvalTests`, which needs
  `-Dai-eval=true` and a key; it passed with the real key). `KaajApplicationTests` wasn't run: it needs the dev
  database after one start with the dev profile (V310 and V320 run out of order).
- **Web:** 245 tests, all passing. Lint, type check and build pass.
- **Speed:** "Jobs for you" with 1,000 live posts: p95 74 ms, slowest 99 ms (target 500 ms).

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
