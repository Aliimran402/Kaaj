import { useTranslation } from 'react-i18next';
import { formatDate, formatNumber } from '../../lib/format';
import type { WagePeriod } from '../seeker-profile/types';

// Texts of job search, in the current language: distances, when a post went up, and the filters.

const DAY = 24 * 60 * 60 * 1000;

/** Whole calendar days from `then` to `now`, in the browser's time zone (0 for earlier today). */
export function daysBetween(then: Date, now: Date): number {
  const start = (date: Date) => new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime();
  return Math.round((start(now) - start(then)) / DAY);
}

export function useSearchText() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const number = (value: number, options?: Intl.NumberFormatOptions) => formatNumber(value, language, options);
  const km = (value: number) => number(value, { maximumFractionDigits: 1 });
  return {
    language,
    number,
    /** "৩.২ কিমি দূরে" / "3.2 km away"; "Very close" under 100 m. */
    distance: (distanceKm: number) =>
      distanceKm < 0.1 ? t('jobSearch.card.veryClose') : t('jobSearch.card.away', { km: km(distanceKm) }),
    /** "Posted today", "Posted 3 days ago", "Posted 2 weeks ago", then the date. */
    posted: (iso: string, now: Date = new Date()) => {
      const published = new Date(iso);
      if (Number.isNaN(published.getTime())) return '';
      const days = Math.max(0, daysBetween(published, now));
      if (days >= 28) return t('jobSearch.card.postedOn', { date: formatDate(iso, language) });
      const relative = new Intl.RelativeTimeFormat(language === 'en' ? 'en-GB' : 'bn-BD', { numeric: 'auto' });
      const when = days < 7 ? relative.format(-days, 'day') : relative.format(-Math.floor(days / 7), 'week');
      return t('jobSearch.card.posted', { when });
    },
    /** "১০ কিমির মধ্যে" / "Within 10 km". */
    within: (radiusKm: number) => t('jobSearch.filters.within', { km: number(radiusKm) }),
    /** "কমপক্ষে ৳১৫,০০০ / মাস" / "From ৳15,000 / month". */
    lowestPay: (amount: number, period: WagePeriod) =>
      `${t('seekerProfile.wage.from', { min: number(amount) })} ${t(`seekerProfile.wage.per.${period}`)}`,
  };
}
