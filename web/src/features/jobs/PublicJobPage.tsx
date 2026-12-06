import { BadgeCheck, Building, CalendarDays } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useParams } from 'react-router';
import { MapPicker } from '../../components/MapPicker';
import { VerifiedBadge } from '../../components/VerificationBadges';
import { Alert, ButtonLink, Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
import { usePageTitle } from '../../lib/usePageTitle';
import { useJobText } from '../employer-jobs/jobText';
import { JobFacts, JobRequirements } from '../employer-jobs/parts';
import { usePublicJob } from './api';

/**
 * View: a live job post as anyone sees it (/jobs/:id), with the wage up front and the employer's "Verified" badge.
 * Job search (M2-1) links its cards here; the "Apply" button (M2-2) goes in the side card.
 */
export function PublicJobPage() {
  const { t } = useTranslation();
  const { id } = useParams();
  const job = usePublicJob(id);
  const text = useJobText();
  usePageTitle(job.data ? text.title(job.data) : t('publicJob.title'));

  if (job.isPending) return <Spinner />;
  if (job.isError) {
    return (
      <Container className="space-y-4 py-8">
        <ErrorAlert error={job.error} />
        <ButtonLink to="/" variant="secondary">
          {t('common.goHome')}
        </ButtonLink>
      </Container>
    );
  }

  const post = job.data;
  const wage = text.wage(post);
  const description = text.description(post);
  return (
    <>
      <PageBanner title={text.title(post)}>
        {post.employer && (
          <p className="mt-3 flex flex-wrap items-center gap-2 text-muted">
            <Building aria-hidden className="size-4" />
            <span className="font-semibold text-ink">{post.employer.name}</span>
            <VerifiedBadge verified={post.employer.verified} />
          </p>
        )}
        {wage && <p className="mt-3 text-2xl font-bold text-brand">{wage}</p>}
      </PageBanner>
      <Container className="grid gap-6 py-8 sm:py-10 lg:grid-cols-[minmax(0,1fr)_20rem] lg:items-start">
        <Card className="space-y-6">
          <JobFacts job={post} />
          {description && (
            <section>
              <h2 className="font-bold text-ink">{t('publicJob.about')}</h2>
              <p className="mt-2 whitespace-pre-line text-ink">{description}</p>
            </section>
          )}
          <JobRequirements job={post} />
          {!post.remote && post.latitude != null && post.longitude != null && (
            <section>
              <h2 className="mb-2 font-bold text-ink">{t('publicJob.where')}</h2>
              <MapPicker value={{ lat: post.latitude, lng: post.longitude }} readOnly height={220} />
            </section>
          )}
        </Card>
        <aside className="space-y-4 lg:sticky lg:top-6">
          <Card className="space-y-3 text-sm">
            {post.expiresAt && (
              <p className="flex items-center gap-2 text-ink">
                <CalendarDays aria-hidden className="size-4 text-brand" />
                {t('publicJob.closesOn', { date: text.lastDay(post) })}
              </p>
            )}
            {post.employer?.verified && (
              <p className="flex items-start gap-2 text-ink">
                <BadgeCheck aria-hidden className="mt-0.5 size-4 shrink-0 text-success" />
                {t('publicJob.verifiedNote')}
              </p>
            )}
            <Alert tone="info">
              <p>{t('publicJob.safety')}</p>
            </Alert>
          </Card>
        </aside>
      </Container>
    </>
  );
}
