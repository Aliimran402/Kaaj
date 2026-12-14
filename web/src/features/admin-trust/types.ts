import type { CaseDecision, Finding } from '../../lib/trust';
import type { JobStatus } from '../employer-jobs/types';
import type { ReportReason } from '../jobs/api';
import type { WagePeriod } from '../seeker-profile/types';

// Model: the moderation queue's data (M3-6), matching the server's view records (TrustViews.java).

export const CASE_STATUSES = ['OPEN', 'REMOVED', 'DISMISSED'] as const;
export type CaseStatus = (typeof CASE_STATUSES)[number];

/** SCREENING: the rule checks or the AI check flagged the post; REPORT: someone reported it. */
export type CaseSource = 'SCREENING' | 'REPORT';

/** JOB: a job post (M3-6); MESSAGE: a chat message the other person reported (M3-4). */
export type CaseSubject = 'JOB' | 'MESSAGE';

/**
 * TrustViews.CaseSummary: a row in the queue. codes: the BLOCK and REVIEW findings, for the badges. For a message,
 * the job fields name the job the chat is about and messagePreview is the start of the message.
 */
export type CaseSummary = {
  id: string;
  subjectType: CaseSubject;
  subjectId: string;
  source: CaseSource;
  /** What screening decided: REVIEW (held for an admin) or BLOCK; null for a case opened by reports. */
  screening: 'REVIEW' | 'BLOCK' | null;
  reportCount: number;
  status: CaseStatus;
  decision: CaseDecision | null;
  jobTitleBn: string | null;
  jobTitleEn: string | null;
  employerName: string | null;
  jobStatus: JobStatus | null;
  codes: string[];
  createdAt: string;
  decidedAt: string | null;
  messagePreview: string | null;
};

/** ScamAssessment.java: the optional AI check's answer. It never blocks a post: an admin decides. */
export type ScamAssessment = {
  risk: 'LOW' | 'MEDIUM' | 'HIGH' | null;
  asksApplicantsForMoney: boolean | null;
  movesContactOffPlatform: boolean | null;
  overseasJob: boolean | null;
  licenceNumber: string | null;
  redFlags: string[] | null;
  reasonForModerator: string | null;
};

export type JobBrief = {
  id: string;
  titleBn: string;
  titleEn: string;
  descriptionBn: string | null;
  descriptionEn: string | null;
  wageMin: number | null;
  wageMax: number | null;
  wagePeriod: WagePeriod | null;
  hours: string | null;
  areaName: string | null;
  status: JobStatus;
  statusReason: string | null;
};

/** ownerActive: false once the employer's account is suspended. */
export type EmployerBrief = { id: string; name: string; verified: boolean; ownerEmail: string | null; ownerActive: boolean };

/** A report as the moderator sees it. Who sent it is never shown. */
export type ReportView = { reason: ReportReason; details: string | null; createdAt: string };

/** One side of a chat. active: false once suspended. */
export type PersonBrief = { userId: string; email: string | null; role: 'EMPLOYER' | 'SEEKER'; active: boolean };

/** An earlier message of the chat. fromSender: the reported message's sender wrote it. */
export type ContextLine = { fromSender: boolean; body: string; removed: boolean; createdAt: string };

/** The reported message, its two people, the job the chat is about and up to five earlier messages, oldest first. */
export type MessageBrief = {
  id: string;
  body: string;
  masked: boolean;
  removed: boolean;
  createdAt: string;
  sender: PersonBrief;
  recipient: PersonBrief;
  jobTitleBn: string | null;
  jobTitleEn: string | null;
  before: ContextLine[];
};

/** TrustViews.CaseDetail: one case with everything the moderator needs. A message case has message, not job. */
export type CaseDetail = Omit<
  CaseSummary,
  'jobTitleBn' | 'jobTitleEn' | 'employerName' | 'jobStatus' | 'codes' | 'messagePreview'
> & {
  note: string | null;
  findings: Finding[];
  aiAssessment: ScamAssessment | null;
  job: JobBrief | null;
  employer: EmployerBrief | null;
  reports: ReportView[];
  message: MessageBrief | null;
};
