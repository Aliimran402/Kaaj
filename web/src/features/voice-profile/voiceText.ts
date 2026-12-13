import { useTranslation } from 'react-i18next';
import { localDigits } from '../../lib/format';
import { useOccupationName } from '../seeker-profile/api';
import { useExperienceText, useWageText } from '../seeker-profile/profileText';
import type { EducationLevel, JobType, Language, Shift, WagePeriod } from '../seeker-profile/types';
import type { VoiceField } from './types';

/** The values a field can be shown from: the voice note's suggestions, or the saved profile. */
type Values = {
  fullName?: string | null;
  phone?: string | null;
  homeArea?: string | null;
  preferredArea?: string | null;
  primaryOccupation?: string | null;
  otherOccupations?: readonly string[];
  skills?: readonly string[];
  experienceYears?: number | null;
  educationLevel?: EducationLevel | null;
  languages?: readonly Language[];
  expectedWageMin?: number | null;
  expectedWageMax?: number | null;
  wagePeriod?: WagePeriod | null;
  jobType?: JobType | null;
  shifts?: readonly Shift[];
};

/** A field's value as words in the current language ("ড্রাইভার", "৳১৮,০০০–২২,০০০ / মাস"); empty when there is none. */
export function useVoiceValueText() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const occupationName = useOccupationName();
  const experienceText = useExperienceText();
  const wageText = useWageText();
  return (field: VoiceField, values: Values | null | undefined): string => {
    if (!values) return '';
    switch (field) {
      case 'fullName':
        return values.fullName ?? '';
      case 'phone':
        return values.phone ? localDigits(values.phone, language) : '';
      case 'homeArea':
        return values.homeArea ?? '';
      case 'preferredArea':
        return values.preferredArea ?? '';
      case 'primaryOccupation':
        return values.primaryOccupation ? occupationName(values.primaryOccupation) : '';
      case 'otherOccupations':
        return (values.otherOccupations ?? []).map(occupationName).join(', ');
      case 'skills':
        return (values.skills ?? []).join(', ');
      case 'experienceYears':
        return values.experienceYears == null ? '' : experienceText(values.experienceYears);
      case 'expectedWage':
        return (
          wageText({
            expectedWageMin: values.expectedWageMin ?? null,
            expectedWageMax: values.expectedWageMax ?? null,
            wagePeriod: values.wagePeriod ?? null,
          }) ?? ''
        );
      case 'jobType':
        return values.jobType ? t(`seekerProfile.jobTypes.${values.jobType}`) : '';
      case 'shifts':
        return (values.shifts ?? []).map((shift) => t(`seekerProfile.shiftNames.${shift}`)).join(', ');
      case 'educationLevel':
        return values.educationLevel ? t(`seekerProfile.educationLevels.${values.educationLevel}`) : '';
      case 'languages':
        return (values.languages ?? []).map((code) => t(`seekerProfile.languages.${code}`)).join(', ');
    }
  };
}
