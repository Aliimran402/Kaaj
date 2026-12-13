import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import i18n from '../../i18n';
import { createQueryClient } from '../../lib/queryClient';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { TAXONOMY } from '../jobs/testData';
import { rakib, taxonomyApi } from '../seeker-profile/testData';
import { feedKey } from './api';
import { feedPage } from './testData';

// The profile form has a map; Leaflet needs a real browser layout.
vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const SEEKER = { 'GET /api/v1/me': { status: 200, body: seeker } };
const FEED = '/api/v1/seeker/recommendations';

function texts(list: HTMLElement) {
  return within(list)
    .getAllByRole('listitem')
    .map((item) => item.textContent);
}

describe('Jobs for you', () => {
  it('ranks jobs on the home page with their top reasons, and "Why this job?" shows them all', async () => {
    mockApi({ ...SEEKER, ...TAXONOMY, [`GET ${FEED}`]: { status: 200, body: feedPage() } });
    const { user } = renderApp('/');

    const list = await screen.findByRole('list', { name: 'Jobs picked for you' });
    const cards = within(list).getAllByRole('article');
    expect(cards.map((card) => within(card).getByRole('heading', { level: 3 }).textContent)).toEqual([
      'Pickup driver',
      'Welder',
      'Night security guard',
    ]);
    const first = within(cards[0]);
    expect(texts(first.getByRole('list', { name: 'Why "Pickup driver" fits you' }))).toEqual([
      'Has the required licence',
      'Has 2 of the 3 skills asked for',
      '3.2 km from home',
    ]);

    await user.click(first.getByRole('button', { name: 'Why this job?' }));
    expect(first.getByText('91% match')).toBeInTheDocument();
    expect(texts(first.getByRole('list', { name: 'Why "Pickup driver" fits you' }))).toEqual([
      'Has the required licence',
      'Has 2 of the 3 skills asked for',
      '3.2 km from home',
      'Pay meets your expectation',
      'Day shift, as you prefer',
    ]);
    expect(first.getByRole('button', { name: 'Hide the reasons' })).toHaveAttribute('aria-expanded', 'true');
    expect(within(cards[1]).getByText('Similar to your past work')).toBeInTheDocument();

    // How far they will travel, measured from home
    expect(screen.getByRole('button', { name: '10 km' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByText('Distances from your home area: Mirpur 10')).toBeInTheDocument();
    expect(screen.getByText("That's every job picked for you.")).toBeInTheDocument();
    expect(screen.queryByText(/AI is still matching/)).not.toBeInTheDocument();
  });

  it('ranks again when the job seeker chooses how far they will travel', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    let radius = 10;
    const { calls } = mockApi({
      ...SEEKER,
      ...TAXONOMY,
      [`GET ${FEED}`]: () => ({ status: 200, body: feedPage({ radiusKm: radius }) }),
      [`PUT ${FEED}/radius`]: (body) => {
        radius = (body as { radiusKm: number }).radiusKm;
        return { status: 200, body: { radiusKm: radius } };
      },
    });
    const { user } = renderApp('/');

    await user.click(await screen.findByRole('button', { name: '20 km' }));
    await waitFor(() => expect(calls.filter((call) => call.url === FEED)).toHaveLength(2));
    expect(calls.find((call) => call.method === 'PUT')?.body).toEqual({ radiusKm: 20 });
    expect(await screen.findByRole('button', { name: '20 km' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('button', { name: '10 km' })).toHaveAttribute('aria-pressed', 'false');
  });

  it('invites a job seeker without a profile to create one', async () => {
    mockApi({
      ...SEEKER,
      [`GET ${FEED}`]: {
        status: 200,
        body: feedPage({ items: [], ready: false, personalised: false, origin: null, missing: ['PROFILE'] }),
      },
    });
    renderApp('/');

    expect(await screen.findByRole('heading', { name: "Create your profile and we'll pick jobs for you" })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Create your profile' })).toHaveAttribute('href', '/seeker/profile/edit');
  });

  it('says what to add for better matches, and while a new profile is matched for the first time', async () => {
    mockApi({
      ...SEEKER,
      ...TAXONOMY,
      [`GET ${FEED}`]: {
        status: 200,
        body: feedPage({ personalised: false, origin: null, missing: ['HOME_AREA', 'EXPECTED_WAGE'], needDocuments: 2 }),
      },
    });
    renderApp('/');

    expect(await screen.findByText(/AI is still matching your profile/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Your home area on the map' })).toHaveAttribute(
      'href',
      '/seeker/profile/edit#basic',
    );
    expect(screen.getByRole('link', { name: 'Your expected pay' })).toHaveAttribute(
      'href',
      '/seeker/profile/edit#preferences',
    );
    expect(screen.getByText("2 more jobs ask for a licence or certificate you haven't verified yet.")).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Add a licence or certificate' })).toHaveAttribute('href', '/seeker/documents');
    // Without a home area there is no distance to choose
    expect(screen.queryByRole('button', { name: '10 km' })).not.toBeInTheDocument();
  });

  it('suggests a longer distance or a search when nothing fits', async () => {
    mockApi({ ...SEEKER, [`GET ${FEED}`]: { status: 200, body: feedPage({ items: [] }) } });
    renderApp('/');

    expect(await screen.findByRole('heading', { name: 'No jobs fit you right now' })).toBeInTheDocument();
    expect(screen.getByText(/Choose a longer distance/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Search all jobs' })).toHaveAttribute('href', '/jobs');
  });

  it('speaks Bangla, with Bangla digits', async () => {
    await i18n.changeLanguage('bn');
    mockApi({ ...SEEKER, ...TAXONOMY, [`GET ${FEED}`]: { status: 200, body: feedPage() } });
    renderApp('/');

    expect(await screen.findByRole('heading', { name: 'আপনার জন্য কাজ' })).toBeInTheDocument();
    expect(await screen.findByText('বাসা থেকে ৩.২ কিমি')).toBeInTheDocument();
    expect(screen.getByText('চাওয়া ৩টি দক্ষতার ২টি আছে')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '১০ কিমি' })).toHaveAttribute('aria-pressed', 'true');
  });

  it('is ranked again after the job seeker saves their profile', async () => {
    mockApi({
      ...SEEKER,
      ...taxonomyApi,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      'PUT /api/v1/seeker/profile': { status: 200, body: rakib },
    });
    const queryClient = createQueryClient();
    queryClient.setQueryData(feedKey, { pages: [feedPage()], pageParams: [null] });
    const { user } = renderApp('/seeker/profile/edit', { queryClient });

    await user.click(await screen.findByRole('button', { name: 'Save changes' }));
    await screen.findByText('Your profile is saved.');
    expect(queryClient.getQueryState(feedKey)?.isInvalidated).toBe(true);
  });
});
