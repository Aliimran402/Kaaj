-- Feature M2-1 · Job search and filters (Member-1's feature)
-- Numbered V240, not in M2-1's own range V210-V219: it changes the job table of M2-3 (V230), and on a new
-- database Flyway runs the versions in order, so a V21x would run before the table exists.
-- Guests and job seekers search live posts by keyword (Bangla, Banglish or English), filter them by category, distance,
-- minimum pay, job type and shift, and sort them by newest, nearest or highest wage. Job seekers save posts for later.
--   * job.location: the post's map pin as a PostGIS point, computed by PostgreSQL from latitude/longitude. A STORED
--     generated column (PostgreSQL 18 makes generated columns virtual unless told otherwise, and only stored ones can be
--     indexed), so the job module (M2-3) keeps writing latitude/longitude only. Distance search uses it with ST_DWithin
--     and ST_Distance; matching (M3-1) reuses it. A remote post has none.
--   * saved_job: one row per job seeker and saved post. A post that closes stays saved (the list marks it closed);
--     deleting the account or the post removes its rows.
-- The trigram indexes on both titles and the indexes on live posts by date and category came with M2-3 (V230).
ALTER TABLE job ADD COLUMN location geography(Point, 4326)
  GENERATED ALWAYS AS (
    CASE WHEN latitude IS NOT NULL AND longitude IS NOT NULL
         THEN CAST(ST_SetSRID(ST_MakePoint(longitude, latitude), 4326) AS geography) END) STORED;

-- The distance filter: live posts within some kilometres of a point
CREATE INDEX job_location_idx ON job USING gist (location) WHERE status = 'PUBLISHED';

CREATE TABLE saved_job (
  user_id   uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  job_id    uuid NOT NULL REFERENCES job (id) ON DELETE CASCADE,
  saved_at  timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, job_id)
);

-- "Saved jobs": one person's, the last saved first (keyset paging on saved_at, job_id)
CREATE INDEX saved_job_user_idx ON saved_job (user_id, saved_at DESC, job_id DESC);
