import { occupations } from '../employer-jobs/testData';
import { rakib } from '../seeker-profile/testData';
import type { SeekerProfile } from '../seeker-profile/types';
import type { JobSummary, SavedJob, SearchResult } from './types';

// Test data for job search and saved jobs (made-up businesses and jobs).

const DAY = 24 * 60 * 60 * 1000;

/** The time `days` days before now, as the API sends it. */
export function daysAgo(days: number): string {
  return new Date(Date.now() - days * DAY).toISOString();
}

/** Mirpur 10, Dhaka: where Rakib lives. */
export const MIRPUR_10 = { lat: 23.8069, lng: 90.3687 };

/** A job seeker whose home area is pinned on the map. */
export const rakibWithHome: SeekerProfile = {
  ...rakib,
  homeArea: 'Mirpur 10',
  homeLatitude: MIRPUR_10.lat,
  homeLongitude: MIRPUR_10.lng,
};

export const pickupJob: JobSummary = {
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7a01',
  titleBn: 'পিকআপ ড্রাইভার',
  titleEn: 'Pickup driver',
  occupation: 'pickup-driver',
  employer: { id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7e01', name: 'Karim Transport', verified: true },
  wageMin: 15000,
  wageMax: 20000,
  wagePeriod: 'MONTHLY',
  wageMonthlyMax: 20000,
  areaName: 'Mirpur 10, Dhaka',
  remote: false,
  distanceKm: 3.2,
  jobType: 'FULL_TIME',
  shift: 'DAY',
  hours: '08:00-18:00',
  openings: 2,
  publishedAt: daysAgo(3),
  deadline: null,
};

export const nightGuardJob: JobSummary = {
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7a02',
  titleBn: 'রাতের নিরাপত্তা প্রহরী',
  titleEn: 'Night security guard',
  occupation: 'security-guard',
  employer: { id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7e02', name: 'Rahim Store', verified: false },
  wageMin: 700,
  wageMax: 700,
  wagePeriod: 'DAILY',
  wageMonthlyMax: 18200,
  areaName: 'Uttara, Dhaka',
  remote: false,
  distanceKm: null,
  jobType: 'TEMPORARY',
  shift: 'NIGHT',
  hours: '20:00-06:00',
  openings: 1,
  publishedAt: daysAgo(0),
  deadline: null,
};

export const welderJob: JobSummary = {
  ...pickupJob,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7a03',
  titleBn: 'ওয়েল্ডার',
  titleEn: 'Welder',
  occupation: 'welder',
  distanceKm: 7.5,
  publishedAt: daysAgo(10),
};

/** One page of results. */
export function results(items: JobSummary[], extra: Partial<SearchResult> = {}): SearchResult {
  return { items, nextCursor: null, total: items.length, origin: null, ...extra };
}

/** `viewable`: false for a post held for review or blocked (its page answers 404). */
export function savedJob(job: JobSummary, state: SavedJob['state'], days = 1, viewable = true): SavedJob {
  return { job, savedAt: daysAgo(days), state, viewable };
}

/** The occupation list the filter sheet and the cards show. */
export const TAXONOMY = {
  'GET /api/v1/taxonomy/occupations': { status: 200, body: occupations },
  'GET /api/v1/taxonomy/skills': { status: 200, body: [] },
};
