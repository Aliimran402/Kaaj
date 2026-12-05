import type { FieldErrors } from 'react-hook-form';
import { z } from 'zod';
import { toAsciiDigits } from '../../lib/format';
import { certificateCode, licenceCode, parseCode } from '../documents/codes';
import { LICENCE_CLASSES } from '../documents/types';
import type { EmployerProfile } from '../employer-profile/types';
import { parseAmount } from '../seeker-profile/schema';
import { JOB_TYPES, SHIFTS, WAGE_PERIODS } from '../seeker-profile/types';
import { MAX_EXPERIENCE_YEARS, MAX_OPENINGS, MAX_SKILLS, type Job, type JobInput } from './types';

// Model: the "Post a job" form's rules. Messages are i18n keys (validation.*), and the rules match the server's
// (JobRules.java). There are two levels, like on the server:
//   * jobSchema: always. A draft needs only a title, but whatever is filled in must be valid.
//   * publishProblems: before a post goes live. It also needs a description, a category, the wage range, the working
//     hours, and a place (an area and a map pin) unless the job is remote.
// The closing date has its own rules (deadline.ts), since they depend on the day and on when the post went live.

const MAX_WAGE = 10_000_000;
const TIME = /^([01]\d|2[0-3]):[0-5]\d$/;

/** "১২" or "12" → 12; null for an empty box. */
export function parseCount(text: string): number | null {
  const digits = toAsciiDigits(text).trim();
  return digits === '' ? null : Number(digits);
}

const count = (min: number, max: number, message: string) =>
  z
    .string()
    .trim()
    .refine((text) => {
      const digits = toAsciiDigits(text);
      return digits === '' || (/^\d+$/.test(digits) && Number(digits) >= min && Number(digits) <= max);
    }, message);

const amount = z
  .string()
  .trim()
  .refine((text) => {
    const digits = toAsciiDigits(text).replace(/[,\s]/g, '');
    return digits === '' || (/^[1-9]\d*$/.test(digits) && Number(digits) <= MAX_WAGE);
  }, 'validation.amount');

const time = z.string().refine((value) => value === '' || TIME.test(value), 'validation.time');

export const jobSchema = z
  .object({
    titleBn: z.string().trim().max(120, 'validation.jobTitle'),
    titleEn: z.string().trim().max(120, 'validation.jobTitle'),
    descriptionBn: z.string().trim().max(4000, 'validation.tooLong'),
    descriptionEn: z.string().trim().max(4000, 'validation.tooLong'),
    occupation: z.string(),
    jobType: z.enum(JOB_TYPES),
    openings: count(1, MAX_OPENINGS, 'validation.openings'),
    deadline: z.string(), // "2026-12-31" from the date box, or '' for none
    wageMin: amount,
    wageMax: amount,
    wagePeriod: z.enum(WAGE_PERIODS),
    shift: z.enum(SHIFTS),
    startTime: time,
    endTime: time,
    remote: z.boolean(),
    areaName: z.string().trim().max(120, 'validation.tooLong'),
    latitude: z.number().nullable(),
    longitude: z.number().nullable(),
    minExperienceYears: count(0, MAX_EXPERIENCE_YEARS, 'validation.experienceYears'),
    skills: z.array(z.string()).max(MAX_SKILLS, 'validation.tooMany'),
    licenceClass: z.union([z.enum(LICENCE_CLASSES), z.literal('')]),
    professionalLicence: z.boolean(),
    certificate: z.boolean(),
  })
  .superRefine((job, ctx) => {
    const titleBn = job.titleBn.trim();
    const titleEn = job.titleEn.trim();
    if (!titleBn && !titleEn) ctx.addIssue({ code: 'custom', path: ['titleBn'], message: 'validation.jobTitle' });
    if (titleBn && titleBn.length < 2) ctx.addIssue({ code: 'custom', path: ['titleBn'], message: 'validation.jobTitle' });
    if (titleEn && titleEn.length < 2) ctx.addIssue({ code: 'custom', path: ['titleEn'], message: 'validation.jobTitle' });

    const min = parseAmount(job.wageMin);
    const max = parseAmount(job.wageMax);
    if (min != null && max != null && min > 0 && max > 0 && min > max) {
      ctx.addIssue({ code: 'custom', path: ['wageMax'], message: 'validation.wageRange' });
    }
    // Working hours: both ends, or neither (in a draft)
    if (job.startTime !== '' && job.endTime === '') {
      ctx.addIssue({ code: 'custom', path: ['endTime'], message: 'validation.time' });
    }
    if (job.endTime !== '' && job.startTime === '') {
      ctx.addIssue({ code: 'custom', path: ['startTime'], message: 'validation.time' });
    }
  });

export type JobFormValues = z.infer<typeof jobSchema>;
export type JobField = keyof JobFormValues;

/** What a post still needs before it can go live, as [field, message key], in the order of the form. */
export function publishProblems(values: JobFormValues): [JobField, string][] {
  const problems: [JobField, string][] = [];
  if (!values.occupation) problems.push(['occupation', 'validation.jobCategory']);
  if (!values.descriptionBn.trim() && !values.descriptionEn.trim()) {
    problems.push(['descriptionBn', 'validation.jobDescription']);
  }
  if (!values.wageMin.trim()) problems.push(['wageMin', 'validation.wageRequired']);
  if (!values.wageMax.trim()) problems.push(['wageMax', 'validation.wageRequired']);
  if (!values.startTime) problems.push(['startTime', 'validation.hoursRequired']);
  if (!values.endTime) problems.push(['endTime', 'validation.hoursRequired']);
  if (!values.remote) {
    if (!values.areaName.trim()) problems.push(['areaName', 'validation.required']);
    if (values.latitude == null || values.longitude == null) problems.push(['latitude', 'validation.pinRequired']);
  }
  return problems;
}

