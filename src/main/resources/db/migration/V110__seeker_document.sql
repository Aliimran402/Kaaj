-- Feature M1-1 · Skill certification and document verification (Member-1)
-- Job seekers' driving licences and vocational or training certificates. Gemini reads the photo into a
-- CredentialReading (`reading`), Java rules decide, and an admin takes a quick look at what the rules couldn't verify.
-- A verified document gives the "Verified Skill/Licence" badge until it expires.
--   * codes: what it proves once verified, as DocumentCodes (DRIVING_PRO_LIGHT, DRIVING_MOTORCYCLE, CERT:welder)
--   * reasons: why the automatic check couldn't verify it (NAME_MISMATCH, LOW_CONFIDENCE, ...), shown in Bangla/English
--   * file_key: the photo or PDF in the FileStore, deleted once the result is final; the fields read from it stay
--   * doc_number: the number as letters and digits only, to find one document verified on two accounts
--   * check_started_at: the background check claims the row, so it runs once (a stale claim is retried)
--   * the CHECKs at the end keep the status rules true even for SQL written by hand
CREATE TABLE seeker_document (
  id                uuid PRIMARY KEY DEFAULT uuidv7(),
  user_id           uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  doc_type          text NOT NULL CHECK (doc_type IN ('DRIVING_LICENCE', 'VOCATIONAL_CERT', 'TRAINING_CERT')),
  category          text CHECK (length(category) <= 200),
  codes             text[] NOT NULL DEFAULT '{}',
  doc_number        text CHECK (length(doc_number) <= 40),
  expires_on        date,
  file_key          text,
  file_name         text CHECK (length(file_name) <= 200),
  status            text NOT NULL DEFAULT 'PENDING'
                    CHECK (status IN ('PENDING', 'VERIFIED', 'NEEDS_REVIEW', 'REJECTED', 'EXPIRED')),
  reasons           text[] NOT NULL DEFAULT '{}',
  reading           jsonb,
  note              text CHECK (length(note) <= 500),   -- the admin's note; the reason shown on a rejection
  reviewed_by       uuid REFERENCES app_user (id),
  reviewed_at       timestamptz,
  check_started_at  timestamptz,
  checked_at        timestamptz,
  reminded_at       timestamptz,                         -- CredentialExpiring was published
  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now(),
  CHECK (status IN ('PENDING', 'NEEDS_REVIEW') OR file_key IS NULL),
  CHECK (status NOT IN ('PENDING', 'NEEDS_REVIEW') OR file_key IS NOT NULL),
  CHECK (status <> 'VERIFIED' OR cardinality(codes) > 0),
  CHECK (status <> 'REJECTED' OR note IS NOT NULL),
  CHECK (status = 'PENDING' OR checked_at IS NOT NULL),
  CHECK ((reviewed_by IS NULL) = (reviewed_at IS NULL))
);

-- The admin queue and the background check: one status, oldest first
CREATE INDEX seeker_document_status_idx ON seeker_document (status, created_at, id);
-- A job seeker's own documents and badges
CREATE INDEX seeker_document_user_idx ON seeker_document (user_id, created_at);
-- The daily job and the "same document on another account" check look only at verified documents
CREATE INDEX seeker_document_expiry_idx ON seeker_document (expires_on) WHERE status = 'VERIFIED';
CREATE INDEX seeker_document_number_idx ON seeker_document (doc_type, doc_number) WHERE status = 'VERIFIED';
