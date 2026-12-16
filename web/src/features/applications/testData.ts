import type { Me } from '../auth/api';
import { publicJob } from '../employer-jobs/testData';
import type { ApplicantDetail, Applicant, MyApplication, StatusCounts } from './types';

// Test data for one-click apply and tracking (made-up people and businesses).

export const employerUser: Me = {
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5a11',
  email: 'karim@example.com',
  role: 'EMPLOYER',
  locale: 'bn',
  status: 'ACTIVE',
};

export function counts(values: Partial<StatusCounts> = {}): StatusCounts {
  return { APPLIED: 0, VIEWED: 0, SHORTLISTED: 0, INTERVIEWED: 0, HIRED: 0, NOT_SELECTED: 0, WITHDRAWN: 0, ...values };
}

/** Rakib's application to the pickup driver post, shortlisted with a note. */
export const shortlisted: MyApplication = {
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5c01',
  status: 'SHORTLISTED',
  appliedAt: '2026-12-01T04:00:00Z',
  updatedAt: '2026-12-03T04:00:00Z',
  steps: [
    { status: 'APPLIED', at: '2026-12-01T04:00:00Z', note: null },
    { status: 'VIEWED', at: '2026-12-02T04:00:00Z', note: null },
    { status: 'SHORTLISTED', at: '2026-12-03T04:00:00Z', note: 'Interview on Sunday, 10 am, at our Tongi office' },
  ],
  job: {
    id: publicJob.id,
    titleBn: 'পিকআপ ড্রাইভার',
    titleEn: 'Pickup driver',
    employerId: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7e01',
    employerName: 'Karim Transport',
    employerVerified: true,
    areaName: 'Tongi, Gazipur',
    remote: false,
    wageMin: 15000,
    wageMax: 20000,
    wagePeriod: 'MONTHLY',
    state: 'OPEN',
    viewable: true,
  },
  canWithdraw: true,
  canApplyAgain: false,
};

export const justApplied: MyApplication = {
  ...shortlisted,
  status: 'APPLIED',
  updatedAt: shortlisted.appliedAt,
  steps: [shortlisted.steps[0]],
};

export const withdrawn: MyApplication = {
  ...shortlisted,
  status: 'WITHDRAWN',
  steps: [...shortlisted.steps, { status: 'WITHDRAWN', at: '2026-12-04T04:00:00Z', note: null }],
  canWithdraw: false,
  canApplyAgain: true,
};

export const applicant: Applicant = {
  id: shortlisted.id,
  status: 'APPLIED',
  appliedAt: '2026-12-01T04:00:00Z',
  updatedAt: '2026-12-01T04:00:00Z',
  applicant: {
    userId: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5a6b',
    fullName: 'Md. Rakib Hasan',
    hasPhoto: false,
    primaryOccupation: 'driver',
    otherOccupations: ['pickup-driver'],
    skills: ['Heavy vehicle driving'],
    experienceYears: 6,
    educationLevel: 'SSC',
    languages: ['BANGLA'],
    homeArea: 'Mirpur 10, Dhaka',
    preferredArea: 'Dhaka city',
    expectedWageMin: 18000,
    expectedWageMax: 22000,
    wagePeriod: 'MONTHLY',
    jobType: 'FULL_TIME',
    shifts: ['DAY'],
    openToWork: true,
    completeness: 82,
  },
  badges: [],
};

export const openedApplicant: ApplicantDetail = {
  ...applicant,
  status: 'VIEWED',
  jobId: publicJob.id,
  jobTitleBn: 'পিকআপ ড্রাইভার',
  jobTitleEn: 'Pickup driver',
  phone: '01712345678',
  steps: [
    { status: 'APPLIED', at: '2026-12-01T04:00:00Z', note: null },
    { status: 'VIEWED', at: '2026-12-06T04:00:00Z', note: null },
  ],
  allowedDecisions: ['SHORTLISTED', 'INTERVIEWED', 'HIRED', 'NOT_SELECTED'],
};
