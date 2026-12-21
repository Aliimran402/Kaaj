-- PostgreSQL-backed storage for uploaded profile photos and pending verification certificates when
-- kaaj.files.store=database (for example on Render Free, which has no persistent disk).
-- Keys use the same validated "<folder>-<uuid>.<ext>" format as DiskFileStore.
CREATE TABLE stored_file (
  key         text PRIMARY KEY,
  media_type  text NOT NULL,
  bytes       bytea NOT NULL,
  created_at  timestamptz NOT NULL DEFAULT now()
);
