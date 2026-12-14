import { ArrowLeft, ExternalLink } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate, useParams } from 'react-router';
import { FindingList } from '../../components/FindingList';
import { MapPicker } from '../../components/MapPicker';
import { Alert, Badge, Card, Container, ErrorAlert, PageBanner, Spinner, TextLink } from '../../components/ui';
import { formatDate, formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { ApplicantsCard } from '../applications/ApplicantsCard';
import { useJob, useJobScreening } from './api';
import { JobActions } from './JobActions';
import { JobDeadline } from './JobDeadline';
import { noticeTone, type Notice } from './notices';
import { JobDates, JobFacts, JobRequirements, JobStatusBadge } from './parts';
import { useJobText } from './jobText';
import type { Job } from './types';

const DAY = 24 * 60 * 60 * 1000;

/** View: one of the employer's posts, how it stands (live, paused, closed, waiting) and what can be done with it. */
export function JobDetailPage() {
  const { t } = useTranslation();
  const { id } = useParams();
  const job = useJob(id);
  const text = useJobText();
  usePageTitle(job.data ? text.title(job.data) : t('employerJobs.detail.title'));

  if (job.isPending) return <Spinner />;
  if (job.isError) {
    return (
      <Container className="space-y-4 py-8">
        <ErrorAlert error={job.error} />
        <TextLink to="/employer/jobs">{t('employerJobs.backToList')}</TextLink>
      </Container>
    );
  }
  return <JobDetail key={job.data.id} job={job.data} />;
}

function JobDetail({ job }: { job: Job }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const navigate = useNavigate();
  const location = useLocation();
  const text = useJobText();
  const [notice, setNotice] = useState<Notice | null>((location.state as { notice?: Notice } | null)?.notice ?? null);
  const description = text.description(job);
  const [now] = useState(() => Date.now()); // when the page opened
  // Whole days left, counted up: a post that closes in 3 hours has "1 day left".
  const daysLeft =
    job.status === 'PUBLISHED' && job.expiresAt
      ? Math.max(0, Math.ceil((new Date(job.expiresAt).getTime() - now) / DAY))
      : null;

  return (
    <>
      <PageBanner title={text.title(job)}>
        <div className="mt-3 flex flex-wrap items-center gap-2">
          <JobStatusBadge status={job.status} reason={job.statusReason} />
          {job.awaitingVerification && <Badge tone="warning">{t('employerJobs.awaitingBadge')}</Badge>}
          <span className="text-sm text-muted">
            <JobDates job={job} />
          </span>
        </div>
      </PageBanner>
      <Container className="grid gap-6 py-8 sm:py-10 lg:grid-cols-[minmax(0,1fr)_22rem] lg:items-start">
        <div className="space-y-4">
          <Link
            to="/employer/jobs"
            className="focus-ring inline-flex min-h-11 items-center gap-2 rounded text-sm font-semibold text-brand"
          >
            <ArrowLeft aria-hidden className="size-4" />
            {t('employerJobs.backToList')}
          </Link>
          {notice && (
            <Alert tone={noticeTone(notice)}>
              <p>{t(`employerJobs.notices.${notice}`)}</p>
            </Alert>
          )}
          {(job.status === 'IN_REVIEW' || job.status === 'BLOCKED') && <ScreeningCard job={job} />}
          <Card className="space-y-6">
            <JobFacts job={job} />
            {description && (
              <section>
                <h2 className="font-bold text-ink">{t('employerJobs.detail.description')}</h2>
                <p className="mt-2 whitespace-pre-line text-ink">{description}</p>
              </section>
            )}
            <JobRequirements job={job} />
            {!job.remote && job.latitude != null && job.longitude != null && (
              <section>
                <h2 className="mb-2 font-bold text-ink">{t('employerJobs.detail.map')}</h2>
                <MapPicker value={{ lat: job.latitude, lng: job.longitude }} readOnly height={220} />
              </section>
            )}
          </Card>
        </div>

        <aside className="space-y-4 lg:sticky lg:top-6">
          <Card className="space-y-4">
            <h2 className="font-bold text-ink">{t('employerJobs.detail.statusTitle')}</h2>
            <p className="text-sm text-ink">
              <StatusText job={job} />
            </p>
            {daysLeft != null && (
              <p className="text-sm font-semibold text-brand">
                {t('employerJobs.detail.daysLeft', { count: daysLeft, days: formatNumber(daysLeft, language) })}
              </p>
            )}
            {job.awaitingVerification && <TextLink to="/employer/profile">{t('employerJobs.form.openProfile')}</TextLink>}
            <dl className="space-y-2 text-sm">
              {job.publishedAt && (
                <div className="flex justify-between gap-3">
                  <dt className="text-muted">{t('employerJobs.detail.publishedAt')}</dt>
                  <dd className="text-ink">{formatDate(job.publishedAt, language)}</dd>
                </div>
              )}
              <div className="flex justify-between gap-3">
                <dt className="text-muted">{t('employerJobs.detail.createdAt')}</dt>
                <dd className="text-ink">{formatDate(job.createdAt, language)}</dd>
              </div>
            </dl>
            <JobActions
              job={job}
              onDone={setNotice}
              onDeleted={() => void navigate('/employer/jobs', { state: { notice: 'deleted' satisfies Notice } })}
            />
            {job.status === 'PUBLISHED' && (
              <Link
                to={`/jobs/${job.id}`}
                className="focus-ring inline-flex min-h-11 items-center gap-2 rounded text-sm font-semibold text-brand underline underline-offset-2"
              >
                <ExternalLink aria-hidden className="size-4" />
                {t('employerJobs.detail.publicPage')}
              </Link>
            )}
          </Card>
          {job.publishedAt && <ApplicantsCard jobId={job.id} />}
          {job.allowedActions.includes('EDIT') && <JobDeadline job={job} onDone={setNotice} />}
        </aside>
      </Container>
    </>
  );
}

/** One sentence on what the status means for job seekers. */
function StatusText({ job }: { job: Job }) {
  const { t } = useTranslation();
  const text = useJobText();
  const date = text.lastDay(job);
  if (job.awaitingVerification) return <>{t('employerJobs.detail.explain.AWAITING')}</>;
  switch (job.status) {
    case 'DRAFT':
      return <>{t('employerJobs.detail.explain.DRAFT')}</>;
    case 'IN_REVIEW':
      if (job.statusReason === 'SCREENING') return <>{t('employerJobs.detail.explain.SCREENING')}</>;
      if (job.statusReason === 'REPORTED') return <>{t('employerJobs.detail.explain.REPORTED')}</>;
      return <>{t('employerJobs.detail.explain.IN_REVIEW')}</>;
    case 'PUBLISHED':
      return <>{t('employerJobs.detail.explain.PUBLISHED', { date })}</>;
    case 'PAUSED':
      return <>{t('employerJobs.detail.explain.PAUSED', { date })}</>;
    case 'CLOSED':
      return job.statusReason === 'EXPIRED' ? (
        <>{t('employerJobs.detail.explain.EXPIRED')}</>
      ) : (
        <>{t('employerJobs.detail.explain.CLOSED')}</>
      );
    case 'BLOCKED':
      if (job.statusReason === 'REMOVED') return <>{t('employerJobs.detail.explain.REMOVED')}</>;
      if (job.statusReason === 'EMPLOYER_SUSPENDED') return <>{t('employerJobs.detail.explain.EMPLOYER_SUSPENDED')}</>;
      return <>{t('employerJobs.detail.explain.BLOCKED')}</>;
  }
}

/** Why scam screening (M3-6) holds the post back or blocked it, in plain words, and an admin's note on a removal. */
function ScreeningCard({ job }: { job: Job }) {
  const { t } = useTranslation();
  const screening = useJobScreening(job);
  if (screening.isPending) return null;
  if (screening.isError) return <ErrorAlert error={screening.error} />;
  // What the assistant took out of a draft is no reason to hold a post back
  const findings = screening.data.findings.filter((finding) => finding.kind !== 'REMOVED');
  const note = screening.data.note;
  if (findings.length === 0 && !note) return null;
  return (
    <Card className="space-y-3">
      <h2 className="font-bold text-ink">{t('employerJobs.screening.title')}</h2>
      <FindingList findings={findings} />
      {note && (
        <Alert tone="error">
          <p className="font-semibold">{t('employerJobs.screening.note')}</p>
          <p>{note}</p>
        </Alert>
      )}
      <p className="text-sm text-muted">
        {t(job.status === 'BLOCKED' ? 'employerJobs.screening.blockedHelp' : 'employerJobs.screening.reviewHelp')}
      </p>
    </Card>
  );
}
