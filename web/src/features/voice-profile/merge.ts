import type { ProfileFormValues } from '../seeker-profile/schema';
import { MAX_EXPERIENCE_YEARS, MAX_OTHER_OCCUPATIONS, MAX_SKILLS } from '../seeker-profile/types';
import type { VoiceChoice, VoiceField } from './types';

// Model: puts the suggestions the job seeker kept into the profile form's values. Lists (other occupations, skills,
// languages) are added to what is there; single values replace it. The form then shows them for a last check, and
// nothing is saved until the job seeker presses Save.

function union(current: readonly string[], added: readonly string[], max: number): string[] {
  const result = [...current];
  for (const value of added) {
    if (!result.some((existing) => existing.trim().toLowerCase() === value.trim().toLowerCase())) result.push(value);
  }
  return result.slice(0, max);
}

export function applyVoice(values: ProfileFormValues, { fields, selected }: VoiceChoice): ProfileFormValues {
  const take = (field: VoiceField) => selected.includes(field);
  const next: ProfileFormValues = { ...values };
  if (take('fullName') && fields.fullName) next.fullName = fields.fullName;
  if (take('phone') && fields.phone) next.phone = fields.phone;
  if (take('homeArea') && fields.homeArea) next.homeArea = fields.homeArea;
  if (take('preferredArea') && fields.preferredArea) next.preferredArea = fields.preferredArea;
  if (take('primaryOccupation') && fields.primaryOccupation) next.primaryOccupation = fields.primaryOccupation;
  if (take('otherOccupations')) {
    next.otherOccupations = union(values.otherOccupations, fields.otherOccupations, MAX_OTHER_OCCUPATIONS + 1);
  }
  next.otherOccupations = next.otherOccupations
    .filter((code) => code !== next.primaryOccupation)
    .slice(0, MAX_OTHER_OCCUPATIONS);
  if (take('skills')) next.skills = union(values.skills, fields.skills, MAX_SKILLS);
  if (take('experienceYears') && fields.experienceYears != null) {
    next.experienceYears = String(Math.min(fields.experienceYears, MAX_EXPERIENCE_YEARS));
  }
  if (take('educationLevel') && fields.educationLevel) next.educationLevel = fields.educationLevel;
  if (take('languages')) next.languages = union(values.languages, fields.languages, 10) as ProfileFormValues['languages'];
  if (take('expectedWage') && (fields.expectedWageMin != null || fields.expectedWageMax != null)) {
    next.wageMin = fields.expectedWageMin == null ? '' : String(fields.expectedWageMin);
    next.wageMax = fields.expectedWageMax == null ? '' : String(fields.expectedWageMax);
    next.wagePeriod = fields.wagePeriod ?? 'MONTHLY';
  }
  if (take('jobType') && fields.jobType) next.jobType = fields.jobType;
  if (take('shifts') && fields.shifts.length > 0) next.shifts = [...fields.shifts];
  return next;
}
