import { describe, expect, it } from 'vitest';
import { addDays, bangladeshDay, deadlineProblem, deadlineRange } from './deadline';
import { stepOfCode, toFormValues, toInput } from './schema';
import { liveJob, verifiedProfile } from './testData';

// 3 PM on 5 December 2026 in Bangladesh (UTC+6)
const NOW = new Date('2026-12-05T09:00:00Z');

describe('the closing date', () => {
  it('counts days in Bangladesh time, like the server', () => {
    expect(bangladeshDay(NOW)).toBe('2026-12-05');
    expect(bangladeshDay('2026-12-05T18:30:00Z')).toBe('2026-12-06'); // 00:30 the next day in Dhaka
    expect(addDays('2026-12-05', 30)).toBe('2027-01-04');
    expect(addDays('2026-03-01', -1)).toBe('2026-02-28');
  });

  it('can be today or later, and at most 90 days after the post first went live', () => {
    expect(deadlineRange(null, NOW)).toEqual({ min: '2026-12-05', max: '2027-03-05' });
    expect(deadlineProblem('', null, NOW)).toBeNull();
    expect(deadlineProblem('2026-12-05', null, NOW)).toBeNull();
    expect(deadlineProblem('2026-12-04', null, NOW)).toBe('validation.deadlinePast');
    expect(deadlineProblem('2027-03-05', null, NOW)).toBeNull();
    expect(deadlineProblem('2027-03-06', null, NOW)).toBe('validation.deadlineTooLate');

    // Live since 1 December: 90 days from then
    expect(deadlineRange(liveJob, NOW)).toEqual({ min: '2026-12-05', max: '2027-03-01' });
    expect(deadlineProblem('2027-03-02', liveJob, NOW)).toBe('validation.deadlineTooLate');
  });

  it('is needed to keep a post open that went live more than 30 days ago', () => {
    expect(deadlineProblem('', liveJob, NOW)).toBeNull();
    expect(deadlineProblem('', liveJob, new Date('2026-12-31T09:00:00Z'))).toBe('validation.deadlineNeeded');
    expect(deadlineProblem('2027-01-10', liveJob, new Date('2026-12-31T09:00:00Z'))).toBeNull();
  });

  it('goes to the API as "2026-12-31", or null for none', () => {
    const values = toFormValues({ ...liveJob, deadline: '2026-12-20' }, verifiedProfile);
    expect(values.deadline).toBe('2026-12-20');
    expect(toInput(values).deadline).toBe('2026-12-20');
    expect(toInput({ ...values, deadline: '' }).deadline).toBeNull();
    expect(stepOfCode('job.deadline.past')).toBe(0);
  });
});
