import type { CaseDecision, Finding } from '../../lib/trust';
import type { JobStatus } from '../employer-jobs/types';
import type { ReportReason } from '../jobs/api';
import type { WagePeriod } from '../seeker-profile/types';

// Model: the moderation queue's data (M3-6), matching the server's view records (TrustViews.java).

export const CASE_STATUSES = ['OPEN', 'REMOVED', 'DISMISSED'] as const;
export type CaseStatus = (typeof CASE_STATUSES)[number];

/** SCREENING: the rule checks or the AI check flagged the post; REPORT: job seekers reported it. */
export type CaseSource = 'SCREENING' | 'REPORT';

/** TrustViews.CaseSummary: a row in the queue. codes: the BLOCK and REVIEW findings, for the badges. */
export type CaseSummary = {
  id: string;
  subjectType: 'JOB';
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

/** TrustViews.CaseDetail: one case with everything the moderator needs. */
export type CaseDetail = Omit<CaseSummary, 'jobTitleBn' | 'jobTitleEn' | 'employerName' | 'jobStatus' | 'codes'> & {
  note: string | null;
  findings: Finding[];
  aiAssessment: ScamAssessment | null;
  job: JobBrief | null;
  employer: EmployerBrief | null;
  reports: ReportView[];
};
