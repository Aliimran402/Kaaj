// Model: the shapes of the seeker module's data, matching the server's view records (SeekerViews.java) and the
// shared Taxonomy (occupations and skills).

export const LANGUAGES = ['BANGLA', 'ENGLISH_BASIC', 'ENGLISH_FLUENT', 'HINDI_URDU', 'ARABIC'] as const;
export type Language = (typeof LANGUAGES)[number];

export const EDUCATION_LEVELS = ['NO_FORMAL', 'PRIMARY', 'JUNIOR', 'SSC', 'HSC', 'DIPLOMA', 'BACHELOR', 'MASTERS'] as const;
export type EducationLevel = (typeof EDUCATION_LEVELS)[number];

export const WAGE_PERIODS = ['MONTHLY', 'DAILY'] as const;
export type WagePeriod = (typeof WAGE_PERIODS)[number];

export const JOB_TYPES = ['FULL_TIME', 'PART_TIME', 'TEMPORARY'] as const;
export type JobType = (typeof JOB_TYPES)[number];

export const SHIFTS = ['DAY', 'NIGHT', 'FLEXIBLE'] as const;
export type Shift = (typeof SHIFTS)[number];

/** The same limits as the server (SeekerProfile.java). */
export const MAX_OTHER_OCCUPATIONS = 4;
export const MAX_SKILLS = 15;
export const MAX_EXPERIENCES = 10;
export const MAX_EXPERIENCE_YEARS = 40;

/** The parts of the profile the completeness meter counts (Completeness.java). */
export type ProfileField =
  | 'primaryOccupation'
  | 'photo'
  | 'skills'
  | 'education'
  | 'expectedWage'
  | 'fullName'
  | 'phone'
  | 'experienceYears'
  | 'shifts'
  | 'homeArea'
  | 'preferredArea'
  | 'jobType';

export type Missing = { field: ProfileField; points: number };

/** SeekerViews.ExperienceView. Months as "2020-01"; endMonth null means they work there now. */
export type Experience = {
  jobTitle: string;
  employerName: string | null;
  place: string | null;
  startMonth: string;
  endMonth: string | null;
  current: boolean;
  description: string | null;
};

/** SeekerViews.ProfileView: the seeker's own profile (GET/PUT /api/v1/seeker/profile). */
export type SeekerProfile = {
  id: string;
  fullName: string;
  phone: string;
  /** Load it as an <img>: the session cookie goes with it. Changes whenever the photo does. */
  photoUrl: string | null;
  homeArea: string;
  homeLatitude: number | null;
  homeLongitude: number | null;
  languages: Language[];
  primaryOccupation: string;
  otherOccupations: string[];
  skills: string[];
  experienceYears: number | null;
  educationLevel: EducationLevel | null;
  institution: string | null;
  preferredArea: string | null;
  expectedWageMin: number | null;
  expectedWageMax: number | null;
  wagePeriod: WagePeriod | null;
  jobType: JobType | null;
  shifts: Shift[];
  openToWork: boolean;
  experiences: Experience[];
  /** 0–100 */
  completeness: number;
  /** What is still empty, biggest gain first. */
  missing: Missing[];
  createdAt: string;
  updatedAt: string;
};

/** SeekerProfileController.ProfileRequest: the whole form; an empty field is sent as null and cleared. */
export type SeekerProfileInput = {
  fullName: string;
  phone: string;
  homeArea: string;
  homeLatitude: number | null;
  homeLongitude: number | null;
  languages: Language[];
  primaryOccupation: string;
  otherOccupations: string[];
  skills: string[];
  experienceYears: number | null;
  educationLevel: EducationLevel | null;
  institution: string | null;
  preferredArea: string | null;
  expectedWageMin: number | null;
  expectedWageMax: number | null;
  wagePeriod: WagePeriod | null;
  jobType: JobType | null;
  shifts: Shift[];
  openToWork: boolean;
  experiences: {
    jobTitle: string;
    employerName: string | null;
    place: string | null;
    startMonth: string;
    endMonth: string | null;
    description: string | null;
  }[];
};

/** Taxonomy.Occupation (GET /api/v1/taxonomy/occupations) */
export type Occupation = { code: string; en: string; bn: string };

/** Taxonomy.Skill (GET /api/v1/taxonomy/skills) */
export type SkillSuggestion = { code: string; en: string; bn: string; occupations: string[] };

/** Common areas, suggested in the area fields (people may type any other). */
export const AREAS: readonly { en: string; bn: string }[] = [
  { en: 'Dhaka city', bn: 'ঢাকা শহর' },
  { en: 'Mirpur, Dhaka', bn: 'মিরপুর, ঢাকা' },
  { en: 'Uttara, Dhaka', bn: 'উত্তরা, ঢাকা' },
  { en: 'Mohammadpur, Dhaka', bn: 'মোহাম্মদপুর, ঢাকা' },
  { en: 'Badda, Dhaka', bn: 'বাড্ডা, ঢাকা' },
  { en: 'Jatrabari, Dhaka', bn: 'যাত্রাবাড়ী, ঢাকা' },
  { en: 'Old Dhaka', bn: 'পুরান ঢাকা' },
  { en: 'Savar, Dhaka', bn: 'সাভার, ঢাকা' },
  { en: 'Ashulia, Dhaka', bn: 'আশুলিয়া, ঢাকা' },
  { en: 'Keraniganj, Dhaka', bn: 'কেরানীগঞ্জ, ঢাকা' },
  { en: 'Tongi, Gazipur', bn: 'টঙ্গী, গাজীপুর' },
  { en: 'Gazipur', bn: 'গাজীপুর' },
  { en: 'Narayanganj', bn: 'নারায়ণগঞ্জ' },
  { en: 'Chattogram', bn: 'চট্টগ্রাম' },
  { en: 'Khulna', bn: 'খুলনা' },
  { en: 'Rajshahi', bn: 'রাজশাহী' },
  { en: 'Sylhet', bn: 'সিলেট' },
  { en: 'Cumilla', bn: 'কুমিল্লা' },
  { en: 'Bogura', bn: 'বগুড়া' },
];
