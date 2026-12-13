import { describe, expect, it } from 'vitest';
import { toFormValues } from '../seeker-profile/schema';
import { rakib } from '../seeker-profile/testData';
import { applyVoice } from './merge';
import type { VoiceFields } from './types';

const heard: VoiceFields = {
  fullName: 'Rakib Hasan',
  phone: '01812345678',
  homeArea: 'Uttara',
  preferredArea: 'Dhaka',
  primaryOccupation: 'pickup-driver',
  otherOccupations: ['driver', 'cook'],
  skills: ['heavy vehicle driving', 'Night driving'],
  experienceYears: 55,
  educationLevel: 'HSC',
  languages: ['BANGLA', 'HINDI_URDU'],
  expectedWageMin: 20000,
  expectedWageMax: 25000,
  wagePeriod: 'MONTHLY',
  jobType: 'PART_TIME',
  shifts: ['NIGHT'],
};

describe('applyVoice', () => {
  it('puts what the job seeker kept into the form: lists are added to, single values replaced', () => {
    const values = applyVoice(toFormValues(rakib), {
      fields: heard,
      selected: ['primaryOccupation', 'otherOccupations', 'skills', 'experienceYears', 'languages', 'expectedWage', 'shifts'],
    });
    expect(values.fullName).toBe('Md. Rakib Hasan'); // not ticked: unchanged
    expect(values.homeArea).toBe('Mirpur 10, Dhaka');
    expect(values.primaryOccupation).toBe('pickup-driver');
    // Rakib's "pickup-driver" moved to main; "driver" (his old main) stays only if said; no repeats
    expect(values.otherOccupations).toEqual(['driver', 'cook']);
    expect(values.skills).toEqual(['Heavy vehicle driving', 'Route knowledge – Dhaka', 'Vehicle maintenance', 'Night driving']);
    expect(values.experienceYears).toBe('40'); // the form's list stops at 40
    expect(values.languages).toEqual(['BANGLA', 'ENGLISH_BASIC', 'HINDI_URDU']);
    expect(values.wageMin).toBe('20000');
    expect(values.wageMax).toBe('25000');
    expect(values.shifts).toEqual(['NIGHT']);
    expect(values.jobType).toBe('FULL_TIME'); // not ticked
  });

  it('fills an empty form for a new profile', () => {
    const values = applyVoice(toFormValues(null), {
      fields: heard,
      selected: ['fullName', 'phone', 'homeArea', 'preferredArea', 'primaryOccupation', 'educationLevel', 'jobType'],
    });
    expect(values).toMatchObject({
      fullName: 'Rakib Hasan',
      phone: '01812345678',
      homeArea: 'Uttara',
      preferredArea: 'Dhaka',
      primaryOccupation: 'pickup-driver',
      otherOccupations: [],
      educationLevel: 'HSC',
      jobType: 'PART_TIME',
    });
  });
});
