-- Feature M1-2 · Job seeker profile (Member-2)
-- One profile per job seeker account: who they are, what work they do, and what work they want. The completeness
-- meter is worked out from these columns by the server (SeekerProfile.completeness()); it is not stored.
--   * phone: one way of writing it, 01XXXXXXXXX (the server turns +880 / spaces / dashes into this). Never shown
--     on job posts; only employers the seeker applies to may see it (M2-2 must keep that promise).
--   * home_*: where the seeker lives, for "jobs near me"; the map pin is optional
--   * primary_occupation, other_occupations: codes from the shared Taxonomy (e.g. 'driver', 'pickup-driver')
--   * skills: free text in the seeker's own words, at most 15 (the web app suggests skills from the Taxonomy)
--   * photo_key: the photo in the FileStore (kaaj.files.dir); never a path
--   * the CHECKs keep the rules true even for SQL written by hand
CREATE TABLE seeker_profile (
  id                  uuid PRIMARY KEY DEFAULT uuidv7(),
  owner_id            uuid NOT NULL UNIQUE REFERENCES app_user (id),
  full_name           text NOT NULL CHECK (length(full_name) BETWEEN 2 AND 120),
  phone               text NOT NULL CHECK (phone ~ '^01[3-9][0-9]{8}$'),
  photo_key           text,
  home_area           text NOT NULL CHECK (length(home_area) BETWEEN 1 AND 120),
  home_latitude       double precision CHECK (home_latitude BETWEEN -90 AND 90),
  home_longitude      double precision CHECK (home_longitude BETWEEN -180 AND 180),
  languages           text[] NOT NULL DEFAULT '{}'
                      CHECK (languages <@ ARRAY['BANGLA', 'ENGLISH_BASIC', 'ENGLISH_FLUENT', 'HINDI_URDU', 'ARABIC']),
  primary_occupation  text NOT NULL CHECK (length(primary_occupation) BETWEEN 1 AND 60),
  other_occupations   text[] NOT NULL DEFAULT '{}' CHECK (cardinality(other_occupations) <= 4),
  skills              text[] NOT NULL DEFAULT '{}' CHECK (cardinality(skills) <= 15),
  experience_years    smallint CHECK (experience_years BETWEEN 0 AND 60),
  education_level     text CHECK (education_level IN
                        ('NO_FORMAL', 'PRIMARY', 'JUNIOR', 'SSC', 'HSC', 'DIPLOMA', 'BACHELOR', 'MASTERS')),
  institution         text CHECK (length(institution) <= 120),
  preferred_area      text CHECK (length(preferred_area) <= 120),
  expected_wage_min   integer CHECK (expected_wage_min > 0),
  expected_wage_max   integer CHECK (expected_wage_max > 0),
  wage_period         text CHECK (wage_period IN ('DAILY', 'MONTHLY')),
  job_type            text CHECK (job_type IN ('FULL_TIME', 'PART_TIME', 'TEMPORARY')),
  shifts              text[] NOT NULL DEFAULT '{}' CHECK (shifts <@ ARRAY['DAY', 'NIGHT', 'FLEXIBLE']),
  open_to_work        boolean NOT NULL DEFAULT true,
  created_at          timestamptz NOT NULL DEFAULT now(),
  updated_at          timestamptz NOT NULL DEFAULT now(),
  CHECK ((home_latitude IS NULL) = (home_longitude IS NULL)),
  CHECK (NOT primary_occupation = ANY (other_occupations)),
  CHECK (expected_wage_min IS NULL OR expected_wage_max IS NULL OR expected_wage_min <= expected_wage_max),
  CHECK ((expected_wage_min IS NULL AND expected_wage_max IS NULL) = (wage_period IS NULL))
);

-- Search and matching find open-to-work seekers by occupation
CREATE INDEX seeker_profile_occupation_idx ON seeker_profile (primary_occupation) WHERE open_to_work;

-- Past and current jobs, in the order the seeker lists them (sort_order 0 first). Months are stored as the 1st day.
CREATE TABLE seeker_experience (
  profile_id     uuid NOT NULL REFERENCES seeker_profile (id) ON DELETE CASCADE,
  sort_order     smallint NOT NULL CHECK (sort_order BETWEEN 0 AND 9),
  job_title      text NOT NULL CHECK (length(job_title) BETWEEN 1 AND 80),
  employer_name  text CHECK (length(employer_name) <= 120),
  place          text CHECK (length(place) <= 120),
  start_month    date NOT NULL CHECK (extract(day FROM start_month) = 1),
  end_month      date CHECK (extract(day FROM end_month) = 1),   -- null: works there now
  description    text CHECK (length(description) <= 500),
  PRIMARY KEY (profile_id, sort_order),
  CHECK (end_month IS NULL OR end_month >= start_month)
);
