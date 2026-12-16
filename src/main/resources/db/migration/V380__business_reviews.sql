-- One opinion per worker and business, even across multiple hires.
CREATE TABLE business_review (
  id          uuid PRIMARY KEY DEFAULT uuidv7(),
  employer_id uuid NOT NULL REFERENCES employer (id) ON DELETE CASCADE,
  seeker_id   uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  rating      smallint NOT NULL CHECK (rating BETWEEN 1 AND 5),
  comment     text NOT NULL CHECK (length(trim(comment)) BETWEEN 10 AND 600),
  updated_at  timestamptz NOT NULL DEFAULT now(),
  UNIQUE (employer_id, seeker_id)
);
CREATE INDEX business_review_profile_idx ON business_review (employer_id, updated_at DESC, id DESC);
CREATE INDEX business_review_latest_idx ON business_review (updated_at DESC, id DESC);
