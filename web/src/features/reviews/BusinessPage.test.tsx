import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { pickupJob, results, TAXONOMY } from '../jobs/testData';
import type { BusinessProfile, Review, ReviewInput } from './api';

const business = {
  id: 'courier', name: 'River Express', kind: 'SME', verified: true,
  createdAt: '2026-06-10T05:00:00Z', verifiedAt: '2026-07-13T05:00:00Z',
} as const;
const endpoint = 'GET /api/v1/businesses/courier/reviews';
const review = { id: 'a', rating: 4, comment: 'Shifts matched the post.', updatedAt: '2026-12-01T05:00:00Z' };
const jobs = { ...TAXONOMY, 'GET /api/v1/jobs': { status: 200, body: results([pickupJob]) } };

function profile(entry: Review | null, hired = false): BusinessProfile {
  return {
    business, rating: { total: entry ? 1 : 0, average: entry?.rating ?? 0 },
    openings: [{ id: 'opening', titleEn: 'Van driver', titleBn: 'ভ্যান চালক' }],
    reviews: entry ? [entry] : [], ownReview: hired ? entry : null, canReview: hired, hasMore: false,
  };
}

describe('Business reviews', () => {
  it('uses clearly labelled examples only for an empty feed and keeps them separate from API profiles', async () => {
    const { calls } = mockApi({ ...jobs, 'GET /api/v1/reviews/latest': { status: 200, body: [] } });
    const { user } = renderApp('/');
    const section = await screen.findByRole('region', { name: 'Business reviews' });
    expect(within(section).getAllByText('Sample review')).toHaveLength(6);
    const links = within(section).getAllByRole('link');
    expect(links[0]).toHaveAccessibleName(/Shapla Kitchen/);
    expect(links[3]).toHaveAttribute('href', '/businesses/sample-kitchen');
    await user.click(links[3]);
    expect(await screen.findByText('Sample business')).toBeVisible();
    expect(screen.getByText('2 reviews')).toBeVisible();
    expect(screen.queryByText('Verified')).toBeNull();
    expect(screen.queryByText('Review this business')).toBeNull();
    expect(calls.some((call) => call.url.includes('/businesses/'))).toBe(false);
  });

  it('opens the actual business from the homepage and never adds samples or a form for a visitor', async () => {
    mockApi({
      ...jobs,
      'GET /api/v1/reviews/latest': { status: 200, body: [{ ...review, businessId: business.id, name: business.name }] },
      [endpoint]: { status: 200, body: profile(review) },
    });
    const { user } = renderApp('/');
    await user.click(await screen.findByRole('link', { name: /River Express/ }));
    expect(await screen.findByRole('heading', { level: 1, name: business.name })).toBeVisible();
    expect(screen.getByText('13 Jul 2026')).toBeVisible();
    expect(screen.getByRole('link', { name: 'Van driver' })).toHaveAttribute('href', '/jobs/opening');
    expect(screen.getByText('1 review')).toBeVisible();
    expect(screen.getByText('Verified')).toBeVisible();
    expect(screen.getByText(review.comment)).toBeVisible();
    expect(screen.queryByText('Sample review')).toBeNull();
    expect(screen.queryByText('Review this business')).toBeNull();
  });

  it('lets a hired worker rate, update and confirm deletion of just their own review', async () => {
    let entry: Review | null = null;
    const { calls } = mockApi({
      'GET /api/v1/me': { status: 200, body: seeker },
      [endpoint]: () => ({ status: 200, body: profile(entry, true) }),
      'PUT /api/v1/seeker/businesses/courier/review': (body) => {
        entry = { ...review, ...(body as ReviewInput) };
        return { status: 204 };
      },
      'DELETE /api/v1/seeker/businesses/courier/review': () => {
        entry = null;
        return { status: 204 };
      },
    });
    const { user } = renderApp('/businesses/courier');
    const button = (name: string) => screen.getByRole('button', { name });
    await user.click(await screen.findByRole('button', { name: 'Review this business' }));
    expect(button('Publish review')).toBeDisabled();
    await user.click(screen.getByRole('radio', { name: '4 out of 5 stars' }));
    await user.type(screen.getByRole('textbox'), '  The pay was on time.  ');
    await user.click(button('Publish review'));
    expect(await screen.findByText('Your review is public.')).toBeVisible();
    expect(calls.find((call) => call.method === 'PUT')?.body).toEqual({ rating: 4, comment: 'The pay was on time.' });
    await user.click(button('Edit review'));
    expect(screen.getByRole('textbox')).toHaveValue('The pay was on time.');
    await user.click(screen.getByRole('radio', { name: '3 out of 5 stars' }));
    await user.click(button('Save changes'));
    expect(await screen.findByText('1 review')).toBeVisible();
    await user.click(await screen.findByRole('button', { name: 'Delete review' }));
    expect(calls.filter((call) => call.method === 'DELETE')).toHaveLength(0);
    await user.click(button('Delete review'));
    expect(await screen.findByText('Your review was deleted.')).toBeVisible();
    expect(screen.getByText('No reviews yet')).toBeVisible();
    expect(calls.filter((call) => call.method === 'PUT').map((call) => (call.body as ReviewInput).rating)).toEqual([4, 3]);
  });
});
