-- Feature M3-1 · AI job matching and reasons (Member-1, Imran)
-- "Jobs for you": job seekers' profiles and live posts become embeddings (vectors of their meaning) made with the same
-- recipe (matching/internal/EmbeddingText.java), and pgvector compares them; MatchScorer.java turns the comparison and
-- the facts of both sides into a score and reason codes. M3-2 (ranked applicants) uses the same tables.
--   * halfvec(1024): Gemini's gemini-embedding-2 at 1024 dimensions (kaaj.matching.embedding-model). `model` says
--     which model made each vector: when the setting changes, the sweep embeds everything again.
--   * text_hash: SHA-256 of the embedded text, so a profile or a post is embedded again only when its text changed
--   * the text holds no name, phone number, address or employer name: occupations, skills, documents, shift and duties
CREATE TABLE profile_embedding (
  user_id      uuid PRIMARY KEY REFERENCES seeker_profile (owner_id) ON DELETE CASCADE,
  model        text NOT NULL,
  text_hash    text NOT NULL,
  embedding    halfvec(1024) NOT NULL,
  embedded_at  timestamptz NOT NULL DEFAULT now()
);
-- A new post looks for the nearest profiles (new matches): HNSW on cosine distance, the <=> operator
CREATE INDEX profile_embedding_hnsw_idx ON profile_embedding USING hnsw (embedding halfvec_cosine_ops);

-- No HNSW index here: the feed compares one profile with the live posts left after its filters, exactly. That is
-- quick for a few thousand posts and never misses one (an approximate index under filters can return too few rows).
CREATE TABLE job_embedding (
  job_id       uuid PRIMARY KEY REFERENCES job (id) ON DELETE CASCADE,
  model        text NOT NULL,
  text_hash    text NOT NULL,
  embedding    halfvec(1024) NOT NULL,
  embedded_at  timestamptz NOT NULL DEFAULT now()
);

-- How far a job seeker will travel to work, for "Jobs for you" (kaaj.matching.default-radius-km without a row)
CREATE TABLE match_preference (
  user_id           uuid PRIMARY KEY REFERENCES app_user (id) ON DELETE CASCADE,
  travel_radius_km  smallint NOT NULL CHECK (travel_radius_km BETWEEN 1 AND 100),
  updated_at        timestamptz NOT NULL DEFAULT now()
);

-- Which job seekers were told about which new post (the NewMatchesFound event): nobody hears about a post twice, and
-- nobody about more than kaaj.matching.new-matches-per-day posts in a Bangladesh day
CREATE TABLE match_notice (
  user_id      uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  job_id       uuid NOT NULL REFERENCES job (id) ON DELETE CASCADE,
  score        real NOT NULL CHECK (score BETWEEN 0 AND 1),
  notified_at  timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, job_id)
);
CREATE INDEX match_notice_user_idx ON match_notice (user_id, notified_at DESC);
