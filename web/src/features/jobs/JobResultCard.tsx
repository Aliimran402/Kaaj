import { BriefcaseBusiness, CalendarDays, Clock, MapPin } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { VerifiedBadge } from '../../components/VerificationBadges';
import { useJobText } from '../employer-jobs/jobText';
import { useSearchText } from './searchText';
import type { JobSummary } from './types';

type JobResultCardProps = {
  job: JobSummary;
  /** false for a post that can't be opened any more (a closed saved job): the title is then plain text. */
  link?: boolean;
  /** Top right, above the link: the save button. */
  action?: ReactNode;
  /** Under the title: badges such as "Closed". */
  badges?: ReactNode;
  /** At the bottom: a note such as when it was saved. */
  footer?: ReactNode;
};

/**
 * View: a post as a job card, for search results, saved jobs and the feed (M3-1): the title in the current language,
 * the employer with the "Verified" badge, the wage in taka, the place and distance, the job type, the shift and when it
 * was posted. The whole card opens the job page (the title is the link; it covers the card).
 */
export function JobResultCard({ job, link = true, action, badges, footer }: JobResultCardProps) {
  const { t } = useTranslation();
  const text = useJobText();
  const searchText = useSearchText();
  const title = text.title(job);
  const wage = text.wage(job);
  const place = text.place(job);
  const distance = job.distanceKm != null ? searchText.distance(job.distanceKm) : null;
  const posted = searchText.posted(job.publishedAt);
  return (
    <article className="relative rounded-2xl border border-line bg-white p-4 shadow-[0_1px_2px_rgba(16,24,40,0.04)] transition-colors hover:border-brand/40 sm:p-5">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h3 className="text-lg font-bold break-words text-ink">
            {link ? (
              <Link
                to={`/jobs/${job.id}`}
                className="focus-ring rounded after:absolute after:inset-0 after:rounded-2xl after:content-[''] hover:text-brand"
              >
                {title}
              </Link>
            ) : (
              title
            )}
          </h3>
          <p className="mt-0.5 flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-muted">
            <span className="break-words">{job.employer.name}</span>
            <VerifiedBadge verified={job.employer.verified} />
          </p>
        </div>
        {action && <div className="relative z-10 shrink-0">{action}</div>}
      </div>
      {badges && <div className="mt-2 flex flex-wrap gap-1.5">{badges}</div>}
      <p className="mt-3 text-xl font-bold text-brand">{wage ?? t('employerJobs.facts.noWage')}</p>
      <ul className="mt-3 flex flex-wrap gap-x-4 gap-y-1.5 text-sm text-muted">
        {(place || distance) && (
          <li className="flex items-center gap-1.5">
            <MapPin aria-hidden className="size-4 shrink-0" />
            <span>
              {place}
              {place && distance && ' · '}
              {distance && <span className="font-semibold text-ink">{distance}</span>}
            </span>
          </li>
        )}
        <li className="flex items-center gap-1.5">
          <BriefcaseBusiness aria-hidden className="size-4 shrink-0" />
          {t(`seekerProfile.jobTypes.${job.jobType}`)}
        </li>
        <li className="flex items-center gap-1.5">
          <Clock aria-hidden className="size-4 shrink-0" />
          {text.shift(job)}
        </li>
        {posted && (
          <li className="flex items-center gap-1.5">
            <CalendarDays aria-hidden className="size-4 shrink-0" />
            {posted}
          </li>
        )}
      </ul>
      {footer}
    </article>
  );
}

/** Grey cards in the shape of job cards, while the first results load. */
export function JobCardSkeletons({ count = 3 }: { count?: number }) {
  return (
    <ul aria-hidden className="space-y-3">
      {Array.from({ length: count }, (_, index) => (
        <li key={index} className="rounded-2xl border border-line bg-white p-4 sm:p-5">
          <div className="animate-pulse space-y-3 motion-reduce:animate-none">
            <div className="h-5 w-2/3 rounded bg-page" />
            <div className="h-4 w-1/3 rounded bg-page" />
            <div className="h-6 w-2/5 rounded bg-brand-soft" />
            <div className="flex gap-3">
              <div className="h-4 w-24 rounded bg-page" />
              <div className="h-4 w-20 rounded bg-page" />
              <div className="h-4 w-28 rounded bg-page" />
            </div>
          </div>
        </li>
      ))}
    </ul>
  );
}
