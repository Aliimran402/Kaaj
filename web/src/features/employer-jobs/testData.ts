import type { EmployerProfile } from '../employer-profile/types';
import { unverifiedProfile } from '../employer-profile/testData';
import type { Occupation, SkillSuggestion } from '../seeker-profile/types';
import type { Job, JobDraft, PublicJob } from './types';

// Test data for the job post tests (made-up businesses and jobs).

export const verifiedProfile: EmployerProfile = {
  ...unverifiedProfile,
  latitude: 23.8916,
  longitude: 90.4023,
  hasDocument: true,
  documentName: 'licence.pdf',
  documentType: 'TRADE_LICENCE',
  status: 'VERIFIED',
  submittedAt: '2026-11-27T10:00:00Z',
  verifiedAt: '2026-11-28T10:00:00Z',
  verified: true,
  missing: [],
};

export const occupations: Occupation[] = [
  { code: 'driver', en: 'Driver', bn: 'ড্রাইভার' },
  { code: 'pickup-driver', en: 'Pickup / truck driver', bn: 'পিকআপ / ট্রাক ড্রাইভার' },
  { code: 'welder', en: 'Welder', bn: 'ওয়েল্ডার' },
];

export const skills: SkillSuggestion[] = [
  { code: 'light-vehicle', en: 'Light vehicle driving', bn: 'হালকা যান চালানো', occupations: ['driver', 'pickup-driver'] },
  { code: 'arc-welding', en: 'Arc welding', bn: 'আর্ক ওয়েল্ডিং', occupations: ['welder'] },
];

/** The taxonomy lists every form loads. */
export const TAXONOMY = {
  'GET /api/v1/taxonomy/occupations': { status: 200, body: occupations },
  'GET /api/v1/taxonomy/skills': { status: 200, body: skills },
};

export const liveJob: Job = {
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f6a01',
  titleBn: 'পিকআপ ড্রাইভার',
  titleEn: 'Pickup driver',
  descriptionBn: 'দিনে ১০ ঘণ্টা পিকআপ চালাতে হবে।',
  descriptionEn: 'Drive a pickup 10 hours a day.',
  occupation: 'pickup-driver',
  jobType: 'FULL_TIME',
  shift: 'DAY',
  hours: '08:00-18:00',
  openings: 2,
  wageMin: 15000,
  wageMax: 20000,
  wagePeriod: 'MONTHLY',
  latitude: 23.8916,
  longitude: 90.4023,
  areaName: 'Tongi, Gazipur',
  remote: false,
  minExperienceYears: 2,
  skills: ['Light vehicle driving'],
  requiredDocuments: ['DRIVING_PRO_LIGHT'],
  deadline: null,
  publishedAt: '2026-12-01T09:00:00Z',
  expiresAt: '2026-12-31T09:00:00Z',
  employer: { id: verifiedProfile.id, name: 'Karim Transport', verified: true },
  status: 'PUBLISHED',
  statusReason: null,
  awaitingVerification: false,
  wageMonthlyMax: 20000,
  closedAt: null,
  createdAt: '2026-12-01T08:55:00Z',
  updatedAt: '2026-12-01T09:00:00Z',
  repostedFrom: null,
  allowedActions: ['EDIT', 'PAUSE', 'CLOSE'],
};

export const draftJob: Job = {
  ...liveJob,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f6a02',
  titleBn: 'ওয়েল্ডার',
  titleEn: 'Welder',
  occupation: 'welder',
  wageMin: null,
  wageMax: null,
  wageMonthlyMax: null,
  skills: [],
  requiredDocuments: [],
  publishedAt: null,
  expiresAt: null,
  status: 'DRAFT',
  allowedActions: ['EDIT', 'SUBMIT', 'DELETE'],
};

export const closedJob: Job = {
  ...liveJob,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f6a03',
  titleBn: 'নিরাপত্তা প্রহরী',
  titleEn: 'Security guard',
  status: 'CLOSED',
  statusReason: 'EXPIRED',
  closedAt: '2026-11-30T09:00:00Z',
  allowedActions: ['REPOST'],
};

export const publicJob: PublicJob = {
  id: liveJob.id,
  titleBn: liveJob.titleBn,
  titleEn: liveJob.titleEn,
  descriptionBn: liveJob.descriptionBn,
  descriptionEn: liveJob.descriptionEn,
  occupation: liveJob.occupation,
  jobType: liveJob.jobType,
  shift: liveJob.shift,
  hours: liveJob.hours,
  openings: liveJob.openings,
  wageMin: liveJob.wageMin,
  wageMax: liveJob.wageMax,
  wagePeriod: liveJob.wagePeriod,
  latitude: liveJob.latitude,
  longitude: liveJob.longitude,
  areaName: liveJob.areaName,
  remote: false,
  minExperienceYears: liveJob.minExperienceYears,
  skills: liveJob.skills,
  requiredDocuments: liveJob.requiredDocuments,
  deadline: liveJob.deadline,
  publishedAt: liveJob.publishedAt,
  expiresAt: liveJob.expiresAt,
  employer: liveJob.employer,
};

/** The job-post assistant's answer to "2 jon pickup driver lagbe, Tongi, beton 16-20 hajar, sokal 8ta theke sondha 6ta". */
export const pickupDraft: JobDraft = {
  source: 'AI',
  titleBn: 'পিকআপ ড্রাইভার',
  titleEn: 'Pickup driver',
  descriptionBn: 'টঙ্গীতে ২ জন পিকআপ ড্রাইভার দরকার।',
  descriptionEn: 'We need 2 pickup drivers in Tongi.',
  occupation: 'pickup-driver',
  jobType: 'FULL_TIME',
  shift: 'DAY',
  openings: 2,
  wageMin: 16000,
  wageMax: 20000,
  wagePeriod: 'MONTHLY',
  hours: '08:00-18:00',
  areaName: 'Tongi',
  skills: [{ en: 'Light vehicle driving', bn: 'হালকা যান চালানো' }],
  requiredDocuments: [],
  benefits: [],
  questions: [
    { code: 'overtime', text: null },
    { code: 'holiday', text: null },
    { code: 'licence', text: null },
    { code: 'ai', text: 'Is lunch provided?' },
  ],
  findings: [{ kind: 'QUESTION', code: 'long-day', quote: null }],
  blocked: false,
};

/** A post that screening sent to an admin (M3-6). */
export const heldJob: Job = {
  ...liveJob,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f6a04',
  status: 'IN_REVIEW',
  statusReason: 'SCREENING_REVIEW',
  publishedAt: null,
  expiresAt: null,
  allowedActions: [],
};
