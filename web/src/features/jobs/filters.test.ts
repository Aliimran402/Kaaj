import { describe, expect, it } from 'vitest';
import {
  countFilters,
  NO_FILTERS,
  RADIUS_STEPS,
  radiusAt,
  radiusIndex,
  readFilters,
  toSearchParams,
  widerRadius,
  withoutFilters,
} from './filters';

describe('job search filters', () => {
  it('reads every filter from the URL and writes the same query string back, for the URL and the API', () => {
    const query =
      'q=draiver&occupation=pickup-driver&area=Mirpur&lat=23.8069&lng=90.3687&radiusKm=10&wageMin=700&guaranteed=true&wagePeriod=DAILY' +
      '&type=FULL_TIME&shift=NIGHT&sort=NEAREST';

    const filters = readFilters(new URLSearchParams(query));

    expect(filters).toEqual({
      q: 'draiver',
      occupation: 'pickup-driver',
      point: { lat: 23.8069, lng: 90.3687 },
      radiusKm: 10,
      area: 'Mirpur',
      guaranteed: true,
      wageMin: 700,
      wagePeriod: 'DAILY',
      jobType: 'FULL_TIME',
      shift: 'NIGHT',
      sort: 'NEAREST',
    });
    expect(toSearchParams(filters).toString()).toBe(query);
  });

  it('keeps Bangla words as they are', () => {
    const filters = readFilters(new URLSearchParams({ q: ' ড্রাইভার মিরপুর ' }));

    expect(filters.q).toBe('ড্রাইভার মিরপুর');
    expect(readFilters(toSearchParams(filters)).q).toBe('ড্রাইভার মিরপুর');
  });

  it('leaves out what the server would refuse instead of sending it', () => {
    const filters = readFilters(
      new URLSearchParams({
        q: 'x'.repeat(300),
        occupation: 'drop table',
        lat: '23.8',
        radiusKm: '500',
        wageMin: '-5',
        wagePeriod: 'WEEKLY',
        type: 'CONTRACT',
        shift: 'EVENING',
        sort: 'CHEAPEST',
      }),
    );

    expect(filters).toEqual({ ...NO_FILTERS, q: 'x'.repeat(200) });
    expect(readFilters(new URLSearchParams('lat=95&lng=90')).point).toBeNull();
    expect(readFilters(new URLSearchParams('radiusKm=0')).radiusKm).toBeNull();
    expect(readFilters(new URLSearchParams('radiusKm=2.5')).radiusKm).toBeNull();
  });

  it('writes nothing for the defaults, and the pay period only with a pay', () => {
    expect(toSearchParams(NO_FILTERS).toString()).toBe('');
    expect(toSearchParams({ ...NO_FILTERS, wageMin: 15000 }).toString()).toBe('wageMin=15000');
    expect(toSearchParams({ ...NO_FILTERS, wagePeriod: 'DAILY' }).toString()).toBe('');
    expect(toSearchParams({ ...NO_FILTERS, q: '   ' }).toString()).toBe('');
  });

  it('counts the filters in use and removes them all, keeping the words', () => {
    const filters = {
      ...NO_FILTERS,
      q: 'driver',
      occupation: 'driver',
      point: { lat: 23.8, lng: 90.4 },
      radiusKm: 5,
      jobType: 'PART_TIME' as const,
      sort: 'NEAREST' as const,
    };

    expect(countFilters(NO_FILTERS)).toBe(0);
    expect(countFilters(filters)).toBe(3);
    expect(withoutFilters(filters)).toEqual({ ...NO_FILTERS, q: 'driver' });
    expect(withoutFilters({ ...filters, sort: 'WAGE' }).sort).toBe('WAGE');
  });

  it('moves the distance slider between its stops, with "any distance" at the end', () => {
    expect(radiusIndex(null)).toBe(RADIUS_STEPS.length);
    expect(radiusAt(RADIUS_STEPS.length)).toBeNull();
    expect(radiusAt(radiusIndex(10))).toBe(10);
    expect(radiusAt(radiusIndex(7))).toBe(10);
    expect(widerRadius(10)).toBe(15);
    expect(widerRadius(7)).toBe(10);
    expect(widerRadius(100)).toBeNull();
  });
});
