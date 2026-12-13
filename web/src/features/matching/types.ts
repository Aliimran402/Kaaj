// Model: why a job and a person fit (M3-1 and M3-2), matching the server's MatchViews.java. The server sends codes
// and numbers; matchText.ts turns them into Bangla or English.

/** MatchScorer.ReasonCode: why a post suits a person, the biggest reason first. */
export const REASON_CODES = [
  'LICENCE_OK',
  'CERTIFICATE_OK',
  'SKILLS_MATCH',
  'OCCUPATION_MATCH',
  'SIMILAR_WORK',
  'NEAR_HOME',
  'WAGE_OK',
  'EXPERIENCE_OK',
  'SHIFT_OK',
  'VERIFIED_EMPLOYER',
] as const;
export type ReasonCode = (typeof REASON_CODES)[number];

/** MatchScorer.GapCode: what a person lacks for a post (the employer sees them as chips). */
export const GAP_CODES = [
  'MISSING_DOCUMENT',
  'MISSING_SKILL',
  'LESS_EXPERIENCE',
  'BEYOND_RADIUS',
  'NO_HOME_AREA',
  'WAGE_ABOVE_OFFER',
  'SHIFT_MISMATCH',
] as const;
export type GapCode = (typeof GAP_CODES)[number];

/**
 * The values that come with a code: NEAR_HOME {km}, SKILLS_MATCH {matched, asked}, EXPERIENCE_OK and LESS_EXPERIENCE
 * {years, asked}, SHIFT_OK and SHIFT_MISMATCH {shift}, MISSING_DOCUMENT {document} (a DocumentCode), MISSING_SKILL
 * {skill} (as the post words it), BEYOND_RADIUS {km, radius}, WAGE_ABOVE_OFFER {expected, offered} (taka a month).
 */
export type MatchValues = Record<string, string | number>;

/** MatchViews.ReasonView */
export type Reason = { code: ReasonCode; values: MatchValues };

/** MatchViews.GapView */
export type Gap = { code: GapCode; values: MatchValues };

/** MatchViews.MatchView: the score (0 to 1), every reason (biggest first), the gaps, and the post's skills they have. */
export type MatchSummary = { score: number; reasons: Reason[]; gaps: Gap[]; matchedSkills: string[] };
