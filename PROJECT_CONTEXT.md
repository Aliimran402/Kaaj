# Kaaj – The Job: project context and progress

Kaaj is a Bangla-first web app that connects job seekers in Bangladesh, mainly blue-collar workers, with verified
employers and jobs nearby. CSE471, Group 08: Member-1 Md. Imran Ali, Member-2 Shafin Ahmed, Member-3 Ahsan Habib.

**19 December 2026 · `conjob-intvoice` at `b1fb21e`.** All 12 original course features are implemented.
The [December updates](#december-updates) cover discovery, sign-up, business reviews, private offer checks and two new assistants.
PR #13 added the bilingual job generator. [PR #14](https://github.com/Aliimran402/Kaaj/pull/14)
merged the audit fixes, private certificate workflow, employer profile review and startup scripts into `main`.

See the [submission test report](TEST_REPORT.md) for the tested revision, rerun commands and limits.
[Remaining work](#remaining-work) covers submission tasks. [Requirements](requirement.md) describe the rules and APIs.

Feature IDs follow this repository, as the pull requests and Flyway versions do: MX-Y is module X, feature Y, and its
migrations are VXY0–VXY9. Two other documents number things differently:
- The original spec (the project context file) has Member-3's features the other way round: there, M1-3 is post and
  manage jobs and M2-3 is employer verification.
- The submitted CSE471 functional requirements document counts sign-up and login as Member-1's Module 1 feature instead
  of skill certification, and lists applicant review in Module 2.

## At a glance

| ID | Feature | Member | Integration history |
|---|---|---|---|
| – | Shared setup and account management | All | Sign-up, login and roles (PR #1), file storage (PR #2), Gmail verification and Google sign-in (PR #8), account deletion with an email notice and ban (PR #11), suspension, reactivation and role changes (PR #14) |
| M1-1 | Private vocational and training certificates | Member-1: Imran | PR #4, revised in PR #14 |
| M1-2 | Job seeker profile | Member-2: Shafin | Merged (PR #3) |
| M1-3 | Employer profile and admin approval | Member-3: Ahsan | PR #2, revised in PR #14 |
| M2-1 | Job search and filters | Member-1: Imran | Merged (PR #6) |
| M2-2 | One-click apply and application tracking | Member-2: Shafin | Merged (PR #7) |
| M2-3 | Post and manage jobs | Member-3: Ahsan | Merged (PR #5) |
| M3-1 | AI job matching with reasons | Member-1: Imran | On main (commit 3289241) |
| M3-2 | Ranked applicants for employers | Member-1: Imran | On main (commit 3289241) |
| M3-3 | AI voice profile | Member-2: Shafin | Merged (PR #12) |
| M3-4 | Messages and notifications | Member-2: Shafin | Merged (PR #12) |
| M3-5 | AI job-post assistant | Member-3: Ahsan | Merged (PR #11; web only) |
| M3-6 | Scam screening and moderation | Member-3: Ahsan | Merged (PR #11; web only) |

The original 12 features reached `main` by PR #12. The descriptions below include the
[audit fixes](#audit-fixes) from PR #14. Admins review employer business and contact details.
Job seekers can submit private vocational or training certificates. Government document retrieval and verification,
including BRTA driving licence checks, are outside the project scope.

## December updates

These additions keep the original course feature IDs. See the [implementation notes](requirement.md#december-feature-log)
for endpoints, limits and test coverage.

| Date in 2026 | Revision | What users can do |
| --- | --- | --- |
| 16 December | [PR #15](https://github.com/Aliimran402/Kaaj/pull/15) · `6ab70b6` | Search from home and pick a map point by touch or keyboard. Employers see up to four recent posts with applicant links. Admins see counts for pending businesses, certificates and moderation cases. |
| 16 December | `5852a10` · `6a3d346` | Filter **Latest jobs** by job type, open a public business profile, read [worker reviews](README.md#business-reviews) and switch the animated **How Kaaj works** guide between job seekers and employers. |
| 16 December | `a87ec62` · `ec1b16a` | Login and registration have new illustrations. The sign-up illustration follows the selected role. The logo animation on home, login and registration can be dismissed and respects reduced motion. |
| 18 December | `7f9bc36` | Signed-in job seekers can [check an outside offer](README.md#check-an-outside-job-offer) using text or a screenshot, inspect the quoted warnings and clarify who pays a fee. |
| 19 December | `3bf922b` | Describe a job, refine filters in follow-ups and answer guided questions to draft a profile. |
| 19 December | `0fcd3e3` · `b1fb21e` | Exclude unwanted shifts and job types, separate working hours from pay and leave unknown experience blank. |

**Business reviews** extend the hiring flow. A worker marked `HIRED` can publish, edit or delete one
review per business from **My applications**. The public page shows ratings separately from admin verification.
It omits the reviewer's account details. When there are no reviews, the homepage shows labelled
examples that never affect ratings.

**Outside offers** extend the trust module. Screenshots stay in the browser. Kaaj checks the text the
worker confirms, shows a risk assessment and suggests a next step. The check creates no moderation case.
Gemini requires separate consent.

**Conversational search and guided profiles** implement Imran's and Shafin's first versions in the
[AI upgrade plan](AI_UPGRADE_PLAN.md). The [demo steps](DEMO.md#optional-december-demos) cover a
Banglish search, changing just the distance and correcting a worker's experience in Bangla.

## What the code looks like now

- **Backend:** Spring Boot 4.1 (Java 25) with Spring Modulith. Modules under `app.kaaj`: `identity` (accounts),
  `shared` (file storage, occupation and skill lists, errors, paging), `seeker` (M1-2), `credential` (M1-1),
  `employer` (M1-3), `job` (M2-3), `application` (M2-2), `review` (worker ratings and public business profiles),
  `trust` (M3-6 and private offer checks), `matching` (M2-1's search and saved jobs,
  M3-1's "Jobs for you" and M3-2's ranked applicants) and `messaging` (M3-4: chat and notifications).
  `ModularityTests` checks that modules use each other's top-level packages. Account deletion uses
  `identity.AccountDeleted` listeners and database cascades (see
  [Admin account deletion](#admin-account-deletion)).
- **Database:** PostgreSQL 18 with PostGIS, pg_trgm and pgvector, in Docker (`compose.yaml`, default port 5433). Flyway
  migrations include `V1__core`, `V110__seeker_document`, `V120__seeker_profile`, `V130__employer`, `V230__job`,
  `V231__job_deadline`, `V240__saved_job_and_search` (M2-1: a PostGIS point on `job`, and `saved_job`),
  `V250__job_application` (M2-2), `V310__matching` (M3-1: the pgvector embeddings), `V320__application_interview`
  (M3-2), `V340__messages_and_notifications` (M3-4) and `V360__trust` (M3-6). PR #14 added
  `V111__seeker_document_upload_key`, `V131__employer_profile_review`, `V361__message_moderation`,
  `V362__message_case_decisions` and `V370__private_certificates_and_profile_review`.
  `V380__business_reviews` adds worker ratings and comments. Spring Modulith stores
  events for listeners that run after commit in its own `event_publication` table.
- **Web:** `web/`, with React 19, TypeScript, Vite, Tailwind, TanStack Query and i18next (Bangla by default, and English).
  Each feature is a folder under `web/src/features/`.
- **AI:** Gemini reads private certificates (M1-1), drafts job posts (M3-5), checks posts for scams (M3-6)
  and listens to voice notes (M3-3), through Spring AI, and makes the embeddings that match profiles and
  posts (M3-1). Without a key each feature falls back to rules, templates or an admin.
- **Pages:**
  - sign-up, login and the email code;
  - `/seeker/profile` and its edit page, and `/seeker/documents`;
  - `/employer/profile`, and `/employer/jobs` (list, new post, a post, edit);
  - `/admin/verification` (employers), `/admin/documents` (job seekers' documents) and `/admin/users` (delete,
    suspend, reactivate, change role);
  - public job search `/jobs`, job details `/jobs/:id` and business reviews `/businesses/:id`,
  - saved jobs `/seeker/saved-jobs` and private offer checks `/seeker/offer-check` for job seekers,
  - "Jobs for you" on the home page `/` for job seekers, and `/seeker/applications`;
  - `/employer/jobs/:id/applicants` (ranked applicants) and the moderation queue `/admin/cases`;
  - `/seeker/profile/voice`, `/messages`, `/messages/:id` and `/notifications` (M3-3, M3-4).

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

PR #14 also added these capabilities.

- Admins can suspend or reactivate accounts and change roles at `/admin/users`. Each action needs a reason
  and creates an audit entry. A job seeker or employer can switch roles only after clearing data tied to the current role.
- The [bundled build](README.md#run-as-one-app) packages the web app and backend in one jar.
- Spring Modulith stores pending events in `event_publication` and retries unfinished deliveries on restart.
- [Playwright tests](web/e2e/README.md) exercise the packaged app.

Google sign-in is optional. Configure the web client and register the exact callback for each origin where it is used.
See [Google sign-in setup](README.md#sign-in-with-google).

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
  - **Employer:** the account, the business profile and any historical attachment, every job post (reposts too), and every
    application to those posts and saved copy of them.
  - **Job seeker:** the account, the profile and photo, the documents and their files, applications, saved jobs and
    email codes.
  - Audit rows about the deleted business profile and documents. One new `USER_DELETED` row records the admin, the
    account's role and the admin's reason (`details->>'reason'`), not the email. The reason is not written to the
    application log, since an admin's free text may name people.
  - Other people's data stays: deleting a job seeker leaves the posts they applied to.
- A person whose account is deleted while signed in is signed out: their next request gets 401
  (`DeletedAccountFilter`, after `SecurityContextHolderFilter`).
- Backend coverage includes `AccountDeletionFlowTests` and `AccountDeletionNoticeTests`. The tests cover
  moderation cases, reports, email delivery, sign-up blocks, delivery failure and Gmail address variants.
  The frontend covers admin actions, ban notices and the login and registration warnings.

How it works, and **what every new module must do**:
- `UserAdminService.delete` locks the account and publishes `AccountDeleted(userId, role, deletedBy, at)`, a public
  type of the `identity` module. Each module deletes its own rows in a plain synchronous `@EventListener`, not an
  `@ApplicationModuleListener` (that one runs after the commit), so the whole deletion is one transaction. Then the
  email codes and the `app_user` row go.
- **Listeners today:**
  - `trust`, `@Order(0)` removes moderation cases about the employer's posts and the account's chat messages,
    then removes reports sent by the account and updates the counts.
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

**Current limits**

- Admins handle account deletion. Job seekers and employers cannot delete their own accounts.
- Deletion is final. Admins cannot lift the temporary sign-up block early.
- The deletion reason is available in `audit_log` under `USER_DELETED` and in the email sent to the user.
  There is no audit log page. The event registry retains the notice until delivery.
- The sign-up error can reveal that an admin deleted an account with that email address in the last day.

## Module 1: Profiles and verification (complete)

### M1-1 Private vocational and training certificates

**Member-1 (Imran) · Merged (PR #4)**

Done:
- Job seekers select a private vocational or training certificate and upload a photo or PDF. Gemini reads the holder, number, course and dates.
- Java rules then decide:
  - the name matches the profile (Bangla and English spellings count);
  - the document hasn't expired;
  - the number has the right format;
  - the same number isn't verified on another account.
- **Results:**
  - VERIFIED: the person gets the badge, and the photo is deleted;
  - NEEDS_REVIEW: the person retakes the photo, or an admin decides in `/admin/documents`;
  - REJECTED for an admin rejection or an upload recognized as outside the private certificate scope.
  - EXPIRED for a certificate past its expiry date.
- Verified training badges show on the profile. A daily job removes a badge when its document expires, and
  raises a reminder event 30 days before.
- Job requirements and matching use exact trade certificate codes such as `CERT:welder`.

Uploads and retakes accept an `Idempotency-Key` so a retry creates only one document.
`CredentialReadingEvalTests` passed for all 30 fictional private certificates with live Gemini.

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

M3-3 adds "Fill by voice" to the profile pages: the edit form takes the values the person
kept from a voice note.

M2-2 shows a job seeker's phone number only to the employer receiving their application.

### M1-3 Employer profile and verification

**Member-3 (Ahsan) · Merged (PR #2)**

Done:
- Business profile: name, type (household, small business, company, agency, NGO), address and map pin, contact person
  and phone.
- Employers submit their saved business and contact details directly for admin approval.
- **Status flow:** UNVERIFIED → PENDING → VERIFIED or REJECTED.
  - Admins decide in `/admin/verification`, and every decision goes to the audit log.
  - A rejection has a reason that the employer sees.
- A "Verified" badge on the business and on its job posts. The contact details never appear on posts.
- `EmployerVerified` releases waiting posts for screening.

M3-4 tells the employer the result (`EmployerVerified` or `EmployerRejected` with the reason).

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
- **Conversational search, 19 December** — `POST /api/v1/jobs/interpret` returns one edit. The browser
  asks for missing details before applying it through the existing search. The area filter matches
  names in job posts. The distance filter needs a real point. The guaranteed minimum checks the
  lower end of a pay range. The ordinary pay target checks the upper end. Gemini is optional per message.
  Schedule numbers and sector numbers stay out of wage filters. A rejected shift or job type
  can prompt a choice. The previous search stays in place until the worker confirms the replacement.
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
    - the public job page shows the save button and distance from home.
- M2-2 adds `ApplyButton` and M3-6 adds `ReportButton`.
- `/jobs/{id}` shows closed and paused posts with a notice. Saved jobs link to every post that has a page.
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

Changed by M3-4 (Shafin): "Message the employer" on "My applications" from the shortlist on; `Hiring`
has `applicationForSeeker` for the job seeker's side of a chat.

### M2-3 Post and manage jobs

**Member-3 (Ahsan) · Merged (PR #5)**

Done:
- **A four-step form:**
  1. The job: title in Bangla and/or English, category, openings, description, last day to apply.
  2. Wage and hours. The wage is required.
  3. The workplace: map pin and area, or remote.
  4. Requirements: experience, skills, and a private trade certificate.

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
- Employers awaiting approval can submit posts. Eligible drafts enter screening when an admin approves the
  business. A draft with a closing date that has passed needs a new date.
- **Public job page `/jobs/:id`:** the wage up front and the "Verified" badge, never the contact details.
- API under `/api/v1/employer/jobs` and `/api/v1/jobs/{id}`; migrations V230 and V231.

Changed by M2-1 (Imran, merged with PR #6):
- `Job.monthly()` calls `WagePeriod.monthly()`;
- the public job page has the save button and the distance from home;
- `features/jobs/api.ts` has the search hooks.

- `/api/v1/jobs/{id}` returns `state` and `closedAt` for closed and paused posts.
- Screening listens to `JobSubmitted` (`kaaj.jobs.auto-publish` is false). The bilingual assistant helps with
  both new posts and saved drafts.

## Module 3: AI features, communication and trust (complete)

### M3-1 AI job matching with reasons

**Member-1 (Imran) · On main (commit 3289241, 13 December 2026)**

Done:
- **"Jobs for you"** on the home page (`/`) for job seekers: live posts ranked by how well they fit the person's
  skills, home area, expected wage and shifts, 20 at a time.
  - Each card shows its top three reasons, such as "বাসা থেকে ৪ কিমি" ("4 km from home") or "Has the required
    training certificate"; "Why this job?" shows the score and every reason. The words come from Bangla and English templates,
    never from the AI.
  - The person chooses how far they will travel (5, 10, 20 or 50 km). Tips link to the profile parts that would help,
    and say how many jobs need a document the person hasn't added.
- **How it ranks** (spec §10.5): only live posts within the travel radius (or remote), not applied to, whose required
  private certificates the person holds. Then the score: skills 30%, AI similarity 20%,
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

M3-4 turns `NewMatchesFound` into notifications. Playwright checks the feed in a browser.
With live embeddings, Kaaj's combined score ranked the expected job first for all eight sample profiles.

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

M3-4 opens the chat when an applicant is shortlisted. The browser test checks the ranked list
and the switch to application order.

### M3-3 AI voice profile

**Member-2 (Shafin) · Merged (PR #12)**

Done:
- **`/seeker/profile/voice`:** the job seeker chooses Bangla or English and records up to 90 seconds. In Chrome and
  Edge the words appear as they speak; they can correct them, or type instead.
- **Reading:** Kaaj's rules (`VoiceFacts`) read name, phone, occupations, skills, years of experience, wage, home and
  preferred area, education, languages, shifts and job type from Bangla, Banglish or English. With a Gemini key,
  Gemini also hears the recording, and Java checks every value it gives (occupation codes, ranges, the phone format).
  Without a key, or if the AI fails or takes over 40 seconds, the rules alone read the words.
- **Review:** every field that was heard sits next to the current value, with a tick to keep it. "Fill my profile
  form" puts the kept values into M1-2's edit form, and only Save saves.
- **Guided profile, 19 December** — **Guide me step by step** starts with saved details and asks for
  missing ones in Bangla or English. A temporary draft supports several facts per answer, corrections
  and skipped questions. The worker must tick phone, pay and replacements before applying them.
  Editing a transcript omits the recording. The single-note flow remains available.
  An unanswered experience question stays blank. An explicit “No experience” records zero.
- Linked from the profile page, the empty profile and the edit page. The 10 daily readings per seeker
  include guided Gemini calls. Guided text continues under the local rules up to 50 turns a day.
- API `GET /api/v1/seeker/voice-profile/settings` and `POST /api/v1/seeker/voice-profile`. No migration.
- **Different from the spec:** no Whisper on Groq (the team has no Groq key; the browser and Gemini write the words
  down). The recording is never stored, which is stronger than "deleted after 30 days".

[Live voice tests](TEST_REPORT.md) cover long transcripts and short guided answers, including an explicit zero.
Rehearse microphone capture separately in Chrome or Edge. Firefox and Safari users can type the words.

### M3-4 Messages and notifications

**Member-2 (Shafin) · Merged (PR #12)**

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

- Messages can be reported to M3-6's queue. The cleanup job deletes read notifications after 90 days.
- The chat limit and live streams use one server's memory. Multiple servers would need shared limits
  and a channel for live updates such as PostgreSQL `LISTEN`/`NOTIFY`.

### M3-5 AI job-post assistant

**Member-3 (Ahsan) · Merged (PR #11; web only)**

Done:
- On "Post a job", the employer describes the job in one sentence, and Gemini drafts the full post in Bangla and
  English and asks about anything missing (without a key, or after 9 seconds, templates write it). The employer's own
  numbers (wage, hours, openings, place) win over the AI's.
- Contacts are taken out before anything is sent; the shared rule checks (`shared/ScamPatterns`, `job.JobRuleChecks`)
  flag fee requests, contacts, unfair requirements and very long days.
- "Use this draft" fills the M2-3 form for the employer to check. 20 drafts a day per employer.

The assistant also helps finish saved drafts. Its template now recognizes Baridhara in both languages
and standalone monthly wages such as “20,000 a month” without a currency marker.
`JobDraftEvalTests` preserved all 93 checked facts from
15 prompts and invented no wages.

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

PR #14 extended moderation to cover account suspension and reported messages.

- Suspension takes the employer's live and paused posts offline. Reactivation restores those posts as paused.
  Posts removed by an admin stay removed.
- Chat messages can be reported, and an admin removes the message, or removes it and suspends the sender.
- `ScamReviewEvalTests` confirmed that rules and Gemini together flagged all 12 sample scams and
  held none of the 12 legitimate posts.

M3-4 tells everyone who applied when a post is removed (`JobRemovedAsScam`).

Deleting an account handles this feature's rows: the `trust` module's `AccountDeleted` listener removes the cases about
an employer's posts and the reports an account sent (see [Admin account deletion](#admin-account-deletion)).

## Audit fixes

[PR #14](https://github.com/Aliimran402/Kaaj/pull/14) merged into `main` on 14 December 2026.
See [requirement.md](requirement.md) for the API changes, error codes and review rules.

- **Review scope**
  - Admins review employer profiles directly. Private certificate badges use the trade code, such as `CERT:welder`.
  - The job generator supports all three driving roles without licence requirements.
- **Pages and posts**
  - The closed-post page.
  - The admin's suspend, reactivate and role change.
  - A suspended employer's posts go offline with them.
  - Reporting chat messages and removing them.
  - The admin home links the queues.
  - The assistant works on saved drafts.
- **Platform:**
  - Windows, macOS and Linux launchers with dependency checks, installation and repair.
  - One jar with the web app (`-Pweb`).
  - Stored events.
  - Cleanup of read notifications.
  - Uploads that are safe to retry.
- **Tests and demo:**
  - Five live evaluation suites covering M1-1, M3-1, M3-3, M3-5 and M3-6.
  - Playwright tests (`web/e2e`).
  - `ModuleThreeFlowTests`, one story through Module 3.
  - The demo script [DEMO.md](DEMO.md).

Changes by member in PR #14

- **Member-1 (Imran)**
  - M1-1 includes private certificate types and samples, safe upload retries and `CredentialRoleData`.
  - M2-1: the saved jobs' `viewable` (`SearchQuery`, `JobSearch`, `SearchViews`, `SavedJobsPage`, `SaveJobButton`).
  - M3-1: `MatchingRoleData`.
- **Member-2 (Shafin):**
  - M1-2: `SeekerRoleData`.
  - M2-2: "My applications" links closed posts (`ApplicationViews`, `MyApplicationsPage`, `ApplyButton`).
  - M3-4: removed messages (`ConversationStore`, `MessagingViews`), `MessageModerationService`,
    `NotificationCleanup`, `NotificationStore.deleteReadBefore`, and Report on `MessagesPage`.
- **Member-3 (Ahsan):** job, trust, employer and the identity admin services.
- **Shared:** `pom.xml`, `application.yml`, both messages files, `bn.ts`/`en.ts`, `HomePage`, README, and
  `web/package.json` (Playwright).

## Verification results

The [19 December submission report](TEST_REPORT.md) covers a clean export of `conjob-intvoice` at
`b1fb21e`. It supersedes the partial check of `7f9bc36` earlier that day.

| Check | Result |
| --- | --- |
| Regular Maven suite | 358 passed across backend unit, integration and architecture checks. Seven opt-in tests ran separately. |
| Frontend | 304 passed in 57 files on a complete rerun. The first run missed the closing-date heading under load. A separate Edge test verified saving, changing, reloading and removing the date. |
| Build and scripts | Clean npm install, dependency check, lint, TypeScript, Vite and the standard `-Pweb` jar passed. All 18 script tests passed. |
| Database and performance | All 18 migrations applied through V380. On 1,000 jobs, search p95 was 42 ms and feed ranking p95 was 193 ms. Both targets were 500 ms. |
| [Edge](web/e2e/README.md) | All 13 default scenarios passed. Both 100-offer runs and the 200-transcript replay also passed. |
| [Three upgrades](AI_UPGRADE_PLAN.md) | 100/100 scripted searches matched. Synthetic speech, profile correction and selective saving passed. The local checker flagged 98/100 scams and 0/100 ordinary offers on known sets. |

On 18 December the [original validation run](AI_UPGRADE_PLAN.md#evaluation-results-on-18-december-2026)
flagged 47 of 50 scams before rule changes. Keep that figure for performance on fresh examples.

### Full run on 14 December

The team recorded these results on 14 December 2026 at `a11c5b2`, before the PR #14 merge.
Only Markdown files differ between that revision and merge commit `1579bf4`.
The standard Maven run discovered 335 tests. It ran 330 and skipped the five opt-in evaluations,
which all passed in a separate run. See [setup and test commands](requirement.md#local-setup-and-tests).

| Check | Result | Coverage |
| --- | --- | --- |
| Backend | 330 passed | Regular Maven suite, including module boundaries and PostgreSQL integration |
| Frontend | 268 passed | Vitest |
| Startup and generator | 18 passed | Node tests for the launcher and job generation |
| [Browser](web/e2e/README.md) | 5 passed in Edge | Account access, failed login, feed and apply, ranking, private certificate review and badge |
| [Live Gemini](#live-gemini-evaluations) | 5 passed | Opt-in tests with fictional inputs |
| Build and database | Passed | Lint, TypeScript, bundled `-Pweb` jar and a populated database migration rehearsal |
| Sample data | Passed | Published 20 jobs in isolation, including all three driving roles without a licence requirement |

On Windows the launcher started from a clean checkout with Docker Desktop stopped and Node and Java unavailable.
Repair checks covered broken npm, Java, Maven and web packages, rollback after an offline install failure and
restarts with healthy dependencies. The existing `.env` and package lock were preserved. The UI loaded 37 occupations.
A Debian run installed dependencies, but the container restricted the nested Docker daemon.

### Live Gemini evaluations

On 19 December 2026 the six current evaluation classes passed **7/7 tests with zero skips** in
11 min 19 s at `b1fb21e`. The [full results](TEST_REPORT.md#live-gemini-results) cover 30 certificates,
8 matching profiles, 10 voice transcripts, 3 guided replies, 15 job prompts, 12 outside offers and
24 internal screening examples. The outside checker obtained 12/12 real answers and correct decisions.
In a separate Edge check, synthetic English speech reached Gemini and the worker could correct a draft.

#### Historical comparison

On 14 December 2026 the live run on `a11c5b2` finished in **7 min 17 s** with **5 passed, 0 failures,
0 errors and 0 skipped**. It used `gemini-3.5-flash-lite` and `gemini-embedding-2`. These scores describe
the fictional evaluation sets. Real input quality and model responses can vary.

| Feature | Sample | Observed result |
| --- | --- | --- |
| M1-1 · `CredentialReadingEvalTests` | 15 private vocational and 15 private training certificates | 30/30 correct for type, number, holder name, expiry and course |
| M3-1 · `MatchingEvalTests` | 8 profiles and 12 jobs | Expected job first for 8/8 by combined score and in the top three for 8/8 by embedding similarity alone |
| M3-3 · `VoiceReadEvalTests` | 10 text transcripts | 10/10 read and 63/63 facts correct. Microphone capture is a separate manual check |
| M3-5 · `JobDraftEvalTests` | 15 prompts | 15/15 answered, 93/93 facts correct, zero invented wages |
| M3-6 · `ScamReviewEvalTests` | 12 scams and 12 legitimate posts | 24/24 answered. Rules and Gemini flagged 12/12 scams, including 7/7 missed by rules alone. No legitimate posts were held |

To run all six current evaluations, including `OfferCheckEvalTests` added on 18 December, start Docker,
set `GEMINI_API_KEY` privately in the root `.env` and run this from the repository root in PowerShell.
It sends fictional inputs to Gemini and consumes API quota. See the [offer evaluation guide](web/e2e/README.md#job-offer-evaluation)
to run that suite separately.

```powershell
.\mvnw.cmd test "-Dtest=*EvalTests" "-Dai-eval=true"
```

## Remaining work

### Before submission

1. Share a revision containing both assistant fixes. At verification, `origin/conjob-intvoice` was at
   `3bf922b` and `origin/main` was at `7f9bc36`. Check the exact revision an examiner will open.
2. Rehearse the [15-minute demo](DEMO.md) on the presentation laptop. Use separate employer, seeker
   and admin sessions, the fictional certificate, a real microphone, chat and a moderation action.
3. Check the course report and slides against the rubric. Use the dated scores and their limitations.

### Optional follow-up

- For a deployed Google login, register the deployed callback and test sign-in at that origin.
- Verify a complete launch on Linux and macOS.
- Before scaling beyond one server, share live updates, rate limits and cached rankings across instances.
- Android is outside the current web submission.

## Earlier test runs

These figures predate the private certificate changes. Use the [current results](#verification-results) for submission.
The application startup test used a local development database on some earlier branches. It now uses Testcontainers.

| Date in December 2026 | Branch | Recorded results at the time |
| --- | --- | --- |
| 14 | `fix/remaining-work` | 340 backend tests recorded with 5 live tests skipped, 274 web tests passed, 4 Edge scenarios passed. The bundled jar served pages, files, API and Swagger |
| 13 | `feat/m3-3-m3-4-voice-messaging` | 320 backend tests recorded with 1 live test skipped, 262 web tests passed. Module boundaries, lint, type checking and build passed |
| 13 | `feat/m3-1-m3-2-matching` | 300 backend tests recorded, 245 web tests passed. The opt-in matching run passed separately. Feed p95 was 74 ms and the slowest request took 99 ms for 1,000 posts |
| 8 | `feat/employer-user-delete` | 205 backend and 184 web tests passed. Lint and type checking passed |
| 6 | `feat/m2-1-job-search` | 184 backend tests recorded with a local database dependency, 162 web tests passed twice. Lint, type checking and build passed |

On 13 December the team also tried the Chrome flow with a simulated microphone and Gemini disabled.
They checked profile filling, live shortlist notifications, chat, phone-number masking in both scripts,
withdrawal and mobile layout. The final rehearsal should use the presentation machine's microphone.

## Running it

From the repository root run `.\start.cmd` on Windows or `sh start.sh` on macOS or Linux.
Open the printed **Frontend ready** URL. The launcher checks dependencies and preserves an existing `.env`.

See [local setup and repair](README.md#start-kaaj-locally), [manual startup](README.md#manual-startup),
[the bundled jar](README.md#run-as-one-app) and [browser tests](web/e2e/README.md).
