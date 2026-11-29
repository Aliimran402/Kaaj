import { z } from 'zod';
import { toAsciiDigits } from '../../lib/format';
import { BD_MOBILE } from '../employer-profile/schema';
import {
  EDUCATION_LEVELS,
  JOB_TYPES,
  LANGUAGES,
  MAX_EXPERIENCES,
  MAX_OTHER_OCCUPATIONS,
  MAX_SKILLS,
  SHIFTS,
  WAGE_PERIODS,
  type SeekerProfile,
  type SeekerProfileInput,
} from './types';

// Model: the profile form's rules. Messages are i18n keys (validation.*), and the rules match the server's
// (SeekerProfileController.ProfileRequest and SeekerProfile.update).

const MONTH = /^\d{4}-(0[1-9]|1[0-2])$/;
const MAX_WAGE = 10_000_000;

/** "২২,০০০" or "22000" → 22000; null for an empty box. Commas and spaces are allowed while typing. */
export function parseAmount(text: string): number | null {
  const digits = toAsciiDigits(text).replace(/[,\s]/g, '');
  return digits === '' ? null : Number(digits);
}

const amount = z
  .string()
  .trim()
  .refine((text) => {
    const digits = toAsciiDigits(text).replace(/[,\s]/g, '');
    return digits === '' || (/^[1-9]\d*$/.test(digits) && Number(digits) <= MAX_WAGE);
  }, 'validation.amount');

/** This month as "2026-11", to stop work history in the future. */
export function thisMonth(now: Date = new Date()): string {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
}

const experienceSchema = z
  .object({
    jobTitle: z.string().trim().min(1, 'validation.required').max(80, 'validation.tooLong'),
    employerName: z.string().trim().max(120, 'validation.tooLong'),
    place: z.string().trim().max(120, 'validation.tooLong'),
    startMonth: z.string().regex(MONTH, 'validation.month'),
    endMonth: z.string(),
    current: z.boolean(),
    description: z.string().trim().max(500, 'validation.tooLong'),
  })
  .superRefine((job, ctx) => {
    const now = thisMonth();
    if (MONTH.test(job.startMonth) && job.startMonth > now) {
      ctx.addIssue({ code: 'custom', path: ['startMonth'], message: 'validation.futureMonth' });
    }
    if (job.current) return;
    if (!MONTH.test(job.endMonth)) {
      ctx.addIssue({ code: 'custom', path: ['endMonth'], message: 'validation.month' });
    } else if (job.endMonth > now) {
      ctx.addIssue({ code: 'custom', path: ['endMonth'], message: 'validation.futureMonth' });
    } else if (MONTH.test(job.startMonth) && job.endMonth < job.startMonth) {
      ctx.addIssue({ code: 'custom', path: ['endMonth'], message: 'validation.endBeforeStart' });
    }
  });

export const profileSchema = z
  .object({
    fullName: z.string().trim().min(2, 'validation.nameLength').max(120, 'validation.nameLength'),
    phone: z
      .string()
      .trim()
      .min(1, 'validation.required')
      .refine((value) => BD_MOBILE.test(toAsciiDigits(value)), 'validation.phone'),
    homeArea: z.string().trim().min(1, 'validation.required').max(120, 'validation.tooLong'),
    homeLatitude: z.number().nullable(),
    homeLongitude: z.number().nullable(),
    languages: z.array(z.enum(LANGUAGES)),
    primaryOccupation: z.string().min(1, 'validation.occupationRequired'),
    otherOccupations: z.array(z.string()).max(MAX_OTHER_OCCUPATIONS, 'validation.tooMany'),
    skills: z.array(z.string()).max(MAX_SKILLS, 'validation.tooMany'),
    /** '' = not given; otherwise "0" … "40" from the list. */
    experienceYears: z.string(),
    educationLevel: z.union([z.literal(''), z.enum(EDUCATION_LEVELS)]),
    institution: z.string().trim().max(120, 'validation.tooLong'),
    preferredArea: z.string().trim().max(120, 'validation.tooLong'),
    wageMin: amount,
    wageMax: amount,
    wagePeriod: z.enum(WAGE_PERIODS),
    jobType: z.union([z.literal(''), z.enum(JOB_TYPES)]),
    shifts: z.array(z.enum(SHIFTS)),
    openToWork: z.boolean(),
    experiences: z.array(experienceSchema).max(MAX_EXPERIENCES, 'validation.tooMany'),
  })
  .superRefine((values, ctx) => {
    const min = parseAmount(values.wageMin);
    const max = parseAmount(values.wageMax);
    if (min != null && max != null && min > max) {
      ctx.addIssue({ code: 'custom', path: ['wageMax'], message: 'validation.wageRange' });
    }
  });

