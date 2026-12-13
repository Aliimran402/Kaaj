import { Building, ChevronDown, MapPin, Search } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import { VerifiedBadge } from '../../components/VerificationBadges';
import { Alert, Button, ButtonLink, Card, Container, ErrorAlert, PageBanner, Spinner, TextLink } from '../../components/ui';
import { formatDate, formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { useJobText } from '../employer-jobs/jobText';
import { MessageButton } from '../messaging/MessageButton';
import { CHAT_OPEN_STATUSES } from '../messaging/types';
import { useApply, useMyApplicationCounts, useMyApplications, useWithdraw } from './api';
import { ApplicationStatusBadge, EmployerNote, InterviewDetails, StatusTracker, Timeline } from './parts';
import { latestInterview, latestNote } from './steps';
import { ACTIVE_STATUSES, APPLICATION_STATUSES, GROUPS, type Group, type MyApplication, type StatusCounts } from './types';

/** How many applications each tab holds, from the counts by status. */
function countOf(group: Group, counts: StatusCounts | undefined): number | null {
  if (!counts) return null;
  if (group === 'ALL') return APPLICATION_STATUSES.reduce((sum, status) => sum + counts[status], 0);
  if (group === 'ACTIVE') return ACTIVE_STATUSES.reduce((sum, status) => sum + counts[status], 0);
  return counts[group];
}

/** View: "My applications": every job applied to, where each one stands, and withdrawing or applying again. */
export function MyApplicationsPage() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  usePageTitle(t('applications.mine.title'));
  const [params, setParams] = useSearchParams();
  const group = (GROUPS as readonly string[]).includes(params.get('tab') ?? '') ? (params.get('tab') as Group) : 'ACTIVE';
  const counts = useMyApplicationCounts();
  const list = useMyApplications(group);
  const items = list.data?.pages.flatMap((page) => page.items) ?? [];
  // A withdrawn application leaves the "In progress" tab at once, so say where it went.
  const [withdrawnNotice, setWithdrawnNotice] = useState(false);

  return (
    <>
      <PageBanner title={t('applications.mine.title')} subtitle={t('applications.mine.subtitle')} />
      <Container className="space-y-5 py-8 sm:py-10">
        {withdrawnNotice && (
          <Alert tone="success">
            <p>{t('applications.mine.withdrawnNotice')}</p>
          </Alert>
        )}
        <div role="tablist" aria-label={t('applications.mine.tabs')} className="flex gap-2 overflow-x-auto pb-1">
          {GROUPS.map((tab) => {
            const count = countOf(tab, counts.data);
            return (
              <button
                key={tab}
                type="button"
                role="tab"
                aria-selected={tab === group}
                onClick={() => {
                  setWithdrawnNotice(false);
                  setParams(tab === 'ACTIVE' ? {} : { tab }, { replace: true });
                }}
                className={`focus-ring min-h-11 shrink-0 rounded-full border px-4 text-sm font-semibold whitespace-nowrap ${
                  tab === group ? 'border-brand bg-brand text-white' : 'border-line-strong bg-white text-ink hover:bg-brand-soft'
                }`}
              >
                {/* One text, so the count is read as part of the tab's name: "In progress (2)" */}
                {count == null
                  ? t(`applications.mine.groups.${tab}`)
                  : `${t(`applications.mine.groups.${tab}`)} (${formatNumber(count, language)})`}
              </button>
            );
          })}
        </div>

        {list.isPending ? (
          <Spinner />
        ) : list.isError ? (
          <ErrorAlert error={list.error} />
        ) : items.length === 0 ? (
          <Card className="mx-auto max-w-xl text-center">
            <Search aria-hidden className="mx-auto size-9 text-brand" />
            <h2 className="mt-3 text-lg font-bold text-ink">{t(`applications.mine.empty.${group}`)}</h2>
            <p className="mt-1 text-muted">{t('applications.mine.emptyText')}</p>
            <ButtonLink to="/jobs" className="mt-5">
              {t('applications.mine.findJobs')}
            </ButtonLink>
          </Card>
        ) : (
          <ul className="space-y-4">
            {items.map((application) => (
              <li key={application.id}>
                <ApplicationCard application={application} onWithdrawn={() => setWithdrawnNotice(true)} />
              </li>
            ))}
          </ul>
        )}
        {list.hasNextPage && (
          <div className="flex justify-center">
            <Button variant="secondary" loading={list.isFetchingNextPage} onClick={() => void list.fetchNextPage()}>
              {t('common.loadMore')}
            </Button>
          </div>
        )}
      </Container>
    </>
  );
}

