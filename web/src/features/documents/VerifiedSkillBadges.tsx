import { BadgeCheck } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Card } from '../../components/ui';
import { formatDay } from '../../lib/format';
import { useMyBadges } from './api';
import { useCodeLabel } from './codes';
import type { CredentialBadge } from './types';

/**
 * The "Verified Skill/Licence" badges: one green badge per verified document. The profile page shows the person's
 * own; the applicant list (M3-2) can show anyone's with the same component.
 */
export function VerifiedSkillBadges({
  badges,
  showExpiry = false,
}: {
  badges: readonly CredentialBadge[];
  showExpiry?: boolean;
}) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const label = useCodeLabel();
  if (badges.length === 0) return null;
  return (
    <ul aria-label={t('credential.badgeTitle')} className="flex flex-wrap gap-2">
      {badges.map((badge) => (
        <li
          key={badge.documentId}
          className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-success/30 bg-success-soft px-3 py-1 text-sm font-semibold text-success"
        >
          <BadgeCheck aria-hidden className="size-4 shrink-0" />
          <span>
            <span className="sr-only">{t('credential.badge')}: </span>
            {label(badge.codes, badge.category)}
            {showExpiry && badge.expiresOn && (
              <span className="ml-1.5 font-normal text-ink">
                · {t('credential.validUntil', { date: formatDay(badge.expiresOn, language) })}
              </span>
            )}
          </span>
        </li>
      ))}
    </ul>
  );
}

/** The signed-in job seeker's own badges, small, for the top of the profile page. */
export function MyBadges() {
  const badges = useMyBadges();
  return <VerifiedSkillBadges badges={badges.data ?? []} />;
}

/** The profile page's card: the person's badges with their dates, and the way to add more. */
export function ProfileBadgesCard() {
  const { t } = useTranslation();
  const badges = useMyBadges();
  const list = badges.data ?? [];
  return (
    <Card>
      <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
        <h2 className="text-lg font-bold text-ink">{t('documents.profile.title')}</h2>
        <Link
          to="/seeker/documents"
          className="focus-ring inline-flex min-h-11 items-center rounded text-sm font-semibold text-brand underline underline-offset-2 hover:text-brand-hover"
        >
          {t('documents.profile.manage')}
        </Link>
      </div>
      {list.length > 0 ? (
        <div className="mt-3 space-y-3">
          <VerifiedSkillBadges badges={list} showExpiry />
          <p className="text-sm text-muted">{t('documents.profile.boost')}</p>
        </div>
      ) : (
        !badges.isPending && <p className="mt-3 text-sm text-muted">{t('documents.profile.empty')}</p>
      )}
    </Card>
  );
}
