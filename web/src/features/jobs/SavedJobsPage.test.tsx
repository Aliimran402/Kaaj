import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { nightGuardJob, pickupJob, savedJob, TAXONOMY, welderJob } from './testData';
import type { SavedJob } from './types';

/** A signed-in job seeker with these saved jobs; removing one takes it out of the list. */
function savedApi(start: SavedJob[]) {
  document.cookie = 'XSRF-TOKEN=token-123; path=/';
  let list = start;
  const removals = Object.fromEntries(
    start.map((item) => [
      `DELETE /api/v1/seeker/saved-jobs/${item.job.id}`,
      () => {
        list = list.filter((other) => other.job.id !== item.job.id);
        return { status: 204 };
      },
    ]),
  );
  return mockApi({
    ...TAXONOMY,
    'GET /api/v1/me': { status: 200, body: seeker },
    'GET /api/v1/seeker/saved-jobs': () => ({ status: 200, body: { items: list, nextCursor: null } }),
    'GET /api/v1/seeker/saved-jobs/ids': () => ({ status: 200, body: { jobIds: list.map((item) => item.job.id) } }),
    ...removals,
  });
}

describe('SavedJobsPage', () => {
  it('lists the saved jobs, and marks the ones that were paused or closed (their pages still open)', async () => {
    savedApi([
      savedJob(pickupJob, 'OPEN', 1),
      savedJob(nightGuardJob, 'PAUSED', 2),
      savedJob(welderJob, 'CLOSED', 3),
    ]);
    renderApp('/seeker/saved-jobs');

    expect(await screen.findByRole('heading', { level: 1, name: 'Saved jobs' })).toBeInTheDocument();
    const list = await screen.findByRole('list', { name: 'Saved jobs' });
    const cards = within(list).getAllByRole('article');
    expect(cards).toHaveLength(3);

    expect(within(cards[0]).getByRole('link', { name: 'Pickup driver' })).toHaveAttribute('href', `/jobs/${pickupJob.id}`);
    expect(within(cards[0]).queryByText('Closed')).not.toBeInTheDocument();
    expect(within(cards[0]).getByText(/^Saved on /)).toBeInTheDocument();

    expect(within(cards[1]).getByText('Paused')).toBeInTheDocument();
    expect(within(cards[1]).getByText(/paused this post for now/)).toBeInTheDocument();
    expect(within(cards[1]).getByRole('link')).toHaveAttribute('href', `/jobs/${nightGuardJob.id}`);

    expect(within(cards[2]).getByText('Closed')).toBeInTheDocument();
    expect(within(cards[2]).getByText(/no longer takes applications/)).toBeInTheDocument();
    expect(within(cards[2]).getByRole('link', { name: 'Welder' })).toHaveAttribute('href', `/jobs/${welderJob.id}`);
  });

  it("doesn't link a post held for review or blocked, whose page isn't shown", async () => {
    savedApi([savedJob(nightGuardJob, 'PAUSED', 1, false), savedJob(welderJob, 'CLOSED', 2, false)]);
    renderApp('/seeker/saved-jobs');

    const list = await screen.findByRole('list', { name: 'Saved jobs' });
    const cards = within(list).getAllByRole('article');
    expect(within(cards[0]).getByText('Paused')).toBeInTheDocument();
    expect(within(cards[0]).queryByRole('link')).not.toBeInTheDocument();
    expect(within(cards[1]).getByText('Welder')).toBeInTheDocument();
    expect(within(cards[1]).queryByRole('link')).not.toBeInTheDocument();
  });

  it('removes a job with its bookmark', async () => {
    const { calls } = savedApi([savedJob(pickupJob, 'OPEN'), savedJob(welderJob, 'CLOSED')]);
    const { user } = renderApp('/seeker/saved-jobs');

    const remove = await screen.findByRole('button', { name: 'Save "Welder"' });
    await waitFor(() => expect(remove).toHaveAttribute('aria-pressed', 'true'));
    await user.click(remove);

    await waitFor(() => expect(screen.queryByText('Welder')).not.toBeInTheDocument());
    expect(screen.getByRole('link', { name: 'Pickup driver' })).toBeInTheDocument();
    const deleted = calls.find((call) => call.method === 'DELETE');
    expect(deleted?.url).toBe(`/api/v1/seeker/saved-jobs/${welderJob.id}`);
    expect(deleted?.headers.get('X-XSRF-TOKEN')).toBe('token-123');
  });

  it('says how to save jobs when there are none yet', async () => {
    savedApi([]);
    renderApp('/seeker/saved-jobs');

    expect(await screen.findByText(/You haven't saved any jobs yet/)).toBeInTheDocument();
    expect(within(screen.getByRole('main')).getByRole('link', { name: 'Find jobs' })).toHaveAttribute('href', '/jobs');
  });

  it('sends guests to sign in first', async () => {
    mockApi();
    const { router } = renderApp('/seeker/saved-jobs');

    await waitFor(() => expect(router.state.location.pathname).toBe('/login'));
    expect(router.state.location.search).toBe('?next=%2Fseeker%2Fsaved-jobs');
  });
});
