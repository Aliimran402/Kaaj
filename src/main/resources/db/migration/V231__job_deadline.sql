-- Feature M2-3 · Post and manage jobs: the closing date (Member-3's feature)
-- An employer may choose the last day people can apply, a date in Bangladesh time. The post then stays open until the
-- end of that day (expires_at = that day at 23:59:59.999999, Asia/Dhaka) instead of closing 30 days after it was first
-- published. The date can be set, changed or removed while the post is a draft, live or paused, up to 90 days after the
-- post first went live (kaaj.jobs.max-open-days). Without a date, the 30 days apply (kaaj.jobs.expiry-days).
-- The hourly job that closes posts reads expires_at, so it needs no change.
ALTER TABLE job ADD COLUMN deadline date;
