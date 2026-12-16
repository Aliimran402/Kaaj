import { Building, ChevronRight } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { VerifiedBadge } from '../../components/VerificationBadges';
import { Badge, Button, ButtonLink, Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
import { usePageTitle } from '../../lib/usePageTitle';
import { formatDate } from '../../lib/format';
import { useBusinessProfile } from './api';
import { exampleProfiles } from './examples';
import { RatingSummary, ReviewDetails } from './ReviewDetails';
import { ReviewEditor } from './ReviewEditor';

export function BusinessPage() {
  const { id = '' } = useParams();
  return <Profile key={id} id={id} />;
}

function Profile({ id }: { id: string }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const [page, setPage] = useState(0);
  const example = id.startsWith('sample-') && exampleProfiles(t).find(({ business }) => business.id === id);
  const query = useBusinessProfile(example ? '' : id, page);
  const profile = example || query.data;
  usePageTitle(profile?.business.name ?? t('reviews.profile'));
  if (!profile) {
    if (query.isPending) return <Spinner />;
    return (
      <Container className="space-y-4 py-8">
        <ErrorAlert error={query.error} />
        <ButtonLink variant="secondary" to="/">{t('common.goHome')}</ButtonLink>
      </Container>
    );
  }

  const { business, rating, reviews, ownReview, canReview, openings } = profile;
  return (
    <>
      <PageBanner title={business.name}>
        <div className="mt-2 flex flex-wrap items-center gap-2 text-sm text-muted">
          <Building aria-hidden className="size-4" />
          {t(`employerProfile.kinds.${business.kind}`)}
          {example ? <Badge tone="warning">{t('reviews.sampleProfile')}</Badge> : <VerifiedBadge verified={business.verified} />}
        </div>
      </PageBanner>
      <Container className="grid items-start gap-5 py-5 sm:py-8 md:grid-cols-[minmax(16rem,1fr)_2fr]">
        <aside className="max-md:contents md:space-y-5">
          <Card className="space-y-3">
            <h2 className="section-title">{t(example ? 'reviews.sampleRating' : 'reviews.rating')}</h2>
            <RatingSummary rating={rating} />
            {business.createdAt && (
              <dl className="space-y-2 border-t border-line pt-3 text-sm">
                <div className="flex flex-wrap justify-between gap-x-2">
                  <dt className="text-muted">{t('reviews.joined')}</dt>
                  <dd className="font-semibold">{formatDate(business.createdAt, language)}</dd>
                </div>
                {business.verified && business.verifiedAt && (
                  <div className="flex flex-wrap justify-between gap-x-2">
                    <dt className="text-muted">{t('reviews.verifiedOn')}</dt>
                    <dd className="font-semibold">{formatDate(business.verifiedAt, language)}</dd>
                  </div>
                )}
              </dl>
            )}
            <p className="text-sm text-muted">{t(example ? 'reviews.exampleNotice' : business.verified ? 'reviews.verified' : 'reviews.unverified')}</p>
          </Card>
          {openings.length > 0 && (
            <Card className="max-md:order-last">
              <h2 className="section-title">{t('reviews.openings')}</h2>
              <ul className="mt-2 divide-y divide-line">
                {openings.map((job) => (
                  <li key={job.id}>
                    <Link to={`/jobs/${job.id}`} className="focus-ring flex min-h-touch items-center justify-between gap-2 rounded py-2 text-sm font-semibold text-brand hover:underline">
                      {language === 'en' ? job.titleEn : job.titleBn}
                      <ChevronRight aria-hidden className="size-4 shrink-0" />
                    </Link>
                  </li>
                ))}
              </ul>
            </Card>
          )}
        </aside>
        <Card>
          <h2 className="section-title">{t('reviews.heading')}</h2>
          {!example && <p className="mt-1 text-sm text-muted">{t('reviews.eligibility')}</p>}
          {canReview && (
            <div className="mt-4">
              <ReviewEditor businessId={business.id} own={ownReview} />
            </div>
          )}
          {reviews.length > 0 && (
            <ul className="mt-5 divide-y divide-line border-t border-line">
              {reviews.map((review) => (
                <li key={review.id} className="py-5 last:pb-0">
                  <ReviewDetails review={review} own={ownReview?.id === review.id} />
                </li>
              ))}
            </ul>
          )}
          {(page > 0 || profile.hasMore) && (
            <div className="mt-5 flex flex-wrap gap-2">
              {page > 0 && <Button variant="secondary" onClick={() => setPage(page - 1)}>{t('reviews.newer')}</Button>}
              {profile.hasMore && <Button variant="secondary" onClick={() => setPage(page + 1)}>{t('reviews.older')}</Button>}
            </div>
          )}
        </Card>
      </Container>
    </>
  );
}