export type ProfileFormValues = z.infer<typeof profileSchema>;
export type ExperienceFormValues = ProfileFormValues['experiences'][number];

export const emptyExperience: ExperienceFormValues = {
  jobTitle: '',
  employerName: '',
  place: '',
  startMonth: '',
  endMonth: '',
  current: false,
  description: '',
};

const orNull = (text: string) => (text.trim() === '' ? null : text.trim());

/** The form's values as the API wants them: numbers as numbers, ASCII digits, empty boxes as null. */
export function toInput(values: ProfileFormValues): SeekerProfileInput {
  const wageMin = parseAmount(values.wageMin);
  const wageMax = parseAmount(values.wageMax);
  return {
    fullName: values.fullName.trim(),
    phone: toAsciiDigits(values.phone.trim()),
    homeArea: values.homeArea.trim(),
    homeLatitude: values.homeLatitude,
    homeLongitude: values.homeLongitude,
    languages: values.languages,
    primaryOccupation: values.primaryOccupation,
    otherOccupations: values.otherOccupations.filter((code) => code !== values.primaryOccupation),
    skills: values.skills,
    experienceYears: values.experienceYears === '' ? null : Number(values.experienceYears),
    educationLevel: values.educationLevel === '' ? null : values.educationLevel,
    institution: orNull(values.institution),
    preferredArea: orNull(values.preferredArea),
    expectedWageMin: wageMin,
    expectedWageMax: wageMax,
    wagePeriod: wageMin == null && wageMax == null ? null : values.wagePeriod,
    jobType: values.jobType === '' ? null : values.jobType,
    shifts: values.shifts,
    openToWork: values.openToWork,
    experiences: values.experiences.map((job) => ({
      jobTitle: job.jobTitle.trim(),
      employerName: orNull(job.employerName),
      place: orNull(job.place),
      startMonth: job.startMonth,
      endMonth: job.current ? null : job.endMonth,
      description: orNull(job.description),
    })),
  };
}

/** The saved profile as form values; a fresh form (Bangla, open to work, monthly wage) before the first save. */
export function toFormValues(profile: SeekerProfile | null | undefined): ProfileFormValues {
  return {
    fullName: profile?.fullName ?? '',
    phone: profile?.phone ?? '',
    homeArea: profile?.homeArea ?? '',
    homeLatitude: profile?.homeLatitude ?? null,
    homeLongitude: profile?.homeLongitude ?? null,
    languages: profile?.languages ?? ['BANGLA'],
    primaryOccupation: profile?.primaryOccupation ?? '',
    otherOccupations: profile?.otherOccupations ?? [],
    skills: profile?.skills ?? [],
    experienceYears: profile?.experienceYears == null ? '' : String(profile.experienceYears),
    educationLevel: profile?.educationLevel ?? '',
    institution: profile?.institution ?? '',
    preferredArea: profile?.preferredArea ?? '',
    wageMin: profile?.expectedWageMin == null ? '' : String(profile.expectedWageMin),
    wageMax: profile?.expectedWageMax == null ? '' : String(profile.expectedWageMax),
    wagePeriod: profile?.wagePeriod ?? 'MONTHLY',
    jobType: profile?.jobType ?? '',
    shifts: profile?.shifts ?? [],
    openToWork: profile?.openToWork ?? true,
    experiences: (profile?.experiences ?? []).map((job) => ({
      jobTitle: job.jobTitle,
      employerName: job.employerName ?? '',
      place: job.place ?? '',
      startMonth: job.startMonth,
      endMonth: job.endMonth ?? '',
      current: job.endMonth == null,
      description: job.description ?? '',
    })),
  };
}

/** The top-level fields the server can report errors for (ProblemDetail "errors"). */
export const PROFILE_FIELDS = [
  'fullName',
  'phone',
  'homeArea',
  'primaryOccupation',
  'institution',
  'preferredArea',
] as const;
