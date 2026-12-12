-- Feature M3-6 · Scam screening and moderation (Member-3, Ahsan)
-- Context file §15 "trust": moderation cases, opened by scam screening or by users' reports, and the reports. Numbered
-- V360 (M3-6's range); it references app_user (V1) only. The job's own status and reason stay on `job` (V230).
--   * one OPEN case per subject (a post today; messages and employers come with chat); new reports join it
--   * findings: the rule hits [{"kind", "code", "quote"}]; ai_assessment: the optional AI check, when it ran
--   * screening: what screening decided (REVIEW or BLOCK), null for a case opened by reports
--   * an admin closes the case with a decision and a note: REMOVE_POST or SUSPEND_EMPLOYER (status REMOVED) or DISMISS
CREATE TABLE trust_case (
  id             uuid PRIMARY KEY DEFAULT uuidv7(),
  subject_type   text NOT NULL CHECK (subject_type IN ('JOB', 'MESSAGE', 'EMPLOYER')),
  subject_id     uuid NOT NULL,
  source         text NOT NULL CHECK (source IN ('SCREENING', 'REPORT')),
  findings       jsonb NOT NULL DEFAULT '[]',
  ai_assessment  jsonb,
  screening      text CHECK (screening IN ('REVIEW', 'BLOCK')),
  report_count   integer NOT NULL DEFAULT 0 CHECK (report_count >= 0),
  status         text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'REMOVED', 'DISMISSED')),
  decision       text CHECK (decision IN ('REMOVE_POST', 'SUSPEND_EMPLOYER', 'DISMISS')),
  note           text CHECK (char_length(note) <= 500),
  decided_by     uuid REFERENCES app_user (id),
  decided_at     timestamptz,
  created_at     timestamptz NOT NULL DEFAULT now(),
  updated_at     timestamptz NOT NULL DEFAULT now(),
  CHECK ((status = 'OPEN') = (decision IS NULL)),
  CHECK ((status = 'OPEN') = (decided_at IS NULL))
);

-- One open case per subject; decided cases stay as history.
CREATE UNIQUE INDEX trust_case_one_open_per_subject ON trust_case (subject_type, subject_id) WHERE status = 'OPEN';
-- The admin queue by status, and a subject's cases (the employer's view of their post)
CREATE INDEX trust_case_status_created_idx ON trust_case (status, created_at);
CREATE INDEX trust_case_subject_idx ON trust_case (subject_type, subject_id);

-- A user's report. One per person per subject; who reported is never shown to the moderator or the employer.
CREATE TABLE report (
  id             uuid PRIMARY KEY DEFAULT uuidv7(),
  case_id        uuid NOT NULL REFERENCES trust_case (id) ON DELETE CASCADE,
  reporter_id    uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  subject_type   text NOT NULL CHECK (subject_type IN ('JOB', 'MESSAGE', 'EMPLOYER')),
  subject_id     uuid NOT NULL,
  reason         text NOT NULL CHECK (reason IN ('ASKED_FOR_MONEY', 'FAKE_JOB', 'HARASSMENT', 'OTHER')),
  details        text CHECK (char_length(details) <= 500),
  created_at     timestamptz NOT NULL DEFAULT now(),
  UNIQUE (reporter_id, subject_type, subject_id)
);

CREATE INDEX report_case_idx ON report (case_id);
-- The daily limit per user
CREATE INDEX report_reporter_created_idx ON report (reporter_id, created_at);
