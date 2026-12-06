import { EXPIRY_DAYS, MAX_OPEN_DAYS, type Job } from './types';

// Model: the closing date (the last day to apply), with the same rules as the server (JobRules.checkDeadline).
// Days are written "2026-12-31" and counted in Bangladesh time, like on the server: a post closes at the end of its
// last day there, wherever the employer is.

const DAY = 24 * 60 * 60 * 1000;
const DHAKA = new Intl.DateTimeFormat('en-US', {
  timeZone: 'Asia/Dhaka',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});

/** The day it is in Bangladesh at a moment: "2026-12-05". */
export function bangladeshDay(moment: Date | string): string {
  const parts = Object.fromEntries(DHAKA.formatToParts(new Date(moment)).map((part) => [part.type, part.value]));
  return `${parts.year}-${parts.month}-${parts.day}`;
}

/** "2026-12-05" and 3 → "2026-12-08". */
export function addDays(day: string, days: number): string {
  const [year, month, date] = day.split('-').map(Number);
  return new Date(Date.UTC(year, month - 1, date + days)).toISOString().slice(0, 10);
}

/** The days a closing date can be: from today to 90 days after the post first went live (or today, if it hasn't). */
export function deadlineRange(job: Pick<Job, 'publishedAt'> | null, now: Date): { min: string; max: string } {
  const today = bangladeshDay(now);
  const firstDay = job?.publishedAt ? bangladeshDay(job.publishedAt) : today;
  return { min: today, max: addDays(firstDay, MAX_OPEN_DAYS) };
}

/** What is wrong with a closing date ('' for none) as a validation.* key, or null when it is fine. */
export function deadlineProblem(deadline: string, job: Pick<Job, 'publishedAt'> | null, now: Date): string | null {
  if (!deadline) {
    // Without a date a post closes 30 days after it first went live: an older post needs a date to stay open.
    const over = job?.publishedAt != null && Date.parse(job.publishedAt) + EXPIRY_DAYS * DAY <= now.getTime();
    return over ? 'validation.deadlineNeeded' : null;
  }
  const { min, max } = deadlineRange(job, now);
  if (deadline < min) return 'validation.deadlinePast';
  if (deadline > max) return 'validation.deadlineTooLate';
  return null;
}
