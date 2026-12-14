import type { Finding } from '../../lib/trust';
import type { JobType, Shift, WagePeriod } from '../seeker-profile/types';

// Model: the shapes of the job module's data (M2-3), matching the server's view records (JobViews.java).
// Job type, shift and wage period are the same values job seeker profiles use, so search and matching compare like
// with like.

export const JOB_STATUSES = ['DRAFT', 'IN_REVIEW', 'PUBLISHED', 'PAUSED', 'CLOSED', 'BLOCKED'] as const;
export type JobStatus = (typeof JOB_STATUSES)[number];

/** The tabs on "My jobs". IN_REVIEW and BLOCKED (scam screening, M3-6) show under "All". */
export const JOB_TABS = ['ALL', 'PUBLISHED', 'DRAFT', 'PAUSED', 'CLOSED'] as const;
export type JobTab = (typeof JOB_TABS)[number];

/** PATCH /api/v1/employer/jobs/{id} (JobService.Action). SUBMIT publishes a draft. */
export type JobAction = 'SUBMIT' | 'PAUSE' | 'RESUME' | 'CLOSE' | 'REPOST';

/** What the server allows for a post in its status (JobViews.AllowedAction). */
export type AllowedAction = 'EDIT' | 'SUBMIT' | 'PAUSE' | 'RESUME' | 'CLOSE' | 'REPOST' | 'DELETE';

/**
 * Why a post is in its status: waiting for the employer's verification, how it was closed, or why scam screening
 * (M3-6, JobModeration.java) holds it back: SCREENING (the checks are running), SCREENING_REVIEW (an admin looks
 * first), REPORTED (job seekers reported it), SCREENING_BLOCKED (it breaks a rule), REMOVED (an admin took it down),
 * EMPLOYER_SUSPENDED (an admin suspended the employer: the post is offline until they are reactivated).
 */
export type StatusReason =
  | 'AWAITING_VERIFICATION'
  | 'EXPIRED'
  | 'CLOSED_BY_EMPLOYER'
  | 'SCREENING'
  | 'SCREENING_REVIEW'
  | 'REPORTED'
  | 'SCREENING_BLOCKED'
  | 'REMOVED'
  | 'EMPLOYER_SUSPENDED';

/** The employer on a post: the name and the "Verified" badge. */
export type EmployerBadge = { id: string; name: string; verified: boolean };

/** Same limits as the server (JobRules.java). */
export const MAX_SKILLS = 10;
export const MAX_OPENINGS = 1000;
export const MAX_EXPERIENCE_YEARS = 50;
export const EXPIRY_DAYS = 30;
/** A closing date can be at most this many days after the post first went live (kaaj.jobs.max-open-days). */
export const MAX_OPEN_DAYS = 90;

/** The content every view of a post shares (the employer's own, and the public page). */
export type JobContent = {
  id: string;
  titleBn: string;
  titleEn: string;
  descriptionBn: string | null;
  descriptionEn: string | null;
  /** A Taxonomy occupation code ("pickup-driver"); show it with useOccupationName(). */
  occupation: string | null;
  jobType: JobType;
  shift: Shift;
  /** "08:00-18:00"; a night shift may end the next morning ("20:00-06:00"). */
  hours: string | null;
  openings: number;
  wageMin: number | null;
  wageMax: number | null;
  wagePeriod: WagePeriod | null;
  latitude: number | null;
  longitude: number | null;
  areaName: string | null;
  remote: boolean;
  minExperienceYears: number | null;
  skills: string[];
  /** DocumentCodes: "CERT:welder". */
  requiredDocuments: string[];
  /**
   * The last day to apply that the employer chose ("2026-12-31", Bangladesh time), or null: the post then closes 30
   * days after it was first published. Either way it closes at expiresAt.
   */
  deadline: string | null;
  publishedAt: string | null;
  expiresAt: string | null;
  employer: EmployerBadge | null;
};

