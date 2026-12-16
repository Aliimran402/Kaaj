import type { TFunction } from 'i18next';
import type { BusinessProfile, RecentReview } from './api';

// These fictional profiles live only in the UI. Their IDs cannot match a real employer UUID.
export function exampleProfiles(t: TFunction): BusinessProfile[] {
  const examples = [
    {
      id: 'sample-kitchen', name: t('reviews.examples.kitchen'), kind: 'SME',
      entries: [[5, t('reviews.examples.kitchen1')], [4, t('reviews.examples.kitchen2')]],
    },
    {
      id: 'sample-delivery', name: t('reviews.examples.delivery'), kind: 'COMPANY',
      entries: [[4, t('reviews.examples.delivery1')], [3, t('reviews.examples.delivery2')]],
    },
    {
      id: 'sample-print', name: t('reviews.examples.print'), kind: 'SME',
      entries: [[4, t('reviews.examples.print1')], [5, t('reviews.examples.print2')]],
    },
  ] as const;
  return examples.map(({ id, name, kind, entries }) => ({
    business: { id, name, kind, verified: false, createdAt: null, verifiedAt: null },
    openings: [],
    rating: { average: entries.reduce<number>((sum, [rating]) => sum + rating, 0) / entries.length, total: entries.length },
    reviews: entries.map(([rating, comment], i) => ({ id: id + i, rating, comment, updatedAt: '' })),
    hasMore: false, canReview: false, ownReview: null,
  }));
}

export function exampleFeed(t: TFunction): RecentReview[] {
  const profiles = exampleProfiles(t);
  // Interleave the businesses so their two reviews are never side by side.
  return [0, 1].flatMap((index) => profiles.map(({ business, reviews }) => ({
    ...reviews[index], businessId: business.id, name: business.name,
  })));
}
