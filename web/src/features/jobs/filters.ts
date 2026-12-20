import type { Point } from '../../components/MapPicker';
import { JOB_TYPES, SHIFTS, WAGE_PERIODS, type JobType, type Shift, type WagePeriod } from '../seeker-profile/types';
import { SEARCH_SORTS, type SearchSort } from './types';

// Model (browser): the search and its filters. They live in the page's URL, so a search can be shared and the back
// button works, and the same query string goes to GET /api/v1/jobs. Values from the URL are checked here: anything
// the server would refuse (a distance of 500 km, a half-given point) is left out instead.

export type JobFilters = {
  /** The words typed in the search box: Bangla, Banglish or English. */
  q: string;
  /** A Taxonomy occupation code. */
  occupation: string | null;
  area: string;
  /** A place chosen on the map. Without one, a job seeker's distances are from their home area (the server decides). */
  point: Point | null;
  radiusKm: number | null;
  /** The lowest pay, in taka per wagePeriod. */
  wageMin: number | null;
  wagePeriod: WagePeriod;
  guaranteed: boolean;
  jobType: JobType | null;
  shift: Shift | null;
  sort: SearchSort;
};

export const NO_FILTERS: JobFilters = {
  q: '',
  occupation: null,
  area: '',
  point: null,
  radiusKm: null,
  wageMin: null,
  wagePeriod: 'MONTHLY',
  guaranteed: false,
  jobType: null,
  shift: null,
  sort: 'NEWEST',
};

/** The distances the slider stops at, in km. The server allows 1 to 100. */
export const RADIUS_STEPS = [1, 2, 3, 5, 10, 15, 20, 30, 50, 100] as const;
export const MAX_RADIUS_KM = 100;
/** The highest lowest-pay the server accepts, in taka. */
export const MAX_WAGE = 10_000_000;
/** The server reads at most this much of the search text. */
export const MAX_SEARCH_TEXT = 200;

const OCCUPATION_CODE = /^[a-z0-9-]{1,60}$/;

function oneOf<T extends string>(values: readonly T[], value: string | null): T | null {
  return values.find((item) => item === value) ?? null;
}

/** A whole number from min to max, or null. */
function wholeNumber(value: string | null, min: number, max: number): number | null {
  if (!value || !/^\d{1,9}$/.test(value)) return null;
  const number = Number(value);
  return number >= min && number <= max ? number : null;
}

function coordinate(value: string | null, limit: number): number | null {
  if (!value || !/^-?\d{1,3}(\.\d{1,8})?$/.test(value)) return null;
  const number = Number(value);
  return Math.abs(number) <= limit ? number : null;
}

/** The filters in a URL's query string (?q=driver&radiusKm=10&sort=NEAREST). */
export function readFilters(params: URLSearchParams): JobFilters {
  const lat = coordinate(params.get('lat'), 90);
  const lng = coordinate(params.get('lng'), 180);
  const occupation = params.get('occupation');
  const wageMin = wholeNumber(params.get('wageMin'), 1, MAX_WAGE);
  return {
    q: (params.get('q') ?? '').trim().slice(0, MAX_SEARCH_TEXT),
    occupation: occupation && OCCUPATION_CODE.test(occupation) ? occupation : null,
    point: lat != null && lng != null ? { lat, lng } : null,
    radiusKm: wholeNumber(params.get('radiusKm'), 1, MAX_RADIUS_KM),
    area: (params.get('area') ?? '').trim().slice(0, 120),
    wageMin,
    guaranteed: wageMin != null && params.get('guaranteed') === 'true',
    wagePeriod: oneOf(WAGE_PERIODS, params.get('wagePeriod')) ?? 'MONTHLY',
    jobType: oneOf(JOB_TYPES, params.get('type')),
    shift: oneOf(SHIFTS, params.get('shift')),
    sort: oneOf(SEARCH_SORTS, params.get('sort')) ?? 'NEWEST',
  };
}

/**
 * The query string of the filters, for the URL and for GET /api/v1/jobs (they use the same names). Defaults are left
 * out, and the order is always the same, so one search always has one URL.
 */
export function toSearchParams(filters: JobFilters): URLSearchParams {
  const params = new URLSearchParams();
  const q = filters.q.trim();
  if (q) params.set('q', q);
  if (filters.occupation) params.set('occupation', filters.occupation);
  if (filters.area.trim()) params.set('area', filters.area.trim());
  if (filters.point) {
    params.set('lat', String(filters.point.lat));
    params.set('lng', String(filters.point.lng));
  }
  if (filters.radiusKm != null) params.set('radiusKm', String(filters.radiusKm));
  if (filters.wageMin != null) {
    params.set('wageMin', String(filters.wageMin));
    if (filters.guaranteed) params.set('guaranteed', 'true');
    if (filters.wagePeriod !== 'MONTHLY') params.set('wagePeriod', filters.wagePeriod);
  }
  if (filters.jobType) params.set('type', filters.jobType);
  if (filters.shift) params.set('shift', filters.shift);
  if (filters.sort !== 'NEWEST') params.set('sort', filters.sort);
  return params;
}

/** How many filters of the sheet are in use (the search words and the order don't count). */
export function countFilters(filters: JobFilters): number {
  return [
    filters.occupation != null,
    Boolean(filters.area),
    filters.radiusKm != null || filters.point != null,
    filters.wageMin != null,
    filters.jobType != null,
    filters.shift != null,
  ].filter(Boolean).length;
}

/** The same search without any of the sheet's filters. */
export function withoutFilters(filters: JobFilters): JobFilters {
  return { ...NO_FILTERS, q: filters.q, sort: filters.sort === 'NEAREST' ? 'NEWEST' : filters.sort };
}

/** The next distance up from the slider's stops, or null (any distance) after the last one. */
export function widerRadius(radiusKm: number): number | null {
  return RADIUS_STEPS.find((step) => step > radiusKm) ?? null;
}

/** The slider's position for a distance: the nearest stop, or one past the last stop for "any distance". */
export function radiusIndex(radiusKm: number | null): number {
  if (radiusKm == null) return RADIUS_STEPS.length;
  const index = RADIUS_STEPS.findIndex((step) => step >= radiusKm);
  return index === -1 ? RADIUS_STEPS.length - 1 : index;
}

/** The distance at a slider position; null past the last stop (any distance). */
export function radiusAt(index: number): number | null {
  return RADIUS_STEPS[index] ?? null;
}
