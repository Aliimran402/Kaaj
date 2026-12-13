// Model: the checks of an interview call (M3-2), the same as the server's (application/internal/Interview.java), so
// the employer sees a mistake before sending. The server checks again.

/** How far ahead an interview may be. */
export const MAX_DAYS_AHEAD = 60;
export const MIN_PLACE = 2;
export const MAX_PLACE = 200;

/** Interviews are in Bangladesh: "today" and "now" are Dhaka's, whatever the browser's time zone. */
const BANGLADESH = 'Asia/Dhaka';

export type InterviewValues = { date: string; time: string; place: string };

/** The message for each field, as the last part of an applications.applicants.interview.errors key. */
export type InterviewErrors = Partial<Record<keyof InterviewValues, 'date' | 'time' | 'past' | 'far' | 'place'>>;

/** Today in Bangladesh, "2026-12-13". */
export function dhakaToday(now: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: BANGLADESH, year: 'numeric', month: '2-digit', day: '2-digit' }).format(
    now,
  );
}

/** The time in Bangladesh, "09:05". */
function dhakaTime(now: Date): string {
  return new Intl.DateTimeFormat('en-GB', { timeZone: BANGLADESH, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).format(
    now,
  );
}

/** "2026-12-13" plus 2 days → "2026-12-15". */
export function addDays(day: string, days: number): string {
  const [year, month, date] = day.split('-').map(Number);
  return new Date(Date.UTC(year, month - 1, date + days)).toISOString().slice(0, 10);
}

/** What is wrong with the form, field by field; empty when it can be sent. */
export function checkInterview(values: InterviewValues, now: Date = new Date()): InterviewErrors {
  const errors: InterviewErrors = {};
  const today = dhakaToday(now);
  if (!values.date) errors.date = 'date';
  else if (values.date > addDays(today, MAX_DAYS_AHEAD)) errors.date = 'far';
  if (!values.time) errors.time = 'time';
  // To the minute, like the server: "2026-12-13 09:05" is still fine at 09:05
  if (values.date && values.time && `${values.date} ${values.time.slice(0, 5)}` < `${today} ${dhakaTime(now)}`) {
    errors.date = 'past';
  }
  if (values.place.trim().length < MIN_PLACE) errors.place = 'place';
  return errors;
}
