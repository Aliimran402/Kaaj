import type { ApplicantBrief, ApplicationStatus } from '../applications/types';
import type { CredentialBadge } from '../documents/types';
import type { MatchSummary } from '../matching/types';

// Model: a post's applicants ranked by match (M3-2), matching the server's MatchViews.java.

/** MATCH: the best match first; APPLIED: the earliest application first. */
export const APPLICANT_SORTS = ['MATCH', 'APPLIED'] as const;
export type ApplicantSort = (typeof APPLICANT_SORTS)[number];

/**
 * MatchViews.RankedApplicantView: one applicant of the ranked list. A withdrawn application has only its status,
 * dates and displayName: applicant and match are null and badges empty. Never the phone number.
 */
export type RankedApplicant = {
  applicationId: string;
  status: ApplicationStatus;
  appliedAt: string;
  updatedAt: string;
  displayName: string | null;
  areaName: string | null;
  applicant: ApplicantBrief | null;
  badges: CredentialBadge[];
  match: MatchSummary | null;
};

/** MatchViews.RankedApplicantsView: one page, 20 applicants. */
export type RankedApplicants = {
  jobId: string;
  sort: ApplicantSort;
  items: RankedApplicant[];
  nextCursor: string | null;
};

/** MatchViews.ApplicantMatchView: one application's match, for the applicant page; match is null once withdrawn. */
export type ApplicantMatch = { applicationId: string; status: ApplicationStatus; match: MatchSummary | null };
