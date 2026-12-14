-- M1-1: uploads safe to retry. upload_key: the Idempotency-Key of the request that sent the document's current photo
-- (the upload, or its latest retake). The same key again answers with this document: a double tap or a retry after a
-- lost answer never makes a second document or counts twice toward the daily limit. V111, in M1-1's range, after
-- seeker_document (V110); a database already past it (the dev profile) takes it out of order.
ALTER TABLE seeker_document ADD COLUMN upload_key uuid UNIQUE;
