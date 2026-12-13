import { CalendarDays, Inbox, ListOrdered, MapPin, Plus, Search, Users } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router';
import { Alert, Badge, Button, ButtonLink, Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { useApplicantCountsByJob } from '../applications/api';
import type { JobCount } from '../applications/types';
import { useJobCounts, useMyJobs } from './api';
import { JobActions } from './JobActions';
import { noticeTone, type Notice } from './notices';
import { JobDates, JobStatusBadge } from './parts';
import { useJobText } from './jobText';
import { JOB_TABS, type Job, type JobTab } from './types';

/** View: "My jobs", the employer's posts newest first, by status, with what can be done with each. */
export function MyJobsPage() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  usePageTitle(t('employerJobs.list.title'));
  const location = useLocation();
  const [tab, setTab] = useState<JobTab>('ALL');
  const [text, setText] = useState('');
  const [query, setQuery] = useState('');
  const [notice, setNotice] = useState<Notice | null>((location.state as { notice?: Notice } | null)?.notice ?? null);
  const jobs = useMyJobs(tab === 'ALL' ? null : tab, query);
  const counts = useJobCounts();
  const applicants = useApplicantCountsByJob();
  const items = jobs.data?.pages.flatMap((page) => page.items) ?? [];
  const total = counts.data ? Object.values(counts.data).reduce((sum, count) => sum + count, 0) : 0;

  function search(event: FormEvent) {
    event.preventDefault();
    setQuery(text.trim());
  }

  return (
    <>
      <PageBanner title={t('employerJobs.list.title')} subtitle={t('employerJobs.list.subtitle')}>
        <ButtonLink to="/employer/jobs/new" size="lg" className="mt-5 w-full sm:w-auto">
          <Plus aria-hidden className="size-5" />
          {t('employerJobs.list.post')}
        </ButtonLink>
      </PageBanner>
      <Container className="space-y-4 py-8 sm:py-10">
        <div role="group" aria-label={t('employerJobs.list.tabsLabel')} className="flex gap-1 overflow-x-auto rounded-xl bg-white p-1">
          {JOB_TABS.map((name) => (
            <button
              key={name}
              type="button"
              aria-pressed={tab === name}
              onClick={() => {
                setTab(name);
                setNotice(null);
              }}
              className={`focus-ring min-h-11 shrink-0 rounded-lg px-3 text-sm font-semibold whitespace-nowrap transition-colors ${
                tab === name ? 'bg-brand-soft text-brand' : 'text-muted hover:text-ink'
              }`}
            >
              {t(`employerJobs.tabs.${name}`)}{' '}
              <span className="font-normal">
                ({formatNumber(name === 'ALL' ? total : (counts.data?.[name] ?? 0), language)})
              </span>
            </button>
          ))}
        </div>

        <form role="search" onSubmit={search} className="flex gap-2">
          <label htmlFor="job-search" className="sr-only">
            {t('employerJobs.list.search')}
          </label>
          <input
            id="job-search"
            type="search"
            value={text}
            onChange={(event) => setText(event.target.value)}
            placeholder={t('employerJobs.list.searchPlaceholder')}
            className="focus-ring block min-h-12 w-full min-w-0 rounded-lg border border-field bg-white px-3.5 text-base text-ink placeholder:text-muted/70"
          />
          <Button type="submit" variant="secondary" className="shrink-0">
            <Search aria-hidden className="size-4" />
            <span className="max-sm:sr-only">{t('employerJobs.list.search')}</span>
          </Button>
        </form>

        {notice && (
          <Alert tone={noticeTone(notice)}>
            <p>{t(`employerJobs.notices.${notice}`)}</p>
          </Alert>
        )}

        {jobs.isPending && <Spinner />}
        {jobs.isError && <ErrorAlert error={jobs.error} />}
        {jobs.isSuccess && items.length === 0 && (
          <Card className="flex flex-col items-center gap-3 py-12 text-center text-muted">
            <Inbox aria-hidden className="size-10" />
            <p>{t(query ? 'employerJobs.list.noMatch' : 'employerJobs.list.empty')}</p>
            {!query && tab === 'ALL' && (
              <ButtonLink to="/employer/jobs/new">
                <Plus aria-hidden className="size-4" />
                {t('employerJobs.list.post')}
              </ButtonLink>
            )}
          </Card>
        )}

        <ul className="space-y-3">
          {items.map((job) => (
            <li key={job.id}>
              <JobRow
                job={job}
                applicants={applicants.data?.find((count) => count.jobId === job.id)}
                onNotice={setNotice}
              />
            </li>
          ))}
        </ul>
        {jobs.hasNextPage && (
          <Button
            variant="ghost"
            className="w-full"
            loading={jobs.isFetchingNextPage}
            onClick={() => void jobs.fetchNextPage()}
          >
            {t('common.loadMore')}
          </Button>
        )}
      </Container>
    </>
  );
}

/**
 * One post: title, status, wage and the dates that matter, how many applied (M3-2, a link to the ranked applicants),
 * and the buttons for its status.
 */
function JobRow({
  job,
  applicants,
  onNotice,
}: {
  job: Job;
  applicants: JobCount | undefined;
  onNotice: (notice: Notice) => void;
}) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const text = useJobText();
  const wage = text.wage(job);
  const place = text.place(job);
  return (
    <Card className="space-y-3 p-4 sm:p-5">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <Link
          to={`/employer/jobs/${job.id}`}
          className="focus-ring min-w-0 rounded text-lg font-bold break-words text-ink hover:text-brand"
        >
          {text.title(job)}
        </Link>
        <span className="flex flex-wrap gap-1.5">
          <JobStatusBadge status={job.status} reason={job.statusReason} />
          {job.awaitingVerification && <Badge tone="warning">{t('employerJobs.awaitingBadge')}</Badge>}
        </span>
      </div>
      <p className="font-semibold text-brand">{wage ?? t('employerJobs.facts.noWage')}</p>
      <ul className="flex flex-wrap gap-x-4 gap-y-1 text-sm text-muted">
        {place && (
          <li className="flex items-center gap-1.5">
            <MapPin aria-hidden className="size-4" />
            {place}
          </li>
        )}
        <li className="flex items-center gap-1.5">
          <Users aria-hidden className="size-4" />
          {text.openings(job.openings)}
        </li>
        <li className="flex items-center gap-1.5">
          <CalendarDays aria-hidden className="size-4" />
          <JobDates job={job} />
        </li>
      </ul>
      {applicants && applicants.applicants > 0 ? (
        <Link
          to={`/employer/jobs/${job.id}/applicants`}
          className="focus-ring inline-flex min-h-11 flex-wrap items-center gap-2 rounded text-sm font-semibold text-brand hover:underline"
        >
          <ListOrdered aria-hidden className="size-4" />
          {t('applications.jobCounts.applicants', {
            count: applicants.applicants,
            number: formatNumber(applicants.applicants, language),
          })}
          {/* A space, so screen readers say "3 applicants 1 new" (the gap only shows it) */}{' '}
          {applicants.unopened > 0 && (
            <Badge>
              {t('applications.jobCounts.unopened', {
                count: applicants.unopened,
                number: formatNumber(applicants.unopened, language),
              })}
            </Badge>
          )}
        </Link>
      ) : (
        job.status === 'PUBLISHED' && <p className="text-sm text-muted">{t('applications.jobCounts.none')}</p>
      )}
      <JobActions job={job} onDone={onNotice} onDeleted={() => onNotice('deleted')} showOpen />
    </Card>
  );
}
