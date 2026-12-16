import { Star } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { formatDate, formatNumber } from '../../lib/format';
import { scores, type BusinessProfile, type Review } from './api';

export function Stars({ rating }: { rating: number }) {
  const { t, i18n } = useTranslation();
  const number = formatNumber(rating, i18n.resolvedLanguage ?? 'bn');
  return (
    <span className="inline-flex gap-0.5" role="img" aria-label={t('reviews.outOf', { number })}>
      {scores.map((n) => (
        <Star key={n} aria-hidden className={n <= rating ? 'size-4 fill-amber-400 text-amber-700' : 'size-4 text-muted'} />
      ))}
    </span>
  );
}

export function RatingSummary({ rating }: { rating: BusinessProfile['rating'] }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  if (!rating.total) return <p className="text-muted">{t('reviews.empty')}</p>;
  const number = formatNumber(rating.average, language, { maximumFractionDigits: 1, minimumFractionDigits: 1 });
  return (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
      <span className="inline-flex items-center gap-1.5 text-2xl font-bold text-ink">
        <Star aria-hidden className="size-6 fill-amber-400 text-amber-700" />
        <span aria-hidden>{number}<span className="text-base font-medium text-muted"> / {formatNumber(5, language)}</span></span>
        <span className="sr-only">{t('reviews.outOf', { number })}</span>
      </span>
      <span className="text-sm text-muted">{t('reviews.count', { count: rating.total, number: formatNumber(rating.total, language) })}</span>
    </div>
  );
}

export function ReviewDetails({ review, own, preview }: { review: Review; own?: boolean; preview?: boolean }) {
  const { t, i18n } = useTranslation();
  return (
    <>
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs font-medium text-muted">
        <Stars rating={review.rating} />
        {own ? t('reviews.own') : review.updatedAt ? t('reviews.hired') : t('reviews.example')}
      </div>
      <p dir="auto" className={`mt-3 whitespace-pre-line text-ink ${preview ? 'line-clamp-4' : ''}`}>{review.comment}</p>
      {review.updatedAt && (
        <time className="mt-2 block text-xs text-muted" dateTime={review.updatedAt}>
          {formatDate(review.updatedAt, i18n.resolvedLanguage ?? 'bn')}
        </time>
      )}
    </>
  );
}
