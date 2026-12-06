import { useTranslation } from 'react-i18next';
import { formatDate, formatDay, formatNumber } from '../../lib/format';
import { useCodeLabel } from '../documents/codes';
import { useOccupationName } from '../seeker-profile/api';
import { useWageText } from '../seeker-profile/profileText';
import type { JobContent } from './types';

// Texts built from a post, in the current language. Used by the employer's pages and the public job page.

/** "08:00-18:00" → "8:00 AM – 6:00 PM" (in the current language); empty without hours. */
export function formatHours(hours: string | null | undefined, language: string): string {
  const match = /^(\d{2}):(\d{2})-(\d{2}):(\d{2})$/.exec(hours ?? '');
  if (!match) return '';
  const format = new Intl.DateTimeFormat(language === 'en' ? 'en-US' : 'bn-BD', { hour: 'numeric', minute: '2-digit' });
  const at = (hour: string, minute: string) => format.format(new Date(2026, 0, 1, Number(hour), Number(minute)));
  return `${at(match[1], match[2])} – ${at(match[3], match[4])}`;
}

/** The texts of a post in the current language: title, description, wage, hours, place, ... */
export function useJobText() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const wageText = useWageText();
  const occupationName = useOccupationName();
  const codeLabel = useCodeLabel();
  const english = language === 'en';
  return {
    language,
    title: (job: Pick<JobContent, 'titleBn' | 'titleEn'>) => (english ? job.titleEn : job.titleBn) || job.titleBn,
    description: (job: Pick<JobContent, 'descriptionBn' | 'descriptionEn'>) =>
      (english ? job.descriptionEn : job.descriptionBn) ?? job.descriptionBn ?? job.descriptionEn ?? '',
    wage: (job: Pick<JobContent, 'wageMin' | 'wageMax' | 'wagePeriod'>) =>
      wageText({ expectedWageMin: job.wageMin, expectedWageMax: job.wageMax, wagePeriod: job.wagePeriod }),
    hours: (hours: string | null) => formatHours(hours, language),
    shift: (job: Pick<JobContent, 'shift' | 'hours'>) => {
      const name = t(`seekerProfile.shiftNames.${job.shift}`);
      const hours = formatHours(job.hours, language);
      return hours ? `${name} · ${hours}` : name;
    },
    place: (job: Pick<JobContent, 'remote' | 'areaName'>) => (job.remote ? t('employerJobs.remote') : job.areaName),
    openings: (openings: number) =>
      t('employerJobs.openings', { count: openings, number: formatNumber(openings, language) }),
    experience: (years: number | null) =>
      years == null || years === 0
        ? t('employerJobs.noExperience')
        : t('employerJobs.experience', { count: years, years: formatNumber(years, language) }),
    occupation: (code: string | null) => (code ? occupationName(code) : ''),
    document: (code: string) => codeLabel([code], code),
    /** The last day to apply: the employer's closing date, or the day the 30 days end; empty before it goes live. */
    lastDay: (job: Pick<JobContent, 'deadline' | 'expiresAt'>) =>
      job.deadline ? formatDay(job.deadline, language) : formatDate(job.expiresAt, language),
  };
}
