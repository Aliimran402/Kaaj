import type { JobSummary, SearchOrigin } from '../jobs/types';
import type { Reason } from '../matching/types';

// Model: "Jobs for you" (M3-1), matching the server's MatchViews.FeedView.

/** What the job seeker can add to their profile for better matches (Feed.Missing); PROFILE: there is no profile. */
export const MISSING = ['PROFILE', 'HOME_AREA', 'SKILLS', 'EXPECTED_WAGE', 'SHIFTS'] as const;
export type Missing = (typeof MISSING)[number];

/** MatchViews.FeedItemView: a post's card, its score (0 to 1) and every reason, the biggest first. */
export type FeedItem = { job: JobSummary; score: number; reasons: Reason[] };

/** MatchViews.FeedView: one page of the feed. */
export type FeedPage = {
  items: FeedItem[];
  nextCursor: string | null;
  /** false without a profile: nothing can be matched yet. */
  ready: boolean;
  /** false while the profile has no AI vector yet (just saved): the order comes from the facts alone. */
  personalised: boolean;
  /** How far the job seeker will travel, 10 km until they choose. */
  radiusKm: number;
  /** Their home area, where distances are measured from; null without a pin. */
  origin: SearchOrigin | null;
  missing: Missing[];
  /** Posts left out because they ask for a licence or certificate the job seeker hasn't verified. */
  needDocuments: number;
};

/** The distances offered as chips; the server takes any whole number from 1 to 100. */
export const RADIUS_CHOICES = [5, 10, 20, 50] as const;
