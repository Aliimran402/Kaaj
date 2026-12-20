import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp, seeker, type ApiCall } from '../../test/utils';
import { nightGuardJob, pickupJob, rakibWithHome, results, TAXONOMY, welderJob } from './testData';

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

/** The search requests, in order (GET /api/v1/jobs with its query string). */
function searches(calls: ApiCall[]): string[] {
  return calls
    .filter((call) => call.method === 'GET' && (call.url === '/api/v1/jobs' || call.url.startsWith('/api/v1/jobs?')))
    .map((call) => call.url);
}

const urlParams = (search: string) => new URLSearchParams(search);

/** A signed-in job seeker with a home pin, whose saved jobs change as they save. */
function seekerApi(extra: Record<string, unknown> = {}) {
  document.cookie = 'XSRF-TOKEN=token-123; path=/';
  let saved: string[] = [];
  return mockApi({
    ...TAXONOMY,
    'GET /api/v1/me': { status: 200, body: seeker },
    'GET /api/v1/seeker/profile': { status: 200, body: rakibWithHome },
    'GET /api/v1/seeker/saved-jobs/ids': () => ({ status: 200, body: { jobIds: saved } }),
    [`PUT /api/v1/seeker/saved-jobs/${pickupJob.id}`]: () => {
      saved = [pickupJob.id];
      return { status: 204 };
    },
    'GET /api/v1/jobs': {
      status: 200,
      body: results([pickupJob], { origin: { latitude: 23.8069, longitude: 90.3687, source: 'HOME', area: 'Mirpur 10' } }),
    },
    ...(extra as Record<string, never>),
  });
}