/** JobViews.JobView: one of the employer's own posts (GET /api/v1/employer/jobs/{id}). */
export type Job = JobContent & {
  status: JobStatus;
  statusReason: StatusReason | null;
  /** A complete draft that goes live as soon as an admin verifies the business. */
  awaitingVerification: boolean;
  /** A day's wage × 26 working days, for search and matching. */
  wageMonthlyMax: number | null;
  closedAt: string | null;
  createdAt: string;
  updatedAt: string;
  repostedFrom: string | null;
  allowedActions: AllowedAction[];
};

/** How the public job page shows a post: live, paused by the employer, or closed (closed, or its time is over). */
export type PublicJobState = 'OPEN' | 'PAUSED' | 'CLOSED';

/**
 * JobViews.PublicJobView: a post as anyone sees it (GET /api/v1/jobs/{id}). A closed post keeps its page, so saved and
 * applied-to links still work; a post held for review or blocked answers 404.
 */
export type PublicJob = JobContent & { state: PublicJobState; closedAt: string | null };

/** JobViews.JobInput: the body of POST and PUT. Anything left out is null. */
export type JobInput = {
  titleBn: string | null;
  titleEn: string | null;
  descriptionBn: string | null;
  descriptionEn: string | null;
  occupation: string | null;
  jobType: JobType;
  shift: Shift;
  hours: string | null;
  openings: number | null;
  wageMin: number | null;
  wageMax: number | null;
  wagePeriod: WagePeriod;
  latitude: number | null;
  longitude: number | null;
  areaName: string | null;
  remote: boolean;
  minExperienceYears: number | null;
  skills: string[];
  requiredDocuments: string[];
  /** "2026-12-31", or null for 30 days. */
  deadline: string | null;
};

/** Posts per status, for the tabs (every status is there, 0 when empty). */
export type JobCounts = Record<JobStatus, number>;

/** The topics the job-post assistant asks about (JobDrafts.java); "ai" is the AI's own question, in its text. */
export type DraftQuestionCode =
  | 'title'
  | 'openings'
  | 'wage'
  | 'hours'
  | 'overtime'
  | 'place'
  | 'holiday'
  | 'duties'
  | 'ai';

export type DraftQuestion = { code: DraftQuestionCode; text: string | null };

/**
 * JobViews.JobDraftView: the job-post assistant's draft (M3-5, POST /api/v1/employer/jobs/drafts). source "AI" (the
 * model wrote it) or "TEMPLATE" (no AI right now: a simple draft made from the sentence). Nothing is saved: "Use this
 * draft" fills the form, and the employer checks every step before publishing.
 */
export type JobDraft = {
  source: 'AI' | 'TEMPLATE';
  titleBn: string | null;
  titleEn: string | null;
  descriptionBn: string | null;
  descriptionEn: string | null;
  occupation: string | null;
  jobType: JobType | null;
  shift: Shift | null;
  openings: number | null;
  wageMin: number | null;
  wageMax: number | null;
  wagePeriod: WagePeriod | null;
  /** "08:00-18:00". */
  hours: string | null;
  areaName: string | null;
  skills: { en: string; bn: string }[];
  requiredDocuments: string[];
  benefits: string[];
  questions: DraftQuestion[];
  findings: Finding[];
  /** A rule that stops a post (asking for money, …) was hit: the draft can't be used as it is. */
  blocked: boolean;
};

/**
 * TrustViews.ScreeningView: why the employer's own post is held back or blocked (GET …/jobs/{id}/screening). With no
 * case, caseStatus is null and the findings are the rule checks on the post as it is now. The note is the admin's
 * reason, shown once the post was removed.
 */
export type Screening = {
  caseStatus: 'OPEN' | 'REMOVED' | 'DISMISSED' | null;
  screening: 'SCREENING' | 'REVIEW' | 'BLOCK' | null;
  findings: Finding[];
  decision: 'REMOVE_POST' | 'SUSPEND_EMPLOYER' | 'DISMISS' | null;
  note: string | null;
  reported: boolean;
};
