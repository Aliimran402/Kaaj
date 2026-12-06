import { describe, expect, it } from 'vitest';
import { jobSchema, publishProblems, stepOfCode, toFormValues, toInput, type JobFormValues } from './schema';
import { draftJob, liveJob, verifiedProfile } from './testData';

const complete: JobFormValues = toFormValues(liveJob, verifiedProfile);

function errorsOf(values: JobFormValues): Record<string, string> {
  const result = jobSchema.safeParse(values);
  if (result.success) return {};
  return Object.fromEntries(result.error.issues.map((issue) => [issue.path.join('.'), issue.message]));
}

describe('the job post form rules', () => {
  it('lets a draft be saved with only a title, in either language', () => {
    const empty = toFormValues(null, null);
    expect(errorsOf({ ...empty, titleBn: 'ওয়েল্ডার' })).toEqual({});
    expect(errorsOf({ ...empty, titleEn: 'Welder' })).toEqual({});
    expect(errorsOf(empty)).toEqual({ titleBn: 'validation.jobTitle' });
    expect(errorsOf({ ...empty, titleBn: 'A' })).toEqual({ titleBn: 'validation.jobTitle' });
  });

  it('checks whatever is filled in: wage, openings, experience and hours', () => {
    expect(errorsOf({ ...complete, wageMin: '25000' })).toEqual({ wageMax: 'validation.wageRange' });
    expect(errorsOf({ ...complete, wageMin: '0' })).toEqual({ wageMin: 'validation.amount' });
    expect(errorsOf({ ...complete, openings: '0' })).toEqual({ openings: 'validation.openings' });
    expect(errorsOf({ ...complete, openings: '১০০১' })).toEqual({ openings: 'validation.openings' });
    expect(errorsOf({ ...complete, minExperienceYears: '51' })).toEqual({ minExperienceYears: 'validation.experienceYears' });
    expect(errorsOf({ ...complete, endTime: '' })).toEqual({ endTime: 'validation.time' });
    expect(errorsOf({ ...complete, wageMin: '১৫,০০০', openings: '২' })).toEqual({});
  });

  it('says what a post still needs before it can go live', () => {
    expect(publishProblems(complete)).toEqual([]);
    expect(publishProblems(toFormValues(null, null)).map(([field]) => field)).toEqual([
      'occupation',
      'descriptionBn',
      'wageMin',
      'wageMax',
      'startTime',
      'endTime',
      'areaName',
      'latitude',
    ]);
    // A remote job needs no place
    expect(publishProblems({ ...complete, remote: true, areaName: '', latitude: null, longitude: null })).toEqual([]);
    // A description in English only is enough
    expect(publishProblems({ ...complete, descriptionBn: '', descriptionEn: 'Drive a pickup.' })).toEqual([]);
  });

  it('sends what the API expects: ASCII numbers, one hours text and DocumentCodes', () => {
    const input = toInput({
      ...complete,
      titleEn: '',
      wageMin: '১৫,০০০',
      wageMax: '২০০০০',
      openings: '৩',
      startTime: '20:00',
      endTime: '06:00',
      shift: 'NIGHT',
      licenceClass: 'HEAVY',
      professionalLicence: true,
      certificate: true,
    });
    expect(input).toMatchObject({
      titleBn: 'পিকআপ ড্রাইভার',
      titleEn: null,
      wageMin: 15000,
      wageMax: 20000,
      openings: 3,
      hours: '20:00-06:00',
      shift: 'NIGHT',
      requiredDocuments: ['DRIVING_PRO_HEAVY', 'CERT:pickup-driver'],
    });
    expect(toInput({ ...complete, remote: true })).toMatchObject({ remote: true, latitude: null, longitude: null });
    expect(toInput(toFormValues(null, null))).toMatchObject({ hours: null, openings: 1, wageMin: null, requiredDocuments: [] });
  });

  it('fills the form from a saved post, and a new post from the business profile', () => {
    expect(complete).toMatchObject({
      titleBn: 'পিকআপ ড্রাইভার',
      titleEn: 'Pickup driver',
      startTime: '08:00',
      endTime: '18:00',
      wageMin: '15000',
      licenceClass: 'LIGHT',
      professionalLicence: true,
      certificate: false,
    });
    // A title the server copied to the other language is shown once
    expect(toFormValues({ ...draftJob, titleEn: draftJob.titleBn }, null).titleEn).toBe('');
    expect(toFormValues(null, verifiedProfile)).toMatchObject({
      areaName: 'Station Road, Tongi',
      latitude: 23.8916,
      longitude: 90.4023,
      openings: '1',
      wagePeriod: 'MONTHLY',
    });
  });

  it("finds the step of a server rule's error", () => {
    expect(stepOfCode('job.title.required')).toBe(0);
    expect(stepOfCode('job.wage.required')).toBe(1);
    expect(stepOfCode('job.location.required')).toBe(2);
    expect(stepOfCode('job.document.unknown')).toBe(3);
    expect(stepOfCode('job.employer-profile-missing')).toBeNull();
    expect(stepOfCode(undefined)).toBeNull();
  });
});
