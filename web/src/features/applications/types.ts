import type { CredentialBadge } from '../documents/types';
import type { EducationLevel, JobType, Language, Shift, WagePeriod } from '../seeker-profile/types';

// Model: the application module's data (M2-2), matching the server's views (ApplicationViews.java).

export const APPLICATION_STATUSES = [
  'APPLIED',
  'VIEWED',
  'SHORTLISTED',
  'INTERVIEWED',
  'HIRED',
  'NOT_SELECTED',
  'WITHDRAWN',
] as const;
export type ApplicationStatus = (typeof APPLICATION_STATUSES)[number];

/** The road to a job, as the tracker shows it. NOT_SELECTED and WITHDRAWN end it early. */
export const PROGRESS = ['APPLIED', 'VIEWED', 'SHORTLISTED', 'INTERVIEWED', 'HIRED'] as const;

/** Still in progress: the job seeker may withdraw, the employer may decide. */
export const ACTIVE_STATUSES: readonly ApplicationStatus[] = ['APPLIED', 'VIEWED', 'SHORTLISTED', 'INTERVIEWED'];

/** The tabs of "My applications" (ApplicationService.Group). */
export const GROUPS = ['ACTIVE', 'HIRED', 'NOT_SELECTED', 'WITHDRAWN', 'ALL'] as const;
export type Group = (typeof GROUPS)[number];

/** The decisions an employer makes by hand (VIEWED is set by opening an application). */
export type Decision = 'SHORTLISTED' | 'INTERVIEWED' | 'HIRED' | 'NOT_SELECTED';

/** The tabs of a post's applicants, each a set of statuses. */
export const APPLICANT_TABS = {
  TO_REVIEW: ['APPLIED', 'VIEWED'],
  SHORTLISTED: ['SHORTLISTED'],
  INTERVIEWED: ['INTERVIEWED'],
  HIRED: ['HIRED'],
  NOT_SELECTED: ['NOT_SELECTED'],
  WITHDRAWN: ['WITHDRAWN'],
} as const satisfies Record<string, readonly ApplicationStatus[]>;
export type ApplicantTab = keyof typeof APPLICANT_TABS;

export type StatusCounts = Record<ApplicationStatus, number>;

/** One entry of the timeline; note is what the employer wrote with the change. */
export type Step = {
  status: ApplicationStatus;
  at: string;
  note: string | null;
  /** M3-2: the day, time and place of the interview, on an INTERVIEWED step (null on the others). */
  interview?: Interview | null;
};

/** ApplicationViews.InterviewView: date "2026-12-15" (in Bangladesh), time "10:30". */
export type Interview = { date: string; time: string; place: string };

/** ApplicationViews.JobCountView: a post's applicants (withdrawn ones left out) and how many are still unopened. */
export type JobCount = { jobId: string; applicants: number; unopened: number };

/** OPEN (taking applications), PAUSED (paused or under review) or CLOSED. */
export type JobState = 'OPEN' | 'PAUSED' | 'CLOSED';

/** ApplicationViews.JobBrief: the post as "My applications" shows it. */
export type JobBrief = {
  id: string;
  titleBn: string;
  titleEn: string;
  employerId: string;
  employerName: string | null;
  employerVerified: boolean;
  areaName: string | null;
  remote: boolean;
  wageMin: number | null;
  wageMax: number | null;
  wagePeriod: WagePeriod | null;
  state: JobState;
  /** Its public page can be opened: live, paused or closed (not while held for review, or after it was blocked). */
  viewable: boolean;
};

/** ApplicationViews.MyApplicationView */
export type MyApplication = {
  id: string;
  status: ApplicationStatus;
  appliedAt: string;
  updatedAt: string;
  steps: Step[];
  job: JobBrief | null;
  canWithdraw: boolean;
  canApplyAgain: boolean;
};

/** ApplicationViews.ApplicantBrief: what an employer sees of a profile (the phone only in ApplicantDetail). */
export type ApplicantBrief = {
  userId: string;
  fullName: string;
  hasPhoto: boolean;
  primaryOccupation: string;
  otherOccupations: string[];
  skills: string[];
  experienceYears: number | null;
  educationLevel: EducationLevel | null;
  languages: Language[];
  homeArea: string;
  preferredArea: string | null;
  expectedWageMin: number | null;
  expectedWageMax: number | null;
  wagePeriod: WagePeriod | null;
  jobType: JobType | null;
  shifts: Shift[];
  openToWork: boolean;
  completeness: number;
};

/** ApplicationViews.ApplicantView: one applicant in a post's list. */
export type Applicant = {
  id: string;
  status: ApplicationStatus;
  appliedAt: string;
  updatedAt: string;
  applicant: ApplicantBrief | null;
  badges: CredentialBadge[];
};

/** ApplicationViews.ApplicantDetailView: an opened application, with the phone number (null once withdrawn). */
export type ApplicantDetail = Applicant & {
  jobId: string;
  jobTitleBn: string;
  jobTitleEn: string;
  phone: string | null;
  steps: Step[];
  allowedDecisions: Decision[];
};
