import { CalendarClock, Check, MapPin, MessageSquareText, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Badge, type BadgeTone } from '../../components/ui';
import { formatDate, formatDay } from '../../lib/format';
import { PROGRESS, type ApplicationStatus, type Interview, type Step } from './types';

// View pieces shared by the job page, "My applications" and the employer's applicants.

const TONE: Record<ApplicationStatus, BadgeTone> = {
  APPLIED: 'brand',
  VIEWED: 'brand',
  SHORTLISTED: 'warning',
  INTERVIEWED: 'warning',
  HIRED: 'success',
  NOT_SELECTED: 'danger',
  WITHDRAWN: 'neutral',
};

export function ApplicationStatusBadge({ status }: { status: ApplicationStatus }) {
  const { t } = useTranslation();
  return <Badge tone={TONE[status]}>{t(`applications.status.${status}`)}</Badge>;
}

/** The steps since the last time the person applied (applying again after withdrawing starts a new round). */
function currentRound(steps: readonly Step[]): Step[] {
  let start = 0;
  steps.forEach((step, index) => {
    if (step.status === 'APPLIED') start = index;
  });
  return steps.slice(start);
}

/**
 * The road to the job: Applied → Viewed → Shortlisted → Interviewed → Hired, with the steps reached filled in. "Not
 * selected" and "Withdrawn" end the road where it stopped. A step the employer skipped (hired straight after the
 * shortlist) stays empty.
 */
export function StatusTracker({ steps, status }: { steps: readonly Step[]; status: ApplicationStatus }) {
  const { t } = useTranslation();
  const reached = new Set(currentRound(steps).map((step) => step.status));
  const ended = status === 'NOT_SELECTED' || status === 'WITHDRAWN';
  const lastReached = PROGRESS.reduce((last, step, index) => (reached.has(step) ? index : last), 0);
  const shown = ended ? PROGRESS.slice(0, lastReached + 1) : PROGRESS;
  return (
    <ol className="flex flex-col items-start gap-1 border-y border-line py-3 sm:flex-row sm:flex-wrap sm:items-center sm:gap-2" aria-label={t('applications.tracker')}>
      {shown.map((step, index) => {
        const done = reached.has(step);
        return (
          <li key={step} aria-current={status === step ? 'step' : undefined} className="flex items-center gap-1">
            {index > 0 && <span aria-hidden className={`hidden h-0.5 w-4 sm:block sm:w-6 ${done ? 'bg-brand' : 'bg-line-strong'}`} />}
            <span
              className={`inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs font-semibold ${
                status === step ? 'bg-brand text-white' : done ? 'text-success' : 'text-muted'
              }`}
            >
              {done ? <Check aria-hidden className="size-4" /> : <span aria-hidden className="mx-0.5 size-3 rounded-full border border-field" />}
              {t(`applications.status.${step}`)}
              <span className="sr-only">{done ? t('applications.reached') : t('applications.notReached')}</span>
            </span>
          </li>
        );
      })}
      {ended && (
        <li className="flex items-center gap-1">
          <span aria-hidden className="hidden h-0.5 w-4 sm:block bg-line-strong sm:w-6" />
          <span
            className={`inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs font-semibold ${
              status === 'NOT_SELECTED' ? 'bg-danger-soft text-danger' : 'bg-page text-muted'
            }`}
          >
            <X aria-hidden className="size-3" />
            {t(`applications.status.${status}`)}
          </span>
        </li>
      )}
    </ol>
  );
}

/** Every change with its date, the newest last; the employer's notes stand out. */
export function Timeline({ steps }: { steps: readonly Step[] }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  return (
    <ol className="space-y-2 border-l-2 border-line pl-4 text-sm">
      {steps.map((step, index) => (
        <li key={`${step.status}-${step.at}-${index}`} className="relative">
          <span aria-hidden className="absolute top-1.5 -left-[1.4rem] size-2.5 rounded-full border-2 border-white bg-brand" />
          <p className="text-ink">
            <span className="font-semibold">{t(`applications.status.${step.status}`)}</span>
            <span className="text-muted"> · {formatDate(step.at, language)}</span>
          </p>
          {step.interview && <InterviewDetails interview={step.interview} />}
          {step.note && <EmployerNote note={step.note} />}
        </li>
      ))}
    </ol>
  );
}

/** "10:30" → "10:30 AM" (in the current language), like a post's hours. */
function formatClock(time: string, language: string): string {
  const match = /^(\d{2}):(\d{2})/.exec(time);
  if (!match) return time;
  const format = new Intl.DateTimeFormat(language === 'en' ? 'en-US' : 'bn-BD', { hour: 'numeric', minute: '2-digit' });
  return format.format(new Date(2026, 0, 1, Number(match[1]), Number(match[2])));
}

/** M3-2: the day, time and place of an interview, as the employer sent them (Bangladesh time). */
export function InterviewDetails({ interview }: { interview: Interview }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  return (
    <div className="mt-1 space-y-1 rounded-lg border border-warning/30 bg-warning-soft p-2.5 text-sm text-ink">
      <p className="flex items-start gap-2 font-semibold">
        <CalendarClock aria-hidden className="mt-0.5 size-4 shrink-0 text-warning" />
        <span>
          {t('applications.mine.interview.title')}:{' '}
          {t('applications.mine.interview.when', {
            date: formatDay(interview.date, language),
            time: formatClock(interview.time, language),
          })}
        </span>
      </p>
      <p className="flex items-start gap-2">
        <MapPin aria-hidden className="mt-0.5 size-4 shrink-0 text-warning" />
        <span>
          <span className="sr-only">{t('applications.mine.interview.place')}: </span>
          {interview.place}
        </span>
      </p>
    </div>
  );
}

export function EmployerNote({ note }: { note: string }) {
  const { t } = useTranslation();
  return (
    <p className="mt-1 flex items-start gap-2 rounded-lg bg-brand-soft p-2.5 text-sm text-ink">
      <MessageSquareText aria-hidden className="mt-0.5 size-4 shrink-0 text-brand" />
      <span>
        <span className="sr-only">{t('applications.employerNote')}: </span>
        {note}
      </span>
    </p>
  );
}

