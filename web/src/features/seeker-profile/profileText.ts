import { useTranslation } from 'react-i18next';
import { formatNumber } from '../../lib/format';
import type { ProfileField, SeekerProfile } from './types';

// Texts built from profile values, in the current language. Used by the profile page and the edit page.

/** Where each part of the profile is filled in on the edit page (the section's id). */
export const SECTION_OF: Record<ProfileField, string> = {
  fullName: 'basic',
  phone: 'basic',
  homeArea: 'basic',
  photo: 'photo',
  primaryOccupation: 'work',
  skills: 'work',
  experienceYears: 'work',
  education: 'education',
  shifts: 'shifts',
  expectedWage: 'preferences',
  preferredArea: 'preferences',
  jobType: 'preferences',
};

/** "৳২২,০০০–২৮,০০০ / মাস", "কমপক্ষে ৳৭০০ / দিন"; null when no wage is given. */
export function useWageText() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  return (profile: Pick<SeekerProfile, 'expectedWageMin' | 'expectedWageMax' | 'wagePeriod'>): string | null => {
    const { expectedWageMin: min, expectedWageMax: max, wagePeriod } = profile;
    if (min == null && max == null) return null;
    const money = (value: number) => formatNumber(value, language);
    const amount =
      min != null && max != null
        ? min === max
          ? t('seekerProfile.wage.exact', { amount: money(min) })
          : t('seekerProfile.wage.between', { min: money(min), max: money(max) })
        : min != null
          ? t('seekerProfile.wage.from', { min: money(min) })
          : t('seekerProfile.wage.upTo', { max: money(max ?? 0) });
    return `${amount} ${t(`seekerProfile.wage.per.${wagePeriod ?? 'MONTHLY'}`)}`;
  };
}

/** "2020-01" → "জানু, ২০২০" / "Jan 2020". */
export function useMonthText() {
  const { i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  return (month: string): string => {
    const [year, number] = month.split('-').map(Number);
    if (!year || !number) return month;
    return new Intl.DateTimeFormat(language === 'en' ? 'en-GB' : 'bn-BD', { month: 'short', year: 'numeric' }).format(
      new Date(year, number - 1, 1),
    );
  };
}

/** "৬ বছরের অভিজ্ঞতা" / "6 years' experience"; "Less than a year" for 0. */
export function useExperienceText() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  return (years: number): string =>
    years === 0
      ? t('seekerProfile.header.lessThanAYear')
      : t('seekerProfile.header.experience', { count: years, years: formatNumber(years, language) });
}
