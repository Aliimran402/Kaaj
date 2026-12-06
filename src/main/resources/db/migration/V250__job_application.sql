-- Feature M2-2 · One-click apply and tracking (Member-2, Shafin)
-- A job seeker applies to a live post with their Kaaj profile (no CV) and follows the application on "My applications";
-- the employer reviews the applicants of their own posts. Numbered V250, not V22x: it references M2-3's `job` (V230),
-- and on a new database Flyway runs the versions in order (see "Rules" in requirement.md; M2-1 already uses V240).
--   * one row per job seeker and post: withdrawing keeps the row, applying again reopens it (status APPLIED)
--   * status: APPLIED → VIEWED (the employer opened it) → SHORTLISTED → INTERVIEWED → HIRED, or NOT_SELECTED; the job
--     seeker can withdraw (WITHDRAWN) until HIRED or NOT_SELECTED. The rules are in ApplicationStatus.java.
--   * the profile is read live from seeker_profile; nothing of it is copied here
CREATE TABLE job_application (
  id            uuid PRIMARY KEY DEFAULT uuidv7(),
  job_id        uuid NOT NULL REFERENCES job (id) ON DELETE CASCADE,
  seeker_id     uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,   -- the job seeker's user account
  status        text NOT NULL DEFAULT 'APPLIED'
                CHECK (status IN ('APPLIED', 'VIEWED', 'SHORTLISTED', 'INTERVIEWED', 'HIRED', 'NOT_SELECTED', 'WITHDRAWN')),
  applied_at    timestamptz NOT NULL DEFAULT now(),   -- the last time they applied (again)
  updated_at    timestamptz NOT NULL DEFAULT now(),   -- the last status change
  UNIQUE (seeker_id, job_id)
);

-- "My applications", newest first, and the daily limit
CREATE INDEX job_application_seeker_idx ON job_application (seeker_id, applied_at DESC, id DESC);
-- A post's applicants, oldest first, by status
CREATE INDEX job_application_job_idx ON job_application (job_id, status, applied_at, id);

-- The timeline the job seeker sees: every status the application has had, in order (sort_order 0 = APPLIED).
-- note: what the employer wrote with the change (for example the interview time), shown to the job seeker.
CREATE TABLE job_application_step (
  application_id  uuid NOT NULL REFERENCES job_application (id) ON DELETE CASCADE,
  sort_order      smallint NOT NULL CHECK (sort_order >= 0),
  status          text NOT NULL
                  CHECK (status IN ('APPLIED', 'VIEWED', 'SHORTLISTED', 'INTERVIEWED', 'HIRED', 'NOT_SELECTED', 'WITHDRAWN')),
  at              timestamptz NOT NULL,
  note            text CHECK (length(note) <= 300),
  PRIMARY KEY (application_id, sort_order)
);
