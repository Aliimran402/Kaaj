import { ChevronRight, UserRound } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { formatNumber } from '../../lib/format';
import { SECTION_OF } from './profileText';
import type { Missing } from './types';

// View pieces shared by the profile page and the edit page.

/** The seeker's photo, or their initials on the brand colour. */
export function Avatar({ photoUrl, name, size = 'lg' }: { photoUrl: string | null; name: string; size?: 'md' | 'lg' }) {
  const { t } = useTranslation();
  const box = size === 'lg' ? 'size-28 text-3xl sm:size-32' : 'size-16 text-xl';
  if (photoUrl) {
    return (
      <img
        src={photoUrl}
        alt={t('seekerProfile.photo.alt', { name })}
        className={`${box} shrink-0 rounded-full border-4 border-white bg-page object-cover shadow-sm`}
      />
    );
  }
  const initials = name
    .split(/\s+/)
    .filter((part) => part.length > 0 && !part.endsWith('.'))
    .slice(0, 2)
    .map((part) => part.charAt(0))
    .join('')
    .toUpperCase();
  return (
    <span
      aria-hidden
      className={`${box} grid shrink-0 place-items-center rounded-full border-4 border-white bg-brand font-bold text-white shadow-sm`}
    >
      {initials || <UserRound className={size === 'lg' ? 'size-12' : 'size-8'} />}
    </span>
  );
}

/** The completeness meter as a ring with the percentage in the middle. */
export function CompletenessRing({ percent }: { percent: number }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const radius = 34;
  const circumference = 2 * Math.PI * radius;
  const shown = formatNumber(percent, language) + '%';
  return (
    <div
      role="meter"
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={percent}
      aria-valuetext={shown}
      aria-label={t('seekerProfile.strength.title')}
      className="relative grid size-24 shrink-0 place-items-center"
    >
      <svg viewBox="0 0 80 80" className="absolute inset-0 -rotate-90" aria-hidden>
        <circle cx="40" cy="40" r={radius} fill="none" strokeWidth="8" className="stroke-brand-soft" />
        <circle
          cx="40"
          cy="40"
          r={radius}
          fill="none"
          strokeWidth="8"
          strokeLinecap="round"
          strokeDasharray={circumference}
          strokeDashoffset={circumference * (1 - percent / 100)}
          className={percent === 100 ? 'stroke-success' : 'stroke-brand'}
        />
      </svg>
      <span className="text-xl font-bold text-ink">{shown}</span>
    </div>
  );
}

/** What is still missing, each a link to its part of the edit page, with how much it adds ("+10%"). */
export function MissingList({ missing, limit }: { missing: Missing[]; limit?: number }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const shown = limit ? missing.slice(0, limit) : missing;
  if (shown.length === 0) return null;
  return (
    <ul className="space-y-2" aria-label={t('seekerProfile.strength.missingLabel')}>
      {shown.map(({ field, points }) => (
        <li key={field}>
          <Link
            to={`/seeker/profile/edit#${SECTION_OF[field]}`}
            className="focus-ring flex min-h-11 items-center gap-2 rounded-lg border border-warning/25 bg-warning-soft px-3 text-sm text-ink hover:border-warning/50"
          >
            <span aria-hidden className="size-1.5 shrink-0 rounded-full bg-warning" />
            <span className="min-w-0 flex-1">{t(`seekerProfile.fields.${field}`)}</span>
            <span className="font-semibold text-warning">
              {t('seekerProfile.strength.points', { points: formatNumber(points, language) })}
            </span>
            <ChevronRight aria-hidden className="size-4 shrink-0 text-muted" />
          </Link>
        </li>
      ))}
    </ul>
  );
}
