import {
  Award,
  Banknote,
  BriefcaseBusiness,
  CalendarDays,
  Clock,
  FileBadge,
  MapPin,
  Tag,
  Users,
  type LucideIcon,
} from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { VerifiedBadge } from '../../components/VerificationBadges';
import { Badge, type BadgeTone } from '../../components/ui';
import { formatDate } from '../../lib/format';
import { useJobText } from './jobText';
import type { Job, JobContent, JobStatus, StatusReason } from './types';

// Views shared by the employer's pages and the public job page: the texts built from a post, the facts list, the
// requirements and the card.

const STATUS_TONE: Record<JobStatus, BadgeTone> = {
  DRAFT: 'neutral',
  IN_REVIEW: 'warning',
  PUBLISHED: 'success',
  PAUSED: 'warning',
  CLOSED: 'neutral',
  BLOCKED: 'danger',
};

/** Scam screening's reasons (M3-6): the badge says why a post is held back or blocked. */
const SCREENING_REASONS = [
  'SCREENING',
  'SCREENING_REVIEW',
  'REPORTED',
  'SCREENING_BLOCKED',
  'REMOVED',
  'EMPLOYER_SUSPENDED',
] as const;
type ScreeningReason = (typeof SCREENING_REASONS)[number];

function isScreeningReason(reason: StatusReason | null | undefined): reason is ScreeningReason {
  return (SCREENING_REASONS as readonly (string | null | undefined)[]).includes(reason);
}

export function JobStatusBadge({ status, reason }: { status: JobStatus; reason?: StatusReason | null }) {
  const { t } = useTranslation();
  const label =
    (status === 'IN_REVIEW' || status === 'BLOCKED') && isScreeningReason(reason)
      ? t(`employerJobs.reasonBadge.${reason}`)
      : t(`employerJobs.status.${status}`);
  return <Badge tone={STATUS_TONE[status]}>{label}</Badge>;
}

function Fact({ icon: Icon, label, children }: { icon: LucideIcon; label: string; children: ReactNode }) {
  return (
    <div className="flex items-start gap-3">
      <span className="mt-1 shrink-0 text-brand">
        <Icon aria-hidden className="size-5" />
      </span>
      <div className="min-w-0">
        <dt className="text-xs text-muted">{label}</dt>
        <dd className="font-semibold break-words text-ink">{children}</dd>
      </div>
    </div>
  );
}

/** Wage, openings, category, job type, shift and hours, place and experience, as a list of facts. */
export function JobFacts({ job, summaryShown = false }: { job: JobContent; summaryShown?: boolean }) {
  const { t } = useTranslation();
  const text = useJobText();
  const wage = text.wage(job);
  return (
    <dl className="grid gap-x-4 gap-y-4 sm:grid-cols-2">
      {!summaryShown && (
        <Fact icon={Banknote} label={t('employerJobs.facts.wage')}>
          {wage ?? t('employerJobs.facts.noWage')}
        </Fact>
      )}
      <Fact icon={Users} label={t('employerJobs.facts.openings')}>
        {text.openings(job.openings)}
      </Fact>
      {job.occupation && (
        <Fact icon={Tag} label={t('employerJobs.facts.category')}>
          {text.occupation(job.occupation)}
        </Fact>
      )}
      <Fact icon={BriefcaseBusiness} label={t('employerJobs.facts.jobType')}>
        {t(`seekerProfile.jobTypes.${job.jobType}`)}
      </Fact>
      <Fact icon={Clock} label={t('employerJobs.facts.shift')}>
        {text.shift(job)}
      </Fact>
      {!summaryShown && (
        <Fact icon={MapPin} label={t('employerJobs.facts.place')}>
          {text.place(job) || t('common.notSet')}
        </Fact>
      )}
      <Fact icon={Award} label={t('employerJobs.facts.experience')}>
        {text.experience(job.minExperienceYears)}
      </Fact>
    </dl>
  );
}

