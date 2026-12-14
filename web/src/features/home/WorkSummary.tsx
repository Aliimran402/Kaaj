import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { ChevronRight } from 'lucide-react';
import { formatNumber } from '../../lib/format';
import { useDocumentCounts } from '../admin-documents/api';
import { useCaseCounts } from '../admin-trust/api';
import { useVerificationCounts } from '../admin-verification/api';
import { useApplicantCountsByJob } from '../applications/api';
import { useMyJobs } from '../employer-jobs/api';
import { useJobText } from '../employer-jobs/jobText';
import { JobStatusBadge } from '../employer-jobs/parts';

/** Counts belong to the review actions. A missing count must never look like an empty queue. */
export function ReviewSummary() {
  const { t, i18n } = useTranslation();
  const businesses = useVerificationCounts();
  const certificates = useDocumentCounts();
  const cases = useCaseCounts();
  const queues = [
    { to: '/admin/verification', name: t('nav.verification'), description: t('home.next.ADMIN.one'), count: businesses.data?.PENDING },
    { to: '/admin/documents', name: t('nav.documentReview'), description: t('home.next.ADMIN.two'), count: certificates.data?.NEEDS_REVIEW },
    { to: '/admin/cases', name: t('nav.cases'), description: t('home.next.ADMIN.three'), count: cases.data?.OPEN },
  ];
  return (
    <section aria-labelledby="review-heading">
      <h2 id="review-heading" className="section-title">{t('home.pending')}</h2>
      <ul className="job-list mt-3">
        {queues.map(({ to, name, description, count }) => (
          <li key={to}>
            <Link to={to} className="focus-ring flex items-center gap-3 rounded-panel p-4 hover:bg-brand-soft sm:px-5">
              <span className="flex-1">
                <span className="block font-bold text-ink">{name}</span>{' '}
                <span className="mt-1 block text-sm text-muted">{description}</span>
              </span>
              {count != null && <span className="text-lg font-bold text-brand">{formatNumber(count, i18n.language)}</span>}
              <ChevronRight aria-hidden className="size-5 text-muted" />
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

/** Keep the employer one tap from new applicants, using the same queries as My jobs. */
export function RecentPosts() {
  const { t, i18n } = useTranslation();
  const text = useJobText();
  const posts = useMyJobs(null, '');
  const counts = useApplicantCountsByJob();
  const jobs = posts.data?.pages[0]?.items.slice(0, 4) ?? [];
  if (!jobs.length) return null;
  return (
    <section aria-labelledby="recent-heading">
      <h2 id="recent-heading" className="section-title">{t('home.recent')}</h2>
      <ul className="job-list mt-3">
        {jobs.map((job) => {
          const applicants = counts.data?.find((item) => item.jobId === job.id);
          const to = `/employer/jobs/${job.id}`;
          return (
            <li key={job.id} className="flex flex-wrap items-center justify-between gap-2 px-4 py-3 sm:px-5">
              <div>
                <Link to={to} className="focus-ring inline-flex min-h-touch items-center rounded font-bold text-ink hover:text-brand">
                  {text.title(job)}
                </Link>
                <div className="flex flex-wrap items-center gap-2 text-sm text-muted">
                  <JobStatusBadge status={job.status} reason={job.statusReason} />
                  {text.place(job)}
                </div>
              </div>
              {applicants && applicants.applicants > 0 && (
                <Link to={to + '/applicants'} className="focus-ring inline-flex min-h-touch items-center gap-1 rounded font-semibold text-brand">
                  {t('home.reviewApplicants', { number: formatNumber(applicants.applicants, i18n.language) })}
                  <ChevronRight aria-hidden className="size-4" />
                </Link>
              )}
            </li>
          );
        })}
      </ul>
    </section>
  );
}
