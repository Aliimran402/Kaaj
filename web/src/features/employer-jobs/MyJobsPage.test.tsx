import { screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { employerUser } from '../employer-profile/testData';
import { closedJob, draftJob, liveJob, TAXONOMY, verifiedProfile } from './testData';
import type { Job } from './types';

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const ME = { 'GET /api/v1/me': { status: 200, body: employerUser } };
const COUNTS = {
  'GET /api/v1/employer/jobs/counts': {
    status: 200,
    body: { DRAFT: 1, IN_REVIEW: 0, PUBLISHED: 1, PAUSED: 0, CLOSED: 1, BLOCKED: 0 },
  },
};
const page = (items: Job[], nextCursor: string | null = null) => ({ status: 200, body: { items, nextCursor } });

/** The card of the post with this title. */
async function rowOf(title: string) {
  const link = await screen.findByRole('link', { name: title });
  const card = link.closest('li');
  if (!card) throw new Error(`No post "${title}"`);
  return within(card);
}

describe('MyJobsPage', () => {
  it('lists the posts with their status, wage and dates, and the tabs with their counts', async () => {
    const { calls } = mockApi({
      ...ME,
      ...COUNTS,
      ...TAXONOMY,
      'GET /api/v1/employer/jobs?size=20': page([liveJob, draftJob, closedJob], 'next-page'),
      'GET /api/v1/employer/jobs?size=20&cursor=next-page': page([]),
      'GET /api/v1/employer/jobs?size=20&status=DRAFT': page([draftJob]),
      'GET /api/v1/employer/jobs?size=20&q=driver': page([liveJob]),
    });
    const { user } = renderApp('/employer/jobs');

    expect(await screen.findByRole('heading', { level: 1, name: 'My job posts' })).toBeInTheDocument();
    const live = await rowOf('Pickup driver');
    expect(live.getByText('Live')).toBeInTheDocument();
    expect(live.getByText('৳15,000–20,000 / month')).toBeInTheDocument();
    expect(live.getByText('Closes on 31 Dec 2026')).toBeInTheDocument();
    expect((await rowOf('Security guard')).getByText('Closed by itself on 30 Nov 2026')).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'All (3)' })).toHaveAttribute('aria-pressed', 'true');

    await user.click(screen.getByRole('button', { name: 'Show more' }));
    expect(calls.some((call) => call.url.endsWith('cursor=next-page'))).toBe(true);

    await user.click(screen.getByRole('button', { name: 'Drafts (1)' }));
    expect(await screen.findByRole('link', { name: 'Welder' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Pickup driver' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'All (3)' }));
    await user.type(screen.getByLabelText('Search'), 'driver');
    await user.click(screen.getByRole('button', { name: 'Search' }));
    expect(calls.some((call) => call.url === '/api/v1/employer/jobs?size=20&q=driver')).toBe(true);
  });

  it('pauses a live post, and closes one only after asking', async () => {
    const { calls } = mockApi({
      ...ME,
      ...COUNTS,
      ...TAXONOMY,
      'GET /api/v1/employer/jobs?size=20': page([liveJob]),
      [`PATCH /api/v1/employer/jobs/${liveJob.id}`]: (body) => {
        const { action } = body as { action: string };
        if (action === 'PAUSE') return { status: 200, body: { ...liveJob, status: 'PAUSED', allowedActions: ['EDIT', 'RESUME', 'CLOSE'] } };
        return { status: 200, body: { ...closedJob, id: liveJob.id, statusReason: 'CLOSED_BY_EMPLOYER' } };
      },
    });
    const { user } = renderApp('/employer/jobs');

    const row = await rowOf('Pickup driver');
    await user.click(row.getByRole('button', { name: 'Pause' }));
    expect(await screen.findByText("The post is paused. Job seekers can't see it now.")).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'PATCH')?.body).toEqual({ action: 'PAUSE' });

    await user.click(row.getByRole('button', { name: 'Close' }));
    expect(screen.getByText('Close this post?')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'No, keep it' }));
    expect(calls.filter((call) => call.method === 'PATCH')).toHaveLength(1);

    await user.click(row.getByRole('button', { name: 'Close' }));
    await user.click(screen.getByRole('button', { name: 'Yes, close it' }));
    expect(await screen.findByText('The post is closed.')).toBeInTheDocument();
    expect(calls.filter((call) => call.method === 'PATCH').map((call) => call.body)).toEqual([
      { action: 'PAUSE' },
      { action: 'CLOSE' },
    ]);
  });

  it('deletes a draft after asking, and reposts a closed post as a new draft to check', async () => {
    const copy: Job = { ...draftJob, id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f6a09', titleBn: closedJob.titleBn, titleEn: closedJob.titleEn, repostedFrom: closedJob.id };
    const { calls } = mockApi({
      ...ME,
      ...COUNTS,
      ...TAXONOMY,
      'GET /api/v1/employer/profile': { status: 200, body: verifiedProfile },
      'GET /api/v1/employer/jobs?size=20': page([draftJob, closedJob]),
      [`DELETE /api/v1/employer/jobs/${draftJob.id}`]: { status: 204 },
      [`PATCH /api/v1/employer/jobs/${closedJob.id}`]: { status: 201, body: copy },
      [`GET /api/v1/employer/jobs/${copy.id}`]: { status: 200, body: copy },
    });
    const { user, router } = renderApp('/employer/jobs');

    await user.click((await rowOf('Welder')).getByRole('button', { name: 'Delete' }));
    await user.click(screen.getByRole('button', { name: 'Yes, delete it' }));
    expect(await screen.findByText('The draft is deleted.')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'DELETE' && call.url.endsWith(draftJob.id))).toBe(true);

    await user.click((await rowOf('Security guard')).getByRole('button', { name: 'Repost' }));
    expect(await screen.findByText('A copy of your closed post is ready. Check it, then publish it again.')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe(`/employer/jobs/${copy.id}/edit`);
    expect(await screen.findByLabelText('Job title')).toHaveValue(closedJob.titleBn);
  });

  it('shows how many applied to each post, linking to the ranked applicants (M3-2)', async () => {
    mockApi({
      ...ME,
      ...COUNTS,
      ...TAXONOMY,
      'GET /api/v1/employer/jobs?size=20': page([liveJob, closedJob]),
      'GET /api/v1/employer/applications/counts-by-job': {
        status: 200,
        body: [{ jobId: liveJob.id, applicants: 3, unopened: 1 }],
      },
    });
    renderApp('/employer/jobs');

    const live = await rowOf('Pickup driver');
    expect(await live.findByRole('link', { name: '3 applicants 1 new' })).toHaveAttribute(
      'href',
      `/employer/jobs/${liveJob.id}/applicants`,
    );
    expect((await rowOf('Security guard')).queryByRole('link', { name: /applicant/ })).not.toBeInTheDocument();
  });
});
