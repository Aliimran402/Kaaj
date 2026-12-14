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
  const box = size === 'lg' ? 'size-16 text-xl sm:size-24 sm:text-2xl' : 'size-16 text-xl';
  if (photoUrl) {
    return (
      <img
        src={photoUrl}
        alt={t('seekerProfile.photo.alt', { name })}
        className={`${box} shrink-0 rounded-full bg-page object-cover`}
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
      className={`${box} grid shrink-0 place-items-center rounded-full bg-brand font-bold text-white`}
    >
      {initials || <UserRound className={size === 'lg' ? 'size-12' : 'size-8'} />}
    </span>
  );
}

export function CompletenessMeter({ percent }: { percent: number }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const shown = formatNumber(percent, language) + '%';
  return (
    <div
      role="meter"
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={percent}
      aria-valuetext={shown}
      aria-label={t('seekerProfile.strength.title')}
      className="flex items-center gap-3"
    >
      <div className="h-2 flex-1 overflow-hidden rounded-full bg-brand-soft">
        <div className={percent === 100 ? 'h-full bg-success' : 'h-full bg-brand'} style={{ width: `${percent}%` }} />
      </div>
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
    <ul className="divide-y divide-line" aria-label={t('seekerProfile.strength.missingLabel')}>
      {shown.map(({ field, points }) => (
        <li key={field}>
          <Link
            to={`/seeker/profile/edit#${SECTION_OF[field]}`}
            className="focus-ring flex min-h-11 items-center gap-2 rounded-lg px-1 text-sm text-ink hover:bg-brand-soft"
          >
            <span className="min-w-0 flex-1">{t(`seekerProfile.fields.${field}`)}</span>
            <span className="font-semibold text-brand">
              {t('seekerProfile.strength.points', { points: formatNumber(points, language) })}
            </span>
            <ChevronRight aria-hidden className="size-4 shrink-0 text-muted" />
          </Link>
        </li>
      ))}
    </ul>
  );
}
