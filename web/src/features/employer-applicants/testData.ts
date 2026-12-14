import { applicant } from '../applications/testData';
import { liveJob } from '../employer-jobs/testData';
import type { ApplicantMatch, RankedApplicant, RankedApplicants } from './types';

// Test data for ranked applicants (made-up people and businesses).

/** Rakib, applied to the pickup driver post: a good match with three gaps. */
export const rankedApplicant: RankedApplicant = {
  applicationId: applicant.id,
  status: 'APPLIED',
  appliedAt: applicant.appliedAt,
  updatedAt: applicant.updatedAt,
  displayName: 'Md. Rakib Hasan',
  areaName: 'Mirpur 10, Dhaka',
  applicant: applicant.applicant,
  badges: [],
  match: {
    score: 0.86,
    reasons: [
      { code: 'CERTIFICATE_OK', values: {} },
      { code: 'EXPERIENCE_OK', values: { years: 6, asked: 2 } },
      { code: 'NEAR_HOME', values: { km: 4 } },
      { code: 'VERIFIED_EMPLOYER', values: {} },
    ],
    gaps: [
      { code: 'MISSING_SKILL', values: { skill: 'Forklift driving' } },
      { code: 'WAGE_ABOVE_OFFER', values: { expected: 22000, offered: 20000 } },
      { code: 'SHIFT_MISMATCH', values: { shift: 'NIGHT' } },
    ],
    matchedSkills: ['Heavy vehicle driving'],
  },
};

export function rankedPage(items: RankedApplicant[], extra: Partial<RankedApplicants> = {}): RankedApplicants {
  return { jobId: liveJob.id, sort: 'MATCH', items, nextCursor: null, ...extra };
}

export const applicantMatch: ApplicantMatch = {
  applicationId: applicant.id,
  status: 'VIEWED',
  match: rankedApplicant.match,
};