/** The form's four steps, and the fields on each, to show the step with the first problem. */
export const STEP_FIELDS: readonly (readonly JobField[])[] = [
  ['titleBn', 'titleEn', 'occupation', 'jobType', 'openings', 'deadline', 'descriptionBn', 'descriptionEn'],
  ['wageMin', 'wageMax', 'wagePeriod', 'shift', 'startTime', 'endTime'],
  ['remote', 'areaName', 'latitude', 'longitude'],
  ['minExperienceYears', 'skills', 'licenceClass', 'professionalLicence', 'certificate'],
];

export function stepOf(field: string): number {
  const step = STEP_FIELDS.findIndex((fields) => (fields as readonly string[]).includes(field));
  return step === -1 ? 0 : step;
}

/** The first step that has an error, so the form can show it. */
export function firstStepWithError(errors: FieldErrors<JobFormValues>): number {
  const steps = Object.keys(errors).map(stepOf);
  return steps.length === 0 ? 0 : Math.min(...steps);
}

/** The step a server rule error (JobRules.java, "job.wage.required") belongs to; null for the others. */
export function stepOfCode(code: string | undefined): number | null {
  const rule = /^job\.([a-z]+)\./.exec(code ?? '')?.[1];
  if (!rule) return null;
  if (['title', 'description', 'category', 'openings', 'deadline'].includes(rule)) return 0;
  if (['wage', 'hours'].includes(rule)) return 1;
  if (['location', 'area'].includes(rule)) return 2;
  if (['experience', 'skills', 'skill', 'documents', 'document'].includes(rule)) return 3;
  return null;
}

const text = (value: string) => value.trim() || null;

/** The form's values as the API wants them: numbers with ASCII digits, "08:00-18:00", DocumentCodes. */
export function toInput(values: JobFormValues): JobInput {
  const requiredDocuments: string[] = [];
  if (values.licenceClass) requiredDocuments.push(licenceCode(values.licenceClass, values.professionalLicence));
  if (values.certificate && values.occupation) requiredDocuments.push(certificateCode(values.occupation));
  return {
    titleBn: text(values.titleBn),
    titleEn: text(values.titleEn),
    descriptionBn: text(values.descriptionBn),
    descriptionEn: text(values.descriptionEn),
    occupation: values.occupation || null,
    jobType: values.jobType,
    shift: values.shift,
    hours: values.startTime && values.endTime ? `${values.startTime}-${values.endTime}` : null,
    openings: parseCount(values.openings),
    wageMin: parseAmount(values.wageMin),
    wageMax: parseAmount(values.wageMax),
    wagePeriod: values.wagePeriod,
    latitude: values.remote ? null : values.latitude,
    longitude: values.remote ? null : values.longitude,
    areaName: text(values.areaName),
    remote: values.remote,
    minExperienceYears: parseCount(values.minExperienceYears),
    skills: values.skills,
    requiredDocuments,
    deadline: values.deadline || null,
  };
}

/**
 * A saved post as form values. A new post starts with the business's own place (the employer profile's address and
 * map pin), since most employers hire for where they are.
 */
export function toFormValues(job: Job | null, profile: EmployerProfile | null | undefined): JobFormValues {
  const [start = '', end = ''] = job?.hours?.split('-') ?? [];
  const codes = (job?.requiredDocuments ?? []).map(parseCode);
  const licence = codes.find((code) => code?.kind === 'licence');
  const certificate = codes.some((code) => code?.kind === 'certificate');
  return {
    titleBn: job?.titleBn ?? '',
    // A title given in one language is copied to the other on the server: show it once.
    titleEn: job && job.titleEn !== job.titleBn ? job.titleEn : '',
    descriptionBn: job?.descriptionBn ?? '',
    descriptionEn: job && job.descriptionEn !== job.descriptionBn ? (job.descriptionEn ?? '') : '',
    occupation: job?.occupation ?? '',
    jobType: job?.jobType ?? 'FULL_TIME',
    openings: String(job?.openings ?? 1),
    deadline: job?.deadline ?? '',
    wageMin: job?.wageMin != null ? String(job.wageMin) : '',
    wageMax: job?.wageMax != null ? String(job.wageMax) : '',
    wagePeriod: job?.wagePeriod ?? 'MONTHLY',
    shift: job?.shift ?? 'DAY',
    startTime: start,
    endTime: end,
    remote: job?.remote ?? false,
    areaName: job ? (job.areaName ?? '') : (profile?.address ?? ''),
    latitude: job ? job.latitude : (profile?.latitude ?? null),
    longitude: job ? job.longitude : (profile?.longitude ?? null),
    minExperienceYears: job?.minExperienceYears != null ? String(job.minExperienceYears) : '',
    skills: job?.skills ?? [],
    licenceClass: licence?.kind === 'licence' ? licence.licenceClass : '',
    professionalLicence: licence?.kind === 'licence' ? licence.professional : false,
    certificate,
  };
}

/** The fields the server can report errors for (ProblemDetail "errors" of Bean Validation). */
export const JOB_FIELDS = [
  'titleBn',
  'titleEn',
  'descriptionBn',
  'descriptionEn',
  'occupation',
  'openings',
  'wageMin',
  'wageMax',
  'areaName',
  'latitude',
  'minExperienceYears',
  'skills',
] as const;
