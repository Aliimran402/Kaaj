import { describe, expect, it } from 'vitest';
import { emptyExperience, parseAmount, profileSchema, thisMonth, toFormValues, toInput, type ProfileFormValues } from './schema';
import { rakib } from './testData';

const valid: ProfileFormValues = {
  ...toFormValues(null),
  fullName: 'Md. Rakib Hasan',
  phone: '০১৭১২-৩৪৫৬৭৮',
  homeArea: 'Mirpur 10, Dhaka',
  primaryOccupation: 'driver',
};

function messages(values: ProfileFormValues): Record<string, string> {
  const result = profileSchema.safeParse(values);
  if (result.success) return {};
  const firstPerField: Record<string, string> = {};
  for (const issue of result.error.issues) firstPerField[issue.path.join('.')] ??= issue.message;
  return firstPerField;
}

describe('the profile form rules', () => {
  it('needs only the name, a Bangladeshi mobile number, the home area and the main occupation', () => {
    expect(messages(valid)).toEqual({});
    expect(messages(toFormValues(null))).toEqual({
      fullName: 'validation.nameLength',
      phone: 'validation.required',
      homeArea: 'validation.required',
      primaryOccupation: 'validation.occupationRequired',
    });
    expect(messages({ ...valid, phone: '12345' })).toEqual({ phone: 'validation.phone' });
  });

  it('reads wages typed with Bangla digits and commas, and wants the lowest first', () => {
    expect(parseAmount('২২,০০০')).toBe(22000);
    expect(parseAmount(' ')).toBeNull();
    expect(messages({ ...valid, wageMin: '২২,০০০', wageMax: '28000' })).toEqual({});
    expect(messages({ ...valid, wageMin: '30000', wageMax: '20000' })).toEqual({ wageMax: 'validation.wageRange' });
    expect(messages({ ...valid, wageMin: '0' })).toEqual({ wageMin: 'validation.amount' });
    expect(messages({ ...valid, wageMax: 'অনেক' })).toEqual({ wageMax: 'validation.amount' });
  });

  it('checks the work history dates', () => {
    const job = { ...emptyExperience, jobTitle: 'Driver', startMonth: '2020-01' };
    const future = (() => {
      const now = new Date();
      return thisMonth(new Date(now.getFullYear() + 1, now.getMonth(), 1));
    })();
    expect(messages({ ...valid, experiences: [{ ...job, current: true }] })).toEqual({});
    expect(messages({ ...valid, experiences: [{ ...job, endMonth: '2022-06' }] })).toEqual({});
    expect(messages({ ...valid, experiences: [job] })).toEqual({ 'experiences.0.endMonth': 'validation.month' });
    expect(messages({ ...valid, experiences: [{ ...job, endMonth: '2019-12' }] })).toEqual({
      'experiences.0.endMonth': 'validation.endBeforeStart',
    });
    expect(messages({ ...valid, experiences: [{ ...job, startMonth: future, current: true }] })).toEqual({
      'experiences.0.startMonth': 'validation.futureMonth',
    });
    expect(messages({ ...valid, experiences: [{ ...job, jobTitle: ' ', current: true }] })).toEqual({
      'experiences.0.jobTitle': 'validation.required',
    });
  });

  it('sends the API numbers, ASCII digits and null for empty boxes', () => {
    const input = toInput({
      ...valid,
      otherOccupations: ['pickup-driver', 'driver'],
      experienceYears: '6',
      wageMin: '২২,০০০',
      wageMax: '',
      institution: '  ',
      experiences: [{ ...emptyExperience, jobTitle: ' Driver ', startMonth: '2020-01', endMonth: '2021-01', current: true }],
    });
    expect(input).toMatchObject({
      phone: '01712-345678',
      otherOccupations: ['pickup-driver'],
      experienceYears: 6,
      expectedWageMin: 22000,
      expectedWageMax: null,
      wagePeriod: 'MONTHLY',
      educationLevel: null,
      institution: null,
      jobType: null,
      experiences: [{ jobTitle: 'Driver', employerName: null, place: null, startMonth: '2020-01', endMonth: null, description: null }],
    });
    expect(toInput(valid).wagePeriod).toBeNull(); // no wage, no period
  });

  it('fills the form from a saved profile and sends the same profile back', () => {
    const values = toFormValues(rakib);
    expect(values.experienceYears).toBe('6');
    expect(values.experiences[0]).toMatchObject({ current: true, endMonth: '' });
    expect(messages(values)).toEqual({});
    expect(toInput(values)).toMatchObject({
      fullName: rakib.fullName,
      phone: rakib.phone,
      languages: rakib.languages,
      otherOccupations: rakib.otherOccupations,
      skills: rakib.skills,
      expectedWageMin: 22000,
      expectedWageMax: 28000,
      jobType: 'FULL_TIME',
      shifts: [],
    });
  });
});
