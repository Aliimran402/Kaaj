import type { EmployerBadge } from '../employer-jobs/types';
import type { JobType, Shift, WagePeriod } from '../seeker-profile/types';

// Model: the shapes of job search and saved jobs (M2-1), matching the server's view records (SearchViews.java).

/** The orders results can come in: the newest post, the nearest, or the highest wage first. */
export const SEARCH_SORTS = ['NEWEST', 'NEAREST', 'WAGE'] as const;
export type SearchSort = (typeof SEARCH_SORTS)[number];

/** SearchViews.JobCardView: a live post as a search result or a saved job. */
export type JobSummary = {
  id: string;
  titleBn: string;
  titleEn: string;
  /** A Taxonomy occupation code ("pickup-driver"). */
  occupation: string | null;
  employer: EmployerBadge;
  wageMin: number | null;
  wageMax: number | null;
  wagePeriod: WagePeriod | null;
  /** The highest wage as a monthly amount (a day's wage × 26): what "highest wage first" sorts by. */
  wageMonthlyMax: number | null;
  areaName: string | null;
  remote: boolean;
  /** Rounded to 100 m; null without a point to measure from, and for remote posts. */
  distanceKm: number | null;
  jobType: JobType;
  shift: Shift;
  /** "08:00-18:00" */
  hours: string | null;
  openings: number;
  publishedAt: string;
  /** The last day to apply that the employer chose ("2026-12-31"), or null. */
  deadline: string | null;
};

/** SearchViews.OriginView: where the distances were measured from, the map's point or the job seeker's home area. */
export type SearchOrigin = { latitude: number; longitude: number; source: 'MAP' | 'HOME'; area: string | null };

/** SearchViews.SearchResultView: one page of results. total (all pages together) only comes with the first page. */
export type SearchResult = {
  items: JobSummary[];
  nextCursor: string | null;
  total: number | null;
  /** null when the results have no distances: a guest who chose no place, or a job seeker without a home pin. */
  origin: SearchOrigin | null;
};

/** What a saved post is now: OPEN, PAUSED (by the employer or for a review, so it may come back) or CLOSED. */
export type SavedState = 'OPEN' | 'PAUSED' | 'CLOSED';

/** SearchViews.SavedJobView (GET /api/v1/seeker/saved-jobs, in a CursorPage). */
export type SavedJob = {
  job: JobSummary;
  savedAt: string;
  state: SavedState;
  /** The public job page opens: live, paused or closed (not while held for review, or after it was blocked). */
  viewable: boolean;
};

/** SearchViews.SavedIdsView (GET /api/v1/seeker/saved-jobs/ids), the most recently saved first. */
export type SavedJobIds = { jobIds: string[] };

/** The signed-in job seeker's home area with its pin, where their distances are measured from. */
export type HomeArea = { area: string; lat: number; lng: number };
