import { licenceCode, parseCode } from '../documents/codes';
import type { LicenceClass } from '../documents/types';
import type { JobFormValues } from './schema';
import { MAX_SKILLS, type JobDraft } from './types';

// Model: the job-post assistant's draft (M3-5) and what the employer does with it before it fills the form: answer a
// question with a tap (a line added to both descriptions, a driving licence), then "Use this draft".

const TIME = /^([01]\d|2[0-3]):[0-5]\d$/;

/**
 * The draft as form values, only for what the draft has: the rest of the form (the business's address and map pin,
 * the closing date) stays as it is. A category the list doesn't have is left out; skills are kept in the employer's
 * language. Nothing is saved: the employer checks every step before publishing.
 */
export function draftValues(
  draft: JobDraft,
  english: boolean,
  occupationCodes: readonly string[],
): Partial<JobFormValues> {
  const values: Partial<JobFormValues> = {};
  const titleBn = draft.titleBn?.trim() ?? '';
  const titleEn = draft.titleEn?.trim() ?? '';
  if (titleBn || titleEn) {
    values.titleBn = titleBn || titleEn;
    // Shown once when both are the same, like a saved post (toFormValues)
    values.titleEn = titleEn && titleEn !== values.titleBn ? titleEn : '';
  }
  const descriptionBn = draft.descriptionBn?.trim() ?? '';
  const descriptionEn = draft.descriptionEn?.trim() ?? '';
  if (descriptionBn || descriptionEn) {
    values.descriptionBn = descriptionBn || descriptionEn;
    values.descriptionEn = descriptionEn && descriptionEn !== values.descriptionBn ? descriptionEn : '';
  }
  if (draft.occupation && occupationCodes.includes(draft.occupation)) values.occupation = draft.occupation;
  if (draft.jobType) values.jobType = draft.jobType;
  if (draft.shift) values.shift = draft.shift;
  if (draft.openings != null) values.openings = String(draft.openings);
  if (draft.wageMin != null || draft.wageMax != null) {
    // One amount is a fixed wage: the same lowest and highest, as the form's hint says
    values.wageMin = String(draft.wageMin ?? draft.wageMax);
    values.wageMax = String(draft.wageMax ?? draft.wageMin);
  }
  if (draft.wagePeriod) values.wagePeriod = draft.wagePeriod;
  const [start = '', end = ''] = draft.hours?.split('-') ?? [];
  if (TIME.test(start) && TIME.test(end)) {
    values.startTime = start;
    values.endTime = end;
  }
  if (draft.areaName?.trim()) values.areaName = draft.areaName.trim();
  const skills = [...new Set(draft.skills.map((skill) => (english ? skill.en : skill.bn)).filter(Boolean))];
  if (skills.length > 0) values.skills = skills.slice(0, MAX_SKILLS);
  const codes = draft.requiredDocuments.map(parseCode);
  const licence = codes.find((code) => code?.kind === 'licence');
  if (licence?.kind === 'licence') {
    values.licenceClass = licence.licenceClass;
    values.professionalLicence = licence.professional;
  }
  if (values.occupation && codes.some((code) => code?.kind === 'certificate')) values.certificate = true;
  return values;
}

/** Adds a sentence to both descriptions (an answer to "Which day is the weekly holiday?", …). */
export function withLine(draft: JobDraft, bn: string, en: string): JobDraft {
  const add = (text: string | null, line: string) => (text?.trim() ? `${text.trim()}\n${line}` : line);
  return { ...draft, descriptionBn: add(draft.descriptionBn, bn), descriptionEn: add(draft.descriptionEn, en) };
}

/** The driving licence the job needs (the answer to "Which licence?"); null: none. */
export function withLicence(draft: JobDraft, licenceClass: LicenceClass | null, professional: boolean): JobDraft {
  const others = draft.requiredDocuments.filter((code) => parseCode(code)?.kind !== 'licence');
  return {
    ...draft,
    requiredDocuments: licenceClass ? [licenceCode(licenceClass, professional), ...others] : others,
  };
}


/** Made-up sentences an employer might type: Banglish, Bangla and English. */
export const EXAMPLES = [
  '2 jon pickup driver lagbe, Tongi, beton 16-20 hajar, sokal 8ta theke sondha 6ta',
  'টঙ্গীতে ৩ জন নিরাপত্তা প্রহরী দরকার, বেতন ১২০০০ টাকা, রাত ১০টা থেকে সকাল ৬টা',
  'Need two delivery riders in Mirpur, Tk 600 per day, 9am to 5pm',
];
