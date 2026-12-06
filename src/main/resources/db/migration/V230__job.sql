-- Feature M2-3 · Post and manage jobs (Member-3's feature)
-- Verified employers post a job with a title, category, number of openings, wage range (required), location, working
-- hours, shift and requirements. They can edit, pause, close or repost it, and a post closes 30 days after it was first
-- published. Posts by employers who aren't verified yet wait as drafts until an admin approves the business (M1-3).
--   * occupation_code: a code from the shared Taxonomy ('driver'), the same codes job seeker profiles use (M1-2)
--   * job_type, shift, wage_period: the same values as seeker_profile (M1-2), so search and matching compare like
--     with like; TEMPORARY is daily or short-term work
--   * wage_monthly_max: the highest wage as a monthly amount (a day's wage × 26), for M2-1's wage filter and sorting
--   * latitude/longitude: the map pin (Member-1's distance search can add a PostGIS point from them), area_name the
--     place as people say it ("Tongi, Gazipur")
--   * skills: free text, like the seeker's skills; required_documents: DocumentCodes such as 'DRIVING_PRO_LIGHT' or
--     'CERT:welder' (shared/DocumentCode.java), which M1-1's verified badges satisfy
--   * status IN_REVIEW and BLOCKED are for scam screening (M3-6); until it exists a submitted post is published at once
--   * a draft may be incomplete; the CHECKs at the end make sure no post goes live without a wage, a description,
--     a category, the hours and a place
CREATE TABLE job (
  id                    uuid PRIMARY KEY DEFAULT uuidv7(),
  employer_id           uuid NOT NULL REFERENCES employer (id),
  occupation_code       text CHECK (length(occupation_code) BETWEEN 1 AND 60),
  title_bn              text NOT NULL CHECK (length(title_bn) BETWEEN 2 AND 120),
  title_en              text NOT NULL CHECK (length(title_en) BETWEEN 2 AND 120),
  description_bn        text CHECK (length(description_bn) <= 4000),
  description_en        text CHECK (length(description_en) <= 4000),
  job_type              text NOT NULL DEFAULT 'FULL_TIME' CHECK (job_type IN ('FULL_TIME', 'PART_TIME', 'TEMPORARY')),
  shift                 text NOT NULL DEFAULT 'DAY' CHECK (shift IN ('DAY', 'NIGHT', 'FLEXIBLE')),
  hours                 text CHECK (hours ~ '^([01][0-9]|2[0-3]):[0-5][0-9]-([01][0-9]|2[0-3]):[0-5][0-9]$'),
  openings              integer NOT NULL DEFAULT 1 CHECK (openings BETWEEN 1 AND 1000),
  wage_min              integer CHECK (wage_min > 0),
  wage_max              integer CHECK (wage_max > 0),
  wage_period           text CHECK (wage_period IN ('DAILY', 'MONTHLY')),
  wage_monthly_max      integer,
  latitude              double precision CHECK (latitude BETWEEN -90 AND 90),
  longitude             double precision CHECK (longitude BETWEEN -180 AND 180),
  area_name             text CHECK (length(area_name) <= 120),
  remote                boolean NOT NULL DEFAULT false,
  min_experience_years  smallint CHECK (min_experience_years BETWEEN 0 AND 50),
  skills                text[] NOT NULL DEFAULT '{}' CHECK (cardinality(skills) <= 10),
  required_documents    text[] NOT NULL DEFAULT '{}' CHECK (cardinality(required_documents) <= 5),
  status                text NOT NULL DEFAULT 'DRAFT'
                        CHECK (status IN ('DRAFT', 'IN_REVIEW', 'PUBLISHED', 'PAUSED', 'CLOSED', 'BLOCKED')),
  status_reason         text,                     -- AWAITING_VERIFICATION, EXPIRED, CLOSED_BY_EMPLOYER
  published_at          timestamptz,              -- the first publication; the 30 days count from here
  expires_at            timestamptz,              -- published_at + 30 days
  closed_at             timestamptz,
  reposted_from         uuid REFERENCES job (id),
  idempotency_key       uuid UNIQUE,              -- makes "create" safe to retry
  created_at            timestamptz NOT NULL DEFAULT now(),
  updated_at            timestamptz NOT NULL DEFAULT now(),
  CHECK ((latitude IS NULL) = (longitude IS NULL)),
  CHECK (wage_min IS NULL OR wage_max IS NULL OR wage_min <= wage_max),
  CHECK (status = 'DRAFT' OR (wage_min IS NOT NULL AND wage_max IS NOT NULL AND wage_period IS NOT NULL)),
  CHECK (status = 'DRAFT' OR (description_bn IS NOT NULL AND description_en IS NOT NULL)),
  CHECK (status = 'DRAFT' OR (occupation_code IS NOT NULL AND hours IS NOT NULL)),
  CHECK (status = 'DRAFT' OR remote OR (latitude IS NOT NULL AND area_name IS NOT NULL)),
  CHECK (status NOT IN ('PUBLISHED', 'PAUSED') OR (published_at IS NOT NULL AND expires_at IS NOT NULL)),
  CHECK (status <> 'CLOSED' OR closed_at IS NOT NULL),
  CHECK (expires_at IS NULL OR expires_at > published_at)
);

-- "My jobs": one employer's posts, newest first (keyset paging on created_at, id)
CREATE INDEX job_employer_idx ON job (employer_id, created_at DESC, id DESC);
-- The hourly job that closes posts after 30 days
CREATE INDEX job_expiry_idx ON job (expires_at) WHERE status IN ('PUBLISHED', 'PAUSED');
-- For M2-1 (search) and M3-1 (matching): live posts, newest first and by category, and title search in both languages
CREATE INDEX job_published_idx ON job (published_at DESC) WHERE status = 'PUBLISHED';
CREATE INDEX job_occupation_idx ON job (occupation_code) WHERE status = 'PUBLISHED';
CREATE INDEX job_title_bn_trgm_idx ON job USING gin (title_bn gin_trgm_ops);
CREATE INDEX job_title_en_trgm_idx ON job USING gin (title_en gin_trgm_ops);
