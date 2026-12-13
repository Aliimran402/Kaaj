import type { EducationLevel, JobType, Language, Shift, WagePeriod } from '../seeker-profile/types';

// Model: the voice profile's data (M3-3), matching the server's views (VoiceProfileController.java).

/** VoiceProfileService.Settings: whether an AI listens to the recording, and the limits. */
export type VoiceSettings = { aiEnabled: boolean; maxSeconds: number; perDay: number };

/** The parts of the profile a voice note can fill, in the order the review shows them (VoiceDraft.FIELDS). */
export const VOICE_FIELDS = [
  'fullName',
  'primaryOccupation',
  'otherOccupations',
  'skills',
  'experienceYears',
  'homeArea',
  'preferredArea',
  'expectedWage',
  'jobType',
  'shifts',
  'educationLevel',
  'languages',
  'phone',
] as const;
export type VoiceField = (typeof VOICE_FIELDS)[number];

/** VoiceFieldsView: the suggested values; null or empty for anything that wasn't said. */
export type VoiceFields = {
  fullName: string | null;
  phone: string | null;
  homeArea: string | null;
  preferredArea: string | null;
  primaryOccupation: string | null;
  otherOccupations: string[];
  skills: string[];
  experienceYears: number | null;
  educationLevel: EducationLevel | null;
  languages: Language[];
  expectedWageMin: number | null;
  expectedWageMax: number | null;
  wagePeriod: WagePeriod | null;
  jobType: JobType | null;
  shifts: Shift[];
};

/** VoiceProfileView */
export type VoiceResult = {
  transcript: string;
  /** AI: Gemini listened to the recording; RULES: Kaaj's rules read the words. */
  source: 'AI' | 'RULES';
  fields: VoiceFields;
  heard: VoiceField[];
  notHeard: VoiceField[];
};

/** What the review hands to the profile form: the suggestions and the ones the job seeker kept. */
export type VoiceChoice = { fields: VoiceFields; selected: VoiceField[] };
