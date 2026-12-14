import { Bookmark, Search } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Badge, Button, ButtonLink, Card, Container, ErrorAlert, PageBanner } from '../../components/ui';
import { formatDate } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { useJobText } from '../employer-jobs/jobText';
import { useSavedJobs } from './api';
import { JobCardSkeletons, JobResultCard } from './JobResultCard';
import { SaveJobButton } from './SaveJobButton';
import type { SavedState } from './types';

const STATE_TONE = { PAUSED: 'warning', CLOSED: 'neutral' } as const;

/**
 * View: the job seeker's saved jobs (/seeker/saved-jobs), the most recently saved first. A post that closed or was
 * paused stays in the list, marked, and can't be opened until it is live again; the bookmark removes it.
 */
export function SavedJobsPage() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  usePageTitle(t('savedJobs.title'));
  const saved = useSavedJobs();
  const text = useJobText();
  const items = saved.data?.pages.flatMap((page) => page.items) ?? [];

  return (
    <>
      <PageBanner title={t('savedJobs.title')} subtitle={t('savedJobs.subtitle')} />
      <Container className="space-y-4 py-8 sm:py-10">
        {saved.isPending && <JobCardSkeletons count={2} />}
        {saved.isError && <ErrorAlert error={saved.error} />}
        {saved.isSuccess && items.length === 0 && (
          <Card className="flex flex-col items-center gap-3 py-12 text-center text-muted">
            <Bookmark aria-hidden className="size-10" />
            <p>{t('savedJobs.empty')}</p>
            <ButtonLink to="/jobs">
              <Search aria-hidden className="size-4" />
              {t('savedJobs.find')}
            </ButtonLink>
          </Card>
        )}

        {items.length > 0 && (
          <ul aria-label={t('savedJobs.title')} className="space-y-3">
            {items.map(({ job, savedAt, state, viewable }) => (
              <li key={job.id}>
                <JobResultCard
                  job={job}
                  link={viewable}
                  action={<SaveJobButton jobId={job.id} title={text.title(job)} />}
                  badges={state !== 'OPEN' && <StateBadge state={state} />}
                  footer={
                    <p className="mt-3 border-t border-line pt-3 text-sm text-muted">
                      {t('savedJobs.savedOn', { date: formatDate(savedAt, language) })}
                      {state !== 'OPEN' && <span className="block text-ink">{t(`savedJobs.note.${state}`)}</span>}
                    </p>
                  }
                />
              </li>
            ))}
          </ul>
        )}
        {saved.hasNextPage && (
          <Button
            variant="ghost"
            className="w-full"
            loading={saved.isFetchingNextPage}
            onClick={() => void saved.fetchNextPage()}
          >
            {t('common.loadMore')}
          </Button>
        )}
      </Container>
    </>
  );
}

function StateBadge({ state }: { state: Exclude<SavedState, 'OPEN'> }) {
  const { t } = useTranslation();
  return <Badge tone={STATE_TONE[state]}>{t(`savedJobs.state.${state}`)}</Badge>;
}
