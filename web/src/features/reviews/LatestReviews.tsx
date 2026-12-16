import { ArrowUpRight } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { SlideArrow } from '../../components/SlideArrow';
import { Button, Container } from '../../components/ui';
import { useCardSlider } from '../../components/useCardSlider';
import { formatNumber } from '../../lib/format';
import { useLatestReviews } from './api';
import { exampleFeed } from './examples';
import { ReviewDetails } from './ReviewDetails';

export function LatestReviews() {
  const { t, i18n } = useTranslation();
  const latest = useLatestReviews();
  const samples = latest.data?.length === 0;
  const reviews = samples ? exampleFeed(t) : latest.data;
  const total = reviews?.length ?? 0;
  const { track, move, first, end, canScroll } = useCardSlider(total, reviews?.[0]?.id);
  const number = (n: number) => formatNumber(n, i18n.resolvedLanguage ?? 'bn');
  if (latest.isPending) return null;
  return (
    <section aria-labelledby="latest-reviews" aria-roledescription={canScroll ? t('home.slider.carousel') : undefined}
      className="border-t border-line bg-white">
      <Container className="py-7 sm:py-10">
        <div className="flex items-center justify-between gap-2">
          <h2 id="latest-reviews" tabIndex={-1} className="scroll-mt-6 font-display text-xl font-bold sm:text-2xl lg:text-[1.75rem]">{t('reviews.title')}</h2>
          {canScroll && (
            <div className="flex shrink-0 items-center gap-1 sm:gap-2">
              <span aria-live="polite" aria-atomic="true" className="mr-2 text-sm font-medium text-muted max-sm:sr-only">
                <span aria-hidden>{first + 1 === end ? number(end) : `${number(first + 1)}–${number(end)}`} / {number(total)}</span>
                <span className="sr-only">{t('reviews.visible', { start: number(first + 1), end: number(end), total: number(total) })}</span>
              </span>
              <SlideArrow previous label={t('reviews.previous')} disabled={first === 0} move={move} />
              <SlideArrow label={t('reviews.next')} disabled={end === total} move={move} />
            </div>
          )}
        </div>
        {reviews ? (
          <>
            <p className="mt-1 text-sm text-muted">{t(samples ? 'reviews.exampleNotice' : 'reviews.latest')}</p>
            <ul ref={track} aria-labelledby="latest-reviews" className="card-slider mt-4">
              {reviews.map((review) => (
                <li key={review.id} className="min-w-0 snap-start">
                  <Link to={`/businesses/${review.businessId}`}
                    className="focus-ring group block h-full rounded-panel border-2 border-line-strong p-5 hover:border-brand hover:bg-brand-soft/30 motion-safe:transition-colors">
                    <h3 className="mb-3 flex items-center justify-between gap-3 text-lg font-bold group-hover:text-brand">
                      {review.name}
                      <ArrowUpRight aria-hidden className="size-5 shrink-0 text-brand" />
                    </h3>
                    <ReviewDetails review={review} preview />
                  </Link>
                </li>
              ))}
            </ul>
          </>
        ) : (
          <Button variant="secondary" className="mt-3" onClick={() => void latest.refetch()}>{t('common.tryAgain')}</Button>
        )}
      </Container>
    </section>
  );
}
