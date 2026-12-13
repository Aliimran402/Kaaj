-- Feature M3-2 · Ranked applicants and status actions (Member-1, Imran)
-- An interview needs a date, a time and a place, and the job seeker sees them on their timeline. They are kept on the
-- INTERVIEWED step of M2-2's job_application_step (V250). Numbered V320, in M3-2's range, after the V250 it changes.
--   * all three or none: steps written before M3-2 have none, and so do the steps of every other status
--   * the time is Bangladesh time (Asia/Dhaka), as the employer typed it; the date is a calendar day there
ALTER TABLE job_application_step
  ADD COLUMN interview_date  date,
  ADD COLUMN interview_time  time,
  ADD COLUMN interview_place text,
  ADD CONSTRAINT job_application_step_interview_all_or_none CHECK (
    (interview_date IS NULL) = (interview_time IS NULL) AND (interview_date IS NULL) = (interview_place IS NULL)),
  ADD CONSTRAINT job_application_step_interview_status CHECK (interview_date IS NULL OR status = 'INTERVIEWED'),
  ADD CONSTRAINT job_application_step_interview_place CHECK (
    interview_place IS NULL OR length(interview_place) BETWEEN 2 AND 200);