function ApplicationCard({ application, onWithdrawn }: { application: MyApplication; onWithdrawn: () => void }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const text = useJobText();
  const withdraw = useWithdraw();
  const apply = useApply();
  const [confirming, setConfirming] = useState(false);
  const [showSteps, setShowSteps] = useState(false);
  const job = application.job;
  const title = job ? text.title(job) : t('applications.mine.unknownJob');
  const wage = job ? text.wage(job) : null;
  const note = latestNote(application.steps);
  const interview = application.status === 'INTERVIEWED' ? latestInterview(application.steps) : null;

  return (
    <Card className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0 space-y-1">
          <h2 className="text-lg font-bold text-ink">
            {job && job.state === 'OPEN' ? (
              <Link to={`/jobs/${job.id}`} className="focus-ring rounded hover:text-brand hover:underline">
                {title}
              </Link>
            ) : (
              title
            )}
          </h2>
          {job?.employerName && (
            <p className="flex flex-wrap items-center gap-2 text-sm text-muted">
              <Building aria-hidden className="size-4" />
              <span className="font-medium text-ink">{job.employerName}</span>
              <VerifiedBadge verified={job.employerVerified} />
            </p>
          )}
          <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted">
            {wage && <span className="font-semibold text-brand">{wage}</span>}
            {job && (
              <span className="inline-flex items-center gap-1">
                <MapPin aria-hidden className="size-4" />
                {text.place(job)}
              </span>
            )}
            <span>{t('applications.mine.appliedOn', { date: formatDate(application.appliedAt, language) })}</span>
          </p>
        </div>
        <ApplicationStatusBadge status={application.status} />
      </div>

      <StatusTracker steps={application.steps} status={application.status} />
      <p className="text-sm text-ink">{t(`applications.mine.explain.${application.status}`)}</p>
      {interview && <InterviewDetails interview={interview} />}
      {application.status === 'NOT_SELECTED' && (
        // M3-1: other jobs that fit, on the home page
        <TextLink to="/" className="inline-flex min-h-11 items-center text-sm">
          {t('applications.mine.jobsForYou')}
        </TextLink>
      )}
      {note && <EmployerNote note={note} />}
      {job && job.state !== 'OPEN' && (
        <p className="text-sm text-muted">{t(`applications.mine.jobState.${job.state}`)}</p>
      )}

      <div className="flex flex-wrap items-center gap-3 border-t border-line pt-3">
        <Button
          variant="ghost"
          className="-ml-2 px-2"
          aria-expanded={showSteps}
          onClick={() => setShowSteps((shown) => !shown)}
        >
          <ChevronDown aria-hidden className={`size-4 transition-transform ${showSteps ? 'rotate-180' : ''}`} />
          {showSteps ? t('applications.mine.hideSteps') : t('applications.mine.showSteps')}
        </Button>
        {/* M3-4: from the shortlist on, the job seeker can message the employer */}
        {CHAT_OPEN_STATUSES.includes(application.status) && (
          <MessageButton applicationId={application.id} label={t('messaging.chat.messageEmployer')} className="ml-auto" />
        )}
        {application.canWithdraw && !confirming && (
          <Button
            variant="danger"
            className={CHAT_OPEN_STATUSES.includes(application.status) ? '' : 'ml-auto'}
            onClick={() => setConfirming(true)}
          >
            {t('applications.mine.withdraw')}
          </Button>
        )}
        {application.canApplyAgain && job && (
          <Button className="ml-auto" loading={apply.isPending} onClick={() => apply.mutate(job.id)}>
            {t('applications.apply.again')}
          </Button>
        )}
      </div>
      {confirming && (
        <Alert tone="warning">
          <p>{t('applications.mine.withdrawConfirm')}</p>
          <div className="flex flex-wrap gap-2">
            <Button
              variant="danger"
              loading={withdraw.isPending}
              onClick={() =>
                withdraw.mutate(application.id, {
                  onSuccess: () => {
                    setConfirming(false);
                    onWithdrawn();
                  },
                })
              }
            >
              {t('applications.mine.withdrawYes')}
            </Button>
            <Button variant="secondary" onClick={() => setConfirming(false)}>
              {t('applications.mine.withdrawNo')}
            </Button>
          </div>
        </Alert>
      )}
      <ErrorAlert error={withdraw.error ?? apply.error} />
      {showSteps && <Timeline steps={application.steps} />}
    </Card>
  );
}
