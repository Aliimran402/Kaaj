import { MIRPUR_10, nightGuardJob, pickupJob, welderJob } from '../jobs/testData';
import type { FeedPage } from './types';

// Test data for "Jobs for you" (made-up businesses and jobs).

/** A page for Rakib, who lives in Mirpur 10: the pickup driver post first, with five reasons. */
export function feedPage(extra: Partial<FeedPage> = {}): FeedPage {
  return {
    items: [
      {
        job: pickupJob,
        score: 0.91,
        reasons: [
          { code: 'CERTIFICATE_OK', values: {} },
          { code: 'SKILLS_MATCH', values: { matched: 2, asked: 3 } },
          { code: 'NEAR_HOME', values: { km: 3.2 } },
          { code: 'WAGE_OK', values: {} },
          { code: 'SHIFT_OK', values: { shift: 'DAY' } },
        ],
      },
      { job: welderJob, score: 0.74, reasons: [{ code: 'SIMILAR_WORK', values: {} }] },
      { job: nightGuardJob, score: 0.55, reasons: [] },
    ],
    nextCursor: null,
    ready: true,
    personalised: true,
    radiusKm: 10,
    origin: { latitude: MIRPUR_10.lat, longitude: MIRPUR_10.lng, source: 'HOME', area: 'Mirpur 10' },
    missing: [],
    needDocuments: 0,
    ...extra,
  };
}
