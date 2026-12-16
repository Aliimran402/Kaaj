import { BriefcaseBusiness, ChevronRight, Clock, MapPin } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { VerifiedBadge } from '../../components/VerificationBadges';
import { useJobText } from '../employer-jobs/jobText';
import { OccupationIcon } from './OccupationIcon';
import { useSearchText } from './searchText';
import type { JobSummary } from './types';

type JobResultCardProps = {
  job: JobSummary;
  /** Leave the leading edge clear for the title in the narrow homepage carousel. */
  inSlider?: boolean;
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
export function JobResultCard({ job, link = true, inSlider, action, badges, footer }: JobResultCardProps) {
  const { t } = useTranslation();
  const text = useJobText();
  const searchText = useSearchText();
  const title = text.title(job);
  const wage = text.wage(job);
  const place = text.place(job);
  const distance = job.distanceKm != null ? searchText.distance(job.distanceKm) : null;
  const posted = searchText.posted(job.publishedAt);
  return (
    <article className="group @container relative p-4 has-[a]:hover:bg-brand-soft/40 has-[:focus-visible]:bg-brand-soft/60 motion-safe:transition-colors max-[24rem]:px-3 sm:p-6">
      <div className="job-summary">
        <div className="flex items-center gap-3 [grid-area:identity] @min-[36rem]:gap-4">
          {!inSlider && <OccupationIcon code={job.occupation} />}
          <div>
            <h3 className="text-lg font-bold text-ink @min-[36rem]:text-xl">
              {link ? (
                <Link
                  to={`/jobs/${job.id}`}
                  className="focus-ring rounded after:absolute after:inset-0 after:content-[''] group-hover:text-brand"
                >
                  {title}
                </Link>
              ) : title}
            </h3>
            <p className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-muted">
              {inSlider ? (
                <Link to={`/businesses/${job.employer.id}`}
                  className="focus-ring relative z-10 rounded font-medium text-brand underline decoration-brand/40 underline-offset-4 hover:decoration-brand">
                  {job.employer.name}
                </Link>
              ) : <span>{job.employer.name}</span>}
              <VerifiedBadge verified={job.employer.verified} />
            </p>
            {badges && <div className="mt-2 flex flex-wrap gap-1.5">{badges}</div>}
          </div>
        </div>
        <div className="flex flex-wrap items-center justify-between gap-x-1 gap-y-1 [grid-area:pay] @min-[36rem]:flex-col @min-[36rem]:items-end @min-[36rem]:text-right">
          <p className="font-bold text-brand @min-[22rem]:text-lg">{wage ?? t('employerJobs.facts.noWage')}</p>
          {posted && <p className="text-xs text-muted">{posted}</p>}
        </div>
        <div className="flex flex-col gap-x-6 gap-y-1.5 text-[.875rem] text-muted [grid-area:schedule] @min-[22rem]:text-sm @min-[36rem]:@max-[60rem]:flex-row @min-[36rem]:@max-[60rem]:flex-wrap">
          {(place || distance) && (
            <p className="flex items-center gap-2 font-medium text-ink">
              <MapPin aria-hidden className="size-4 shrink-0 text-muted" />
              <span>
                {place}
                {place && distance && ' · '}
                {distance && <span className="font-semibold">{distance}</span>}
              </span>
            </p>
          )}
          <p className="flex flex-wrap items-center gap-x-2 gap-y-1.5 @min-[22rem]:gap-x-3">
            <span className="flex items-center gap-1 @min-[22rem]:gap-1.5">
              <BriefcaseBusiness aria-hidden className="size-4" />
              {t(`seekerProfile.jobTypes.${job.jobType}`)}
            </span>
            <span className="flex items-center gap-1 @min-[22rem]:gap-1.5">
              <Clock aria-hidden className="size-4" />
              {text.shift(job)}
            </span>
          </p>
        </div>
        {action ? <div className="relative z-10 max-w-32 [grid-area:action]">{action}</div> : inSlider ? (
          <OccupationIcon code={job.occupation} compact />
        ) : link && (
          <ChevronRight aria-hidden className="size-5 self-center text-muted [grid-area:action] group-hover:text-brand motion-safe:transition-transform motion-safe:group-hover:translate-x-0.5" />
        )}
      </div>
      {footer}
    </article>
  );
}

/** Grey cards in the shape of job cards, while the first results load. */
export function JobCardSkeletons({ count = 3 }: { count?: number }) {
  return (
    <ul aria-hidden className="job-list">
      {Array.from({ length: count }, (_, index) => (
        <li key={index} className="@container p-4 sm:p-6">
          <div className="job-summary animate-pulse">
            <div className="space-y-3 [grid-area:identity]">
              <div className="h-6 w-3/4 rounded bg-brand-soft" />
              <div className="h-5 w-1/2 rounded bg-page" />
            </div>
            <div className="h-6 w-2/3 rounded bg-brand-soft [grid-area:pay] @min-[36rem]:justify-self-end" />
            <div className="space-y-3 [grid-area:schedule]">
              <div className="h-5 w-1/2 rounded bg-page" />
              <div className="h-5 w-3/4 rounded bg-page" />
            </div>
          </div>
        </li>
      ))}
    </ul>
  );
}
