import { describe, expect, it } from 'vitest';
import { addDays, checkInterview, dhakaToday } from './interview';

// 13 December 2026, 9:05 in the morning in Dhaka (03:05 UTC)
const NOW = new Date('2026-12-13T03:05:00Z');
const GOOD = { date: '2026-12-15', time: '10:30', place: 'Karim Transport, Tongi' };

describe('the interview call', () => {
  it('uses the day and time in Bangladesh, whatever the browser’s time zone', () => {
    expect(dhakaToday(NOW)).toBe('2026-12-13');
    // 20:00 UTC is already the next day in Dhaka
    expect(dhakaToday(new Date('2026-12-13T20:00:00Z'))).toBe('2026-12-14');
  });

  it('adds days across months and years', () => {
    expect(addDays('2026-12-30', 3)).toBe('2027-01-02');
    expect(addDays('2026-12-13', 60)).toBe('2027-02-11');
  });

  it('accepts a day, a time and a place ahead', () => {
    expect(checkInterview(GOOD, NOW)).toEqual({});
    // Later today, and now to the minute, are still fine
    expect(checkInterview({ ...GOOD, date: '2026-12-13', time: '09:05' }, NOW)).toEqual({});
  });

  it('asks for every part', () => {
    expect(checkInterview({ date: '', time: '', place: ' ' }, NOW)).toEqual({ date: 'date', time: 'time', place: 'place' });
    expect(checkInterview({ ...GOOD, place: 'X' }, NOW)).toEqual({ place: 'place' });
  });

  it('refuses a time that has passed and a day more than 60 days ahead', () => {
    expect(checkInterview({ ...GOOD, date: '2026-12-13', time: '09:04' }, NOW)).toEqual({ date: 'past' });
    expect(checkInterview({ ...GOOD, date: '2026-12-01' }, NOW)).toEqual({ date: 'past' });
    expect(checkInterview({ ...GOOD, date: '2027-02-11' }, NOW)).toEqual({});
    expect(checkInterview({ ...GOOD, date: '2027-02-12' }, NOW)).toEqual({ date: 'far' });
  });
});