describe('SearchJobsPage', () => {
  it('offers only the remaining choices and waits for confirmation before changing the results', async () => {
    const { calls } = mockApi({
      ...TAXONOMY,
      'GET /api/v1/jobs': { status: 200, body: results([pickupJob]) },
      'POST /api/v1/jobs/interpret': {
        status: 200,
        body: { clear: [], shiftOptions: ['DAY', 'FLEXIBLE'], jobTypeOptions: ['FULL_TIME', 'TEMPORARY'] },
      },
    });
    const { user, router } = renderApp('/jobs?area=Mirpur&shift=NIGHT');
    await user.click(await screen.findByRole('button', { name: 'Describe the job you want' }));
    await user.type(screen.getByRole('textbox'), 'No night shifts, no part-time');
    await user.click(screen.getByRole('button', { name: 'Update results' }));
    await screen.findByText('Which shift would you prefer?');
    expect(screen.queryByRole('button', { name: 'Night' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Day' }));
    expect(screen.queryByRole('button', { name: 'Part-time' })).not.toBeInTheDocument();
    expect(searches(calls)).toHaveLength(1);
    expect(router.state.location.search).toBe('?area=Mirpur&shift=NIGHT');
    await user.click(screen.getByRole('button', { name: 'Full-time' }));
    await waitFor(() => expect(router.state.location.search).toBe('?area=Mirpur&type=FULL_TIME&shift=DAY'));
  });

  it('asks one question at a time before applying the edit and keeps the other filters on follow-ups', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const edits = [
      { askArea: true, occupation: 'pickup-driver', wageMin: 20000, guaranteed: true },
      { shift: 'NIGHT' },
      { clear: ['wageMin'] },
    ];
    const { calls } = mockApi({
      ...TAXONOMY,
      'GET /api/v1/jobs': { status: 200, body: results([pickupJob]) },
      'POST /api/v1/jobs/interpret': () => ({ status: 200, body: { clear: [], ...edits.shift() } }),
    });
    const { user, router } = renderApp('/jobs');
    const button = (name: string) => screen.getByRole('button', { name });
    await user.click(await screen.findByRole('button', { name: 'Describe the job you want' }));
    async function send(text: string) {
      await user.type(screen.getByRole('textbox'), text);
      await user.click(button('Update results'));
    }
    await send('Pickup driver in Uttara or Mirpur for at least 20000');
    await user.type(await screen.findByLabelText('Which one area should we search?'), 'Mirpur');
    await user.click(button('Use this area'));
    expect(searches(calls)).toEqual(['/api/v1/jobs']);
    await user.click(button('Monthly'));
    const confirmed = '?occupation=pickup-driver&area=Mirpur&wageMin=20000&guaranteed=true';
    await waitFor(() => expect(router.state.location.search).toBe(confirmed));
    await screen.findByRole('textbox', { name: 'What would you like to change?' });
    await send('night shift');
    await waitFor(() => expect(router.state.location.search).toBe(confirmed + '&shift=NIGHT'));
    await screen.findByRole('button', { name: 'Remove filter: Shift: Night' });
    await send('remove pay');
    await waitFor(() => expect(router.state.location.search).toBe('?occupation=pickup-driver&area=Mirpur&shift=NIGHT'));
    await waitFor(() => expect(searches(calls).at(-1)).toBe('/api/v1/jobs?occupation=pickup-driver&area=Mirpur&shift=NIGHT'));
    await user.click(button('Start over'));
    await waitFor(() => expect(router.state.location.search).toBe(''));
    await user.click(button('Search by keyword'));
    expect(screen.getByRole('searchbox')).toBeInTheDocument();
  });

  it('lets a guest search in Bangla, Banglish or English, and keeps the search in the URL', async () => {
    const { calls } = mockApi({ ...TAXONOMY, 'GET /api/v1/jobs': { status: 200, body: results([pickupJob]) } });
    const { user, router } = renderApp('/jobs');

    expect(await screen.findByRole('link', { name: 'Pickup driver' })).toHaveAttribute('href', `/jobs/${pickupJob.id}`);
    expect(screen.getByRole('heading', { level: 1, name: 'Find jobs' })).toBeInTheDocument();
    expect(screen.getByText('1 job found')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Save/ })).not.toBeInTheDocument();
    expect(searches(calls)).toEqual(['/api/v1/jobs']);

    await user.type(screen.getByRole('searchbox', { name: 'What work are you looking for?' }), 'draiver মিরপুর');
    await user.click(screen.getByRole('button', { name: 'Search' }));

    await waitFor(() => expect(urlParams(router.state.location.search).get('q')).toBe('draiver মিরপুর'));
    await waitFor(() => expect(searches(calls)).toHaveLength(2));
    expect(urlParams(searches(calls)[1].split('?')[1]).get('q')).toBe('draiver মিরপুর');
  });

  it('sends the filters in the URL as they are, shows each one, and removes one at a time', async () => {
    const query =
      'q=driver&occupation=pickup-driver&lat=23.8069&lng=90.3687&radiusKm=10&wageMin=700&wagePeriod=DAILY' +
      '&type=FULL_TIME&shift=NIGHT&sort=NEAREST';
    const { calls } = mockApi({
      ...TAXONOMY,
      'GET /api/v1/jobs': {
        status: 200,
        body: results([pickupJob], { origin: { latitude: 23.8069, longitude: 90.3687, source: 'MAP', area: null } }),
      },
    });
    const { user, router } = renderApp(`/jobs?${query}`);

    expect(await screen.findByText('1 job found')).toBeInTheDocument();
    expect(searches(calls)[0]).toBe(`/api/v1/jobs?${query}`);
    const chips = screen.getByRole('list', { name: 'Filters in use' });
    for (const name of [
      'Pickup / truck driver',
      'Within 10 km',
      'Distances from the map place',
      'From ৳700 / day',
      'Full-time',
      'Shift: Night',
    ]) {
      expect(await within(chips).findByRole('button', { name: `Remove filter: ${name}` })).toBeInTheDocument();
    }
    expect(screen.getByRole('button', { name: 'Filters (5 in use)' })).toBeInTheDocument();
    expect(screen.getByRole('combobox', { name: 'Sort' })).toHaveValue('NEAREST');
    expect(screen.getByText('Distances from the place you chose on the map')).toBeInTheDocument();

    await user.click(within(chips).getByRole('button', { name: 'Remove filter: Shift: Night' }));

    await waitFor(() => expect(router.state.location.search).toBe(`?${query.replace('&shift=NIGHT', '')}`));
  });

  it('applies the filter sheet to the URL, and the back button goes to the search before', async () => {
    mockApi({ ...TAXONOMY, 'GET /api/v1/jobs': { status: 200, body: results([pickupJob]) } });
    const { user, router } = renderApp('/jobs?q=driver');

    await screen.findByText('1 job found');
    const filters = screen.getByRole('button', { name: 'Filters' });
    await user.click(filters);
    const sheet = screen.getByRole('dialog', { name: 'Filters' });
    await user.click(within(within(sheet).getByRole('group', { name: 'Shift' })).getByRole('radio', { name: 'Night' }));
    await user.click(within(sheet).getByRole('button', { name: 'Show results' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    await waitFor(() => expect(router.state.location.search).toBe('?q=driver&shift=NIGHT'));
    expect(screen.getByRole('button', { name: 'Filters (1 in use)' })).toHaveFocus();

    await router.navigate(-1);
    await waitFor(() => expect(router.state.location.search).toBe('?q=driver'));
    expect(screen.getByRole('searchbox', { name: 'What work are you looking for?' })).toHaveValue('driver');
  });

  it('sorts by the highest wage; "nearest first" needs a place to measure from', async () => {
    const { calls } = mockApi({
      ...TAXONOMY,
      'GET /api/v1/jobs': { status: 200, body: results([pickupJob, nightGuardJob]) },
    });
    const { user, router } = renderApp('/jobs');

    expect(await screen.findByText('2 jobs found')).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'Nearest first (choose a place first)' })).toBeDisabled();
    await user.selectOptions(screen.getByRole('combobox', { name: 'Sort' }), 'WAGE');

    await waitFor(() => expect(router.state.location.search).toBe('?sort=WAGE'));
    await waitFor(() => expect(searches(calls)).toContain('/api/v1/jobs?sort=WAGE'));
  });

  it('loads the next 20 after the last result, and says when there are no more', async () => {
    const { calls } = mockApi({
      ...TAXONOMY,
      'GET /api/v1/jobs': (_body, url) =>
        url.searchParams.get('cursor') === 'page-2'
          ? { status: 200, body: { items: [welderJob], nextCursor: null, total: null, origin: null } }
          : { status: 200, body: { items: [pickupJob, nightGuardJob], nextCursor: 'page-2', total: 3, origin: null } },
    });
    const { user } = renderApp('/jobs');

    expect(await screen.findByText('3 jobs found')).toBeInTheDocument();
    expect(screen.queryByText("That's every job for this search.")).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Show more' }));

    expect(await screen.findByRole('link', { name: 'Welder' })).toBeInTheDocument();
    expect(within(screen.getByRole('list', { name: 'Search results' })).getAllByRole('article')).toHaveLength(3);
    expect(screen.getByText("That's every job for this search.")).toBeInTheDocument();
    expect(screen.getByText('3 jobs found')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Show more' })).not.toBeInTheDocument();
    expect(searches(calls)).toEqual(['/api/v1/jobs', '/api/v1/jobs?cursor=page-2']);
  });

  it('suggests what to change when nothing is found', async () => {
    mockApi({ ...TAXONOMY, 'GET /api/v1/jobs': { status: 200, body: results([]) } });
    const { user, router } = renderApp('/jobs?q=welder&lat=23.8069&lng=90.3687&radiusKm=10&wageMin=30000&shift=NIGHT');

    expect(await screen.findByRole('heading', { name: 'No jobs match this search' })).toBeInTheDocument();
    expect(screen.getByText('0 jobs found')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Show jobs at any pay' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Search without "Shift: Night"' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Search without "welder"' })).toBeInTheDocument();
    expect(screen.getByText(/Check the spelling/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Look farther: within 15 km' }));

    await waitFor(() => expect(urlParams(router.state.location.search).get('radiusKm')).toBe('15'));
  });

  it('measures a job seeker’s distances from their home area, and saves a job with one tap', async () => {
    const { calls } = seekerApi();
    const { user } = renderApp('/jobs');

    expect(await screen.findByText('Distances from your home area: Mirpur 10')).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'Nearest first' })).toBeEnabled();
    const save = await screen.findByRole('button', { name: 'Save "Pickup driver"' });
    await waitFor(() => expect(save).toBeEnabled());
    expect(save).toHaveAttribute('aria-pressed', 'false');

    await user.click(save);

    expect(save).toHaveAttribute('aria-pressed', 'true');
    expect(save).toHaveTextContent('Saved');
    const put = calls.find((call) => call.method === 'PUT');
    expect(put?.url).toBe(`/api/v1/seeker/saved-jobs/${pickupJob.id}`);
    expect(put?.headers.get('X-XSRF-TOKEN')).toBe('token-123');
    await waitFor(() => expect(calls.filter((call) => call.url === '/api/v1/seeker/saved-jobs/ids')).toHaveLength(2));
    expect(save).toHaveAttribute('aria-pressed', 'true');
  });

  it('says why a job could not be saved, and the bookmark goes back', async () => {
    seekerApi({
      [`PUT /api/v1/seeker/saved-jobs/${pickupJob.id}`]: {
        status: 409,
        body: {
          status: 409,
          code: 'search.saved.too-many',
          detail: 'You can keep at most 200 saved jobs. Remove the ones you no longer need.',
        },
      },
    });
    const { user } = renderApp('/jobs');

    const save = await screen.findByRole('button', { name: 'Save "Pickup driver"' });
    await waitFor(() => expect(save).toBeEnabled());
    await user.click(save);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'You can keep at most 200 saved jobs. Remove the ones you no longer need.',
    );
    await waitFor(() => expect(save).toHaveAttribute('aria-pressed', 'false'));
  });

  it("shows the server's message when it can't search, with a way to choose a place", async () => {
    mockApi({
      ...TAXONOMY,
      'GET /api/v1/jobs': {
        status: 400,
        body: {
          status: 400,
          code: 'search.location.needed',
          detail: 'To search by distance, choose a place on the map or add your home area to your profile.',
        },
      },
    });
    const { user } = renderApp('/jobs?sort=NEAREST');

    expect(
      await screen.findByText('To search by distance, choose a place on the map or add your home area to your profile.'),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Choose a place' }));

    expect(screen.getByRole('dialog', { name: 'Filters' })).toBeInTheDocument();
  });
});
