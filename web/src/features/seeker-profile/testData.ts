import type { Occupation, SeekerProfile, SkillSuggestion } from './types';

// Test data for the job seeker profile tests (a made-up person, like Rakib in the Figma design).

export const occupations: Occupation[] = [
  { code: 'driver', en: 'Driver', bn: 'ড্রাইভার' },
  { code: 'pickup-driver', en: 'Pickup / truck driver', bn: 'পিকআপ / ট্রাক ড্রাইভার' },
  { code: 'cook', en: 'Cook', bn: 'বাবুর্চি' },
];

export const skills: SkillSuggestion[] = [
  { code: 'heavy-vehicle', en: 'Heavy vehicle driving', bn: 'ভারী যান চালানো', occupations: ['driver', 'pickup-driver'] },
  { code: 'route-dhaka', en: 'Route knowledge – Dhaka', bn: 'রুট জ্ঞান – ঢাকা', occupations: ['driver'] },
  { code: 'bangla-cooking', en: 'Bangladeshi cooking', bn: 'দেশি রান্না', occupations: ['cook'] },
];

/** Everything but education and shifts, like the Figma "My profile" screen. */
export const rakib: SeekerProfile = {
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5b01',
  fullName: 'Md. Rakib Hasan',
  phone: '01712345678',
  photoUrl: null,
  homeArea: 'Mirpur 10, Dhaka',
  homeLatitude: null,
  homeLongitude: null,
  languages: ['BANGLA', 'ENGLISH_BASIC'],
  primaryOccupation: 'driver',
  otherOccupations: ['pickup-driver'],
  skills: ['Heavy vehicle driving', 'Route knowledge – Dhaka', 'Vehicle maintenance'],
  experienceYears: 6,
  educationLevel: null,
  institution: null,
  preferredArea: 'Dhaka city',
  expectedWageMin: 22000,
  expectedWageMax: 28000,
  wagePeriod: 'MONTHLY',
  jobType: 'FULL_TIME',
  shifts: [],
  openToWork: true,
  experiences: [
    {
      jobTitle: 'Driver',
      employerName: 'Bismillah Transport',
      place: 'Dhaka',
      startMonth: '2020-01',
      endMonth: null,
      current: true,
      description: 'Safe passenger and goods transport across Dhaka',
    },
  ],
  completeness: 72,
  missing: [
    { field: 'photo', points: 10 },
    { field: 'education', points: 10 },
    { field: 'shifts', points: 8 },
  ],
  createdAt: '2026-11-29T06:00:00Z',
  updatedAt: '2026-11-29T06:00:00Z',
};

/** The answers every page needs besides the profile itself. */
export const taxonomyApi = {
  'GET /api/v1/taxonomy/occupations': { status: 200, body: occupations },
  'GET /api/v1/taxonomy/skills': { status: 200, body: skills },
};