/** The skills and the licences or certificates the employer asks for. Nothing when there are none. */
export function JobRequirements({ job }: { job: Pick<JobContent, 'skills' | 'requiredDocuments'> }) {
  const { t } = useTranslation();
  const text = useJobText();
  if (job.skills.length === 0 && job.requiredDocuments.length === 0) return null;
  return (
    <div className="space-y-4">
      {job.skills.length > 0 && (
        <div>
          <h3 className="text-sm font-semibold text-ink">{t('employerJobs.facts.skills')}</h3>
          <ul className="mt-2 flex flex-wrap gap-2">
            {job.skills.map((skill) => (
              <li key={skill} className="rounded-lg border border-line bg-page px-3 py-1 text-sm text-ink">
                {skill}
              </li>
            ))}
          </ul>
        </div>
      )}
      {job.requiredDocuments.length > 0 && (
        <div>
          <h3 className="text-sm font-semibold text-ink">{t('employerJobs.facts.documents')}</h3>
          <ul className="mt-2 space-y-1.5">
            {job.requiredDocuments.map((code) => (
              <li key={code} className="flex items-center gap-2 text-sm text-ink">
                <FileBadge aria-hidden className="size-4 shrink-0 text-brand" />
                {text.document(code)}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}

/**
 * A post as a job card: title, employer with the "Verified" badge, wage, place, type and shift. Used for the preview
 * in the form; job search (M2-1) can show the same card.
 */
export function JobCard({ job, badges }: { job: JobContent; badges?: ReactNode }) {
  const { t } = useTranslation();
  const text = useJobText();
  const wage = text.wage(job);
  const place = text.place(job);
  const lastDay = text.lastDay(job);
  return (
    <article className="rounded-2xl border border-line bg-white p-4 shadow-[0_1px_2px_rgba(16,24,40,0.04)]">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <h3 className="min-w-0 text-lg font-bold break-words text-ink">{text.title(job) || t('employerJobs.untitled')}</h3>
        {badges}
      </div>
      {job.employer && (
        <p className="mt-1 flex flex-wrap items-center gap-2 text-sm text-muted">
          {job.employer.name}
          <VerifiedBadge verified={job.employer.verified} />
        </p>
      )}
      <p className="mt-3 text-xl font-bold text-brand">{wage ?? t('employerJobs.facts.noWage')}</p>
      <ul className="mt-3 flex flex-wrap gap-x-4 gap-y-1.5 text-sm text-muted">
        {place && (
          <li className="flex items-center gap-1.5">
            <MapPin aria-hidden className="size-4" />
            {place}
          </li>
        )}
        <li className="flex items-center gap-1.5">
          <BriefcaseBusiness aria-hidden className="size-4" />
          {t(`seekerProfile.jobTypes.${job.jobType}`)}
        </li>
        <li className="flex items-center gap-1.5">
          <Clock aria-hidden className="size-4" />
          {text.shift(job)}
        </li>
        <li className="flex items-center gap-1.5">
          <Users aria-hidden className="size-4" />
          {text.openings(job.openings)}
        </li>
        {lastDay && (
          <li className="flex items-center gap-1.5">
            <CalendarDays aria-hidden className="size-4" />
            {t('employerJobs.facts.applyBy', { date: lastDay })}
          </li>
        )}
      </ul>
    </article>
  );
}

/** The date that matters in the post's status: when it closes, when it closed, or when it was saved. */
export function JobDates({ job }: { job: Job }) {
  const { t, i18n } = useTranslation();
  const text = useJobText();
  const language = i18n.resolvedLanguage ?? 'bn';
  if ((job.status === 'PUBLISHED' || job.status === 'PAUSED') && job.expiresAt) {
    return <>{t('employerJobs.dates.closesOn', { date: text.lastDay(job) })}</>;
  }
  if (job.status === 'CLOSED' && job.closedAt) {
    const key = job.statusReason === 'EXPIRED' ? 'employerJobs.dates.expiredOn' : 'employerJobs.dates.closedOn';
    return <>{t(key, { date: formatDate(job.closedAt, language) })}</>;
  }
  return <>{t('employerJobs.dates.savedOn', { date: formatDate(job.updatedAt, language) })}</>;
}
