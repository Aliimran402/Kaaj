import { fireEvent, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { formatDay } from '../../lib/format';
import { mockApi, renderApp } from '../../test/utils';
import { employerUser } from '../employer-profile/testData';
import { addDays, bangladeshDay } from './deadline';
import { closedJob, liveJob, TAXONOMY } from './testData';
import type { Job } from './types';

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const ME = { 'GET /api/v1/me': { status: 200, body: employerUser } };
const DAY = 24 * 60 * 60 * 1000;

describe('JobDetailPage', () => {
  it('sets, changes and removes the last day to apply of a live post', async () => {
    // Published an hour ago: it has its 30 days
    const now = Date.now();
    const live: Job = {
      ...liveJob,
      publishedAt: new Date(now - 60 * 60 * 1000).toISOString(),
      expiresAt: new Date(now + 30 * DAY).toISOString(),
    };
    const lastDay = addDays(bangladeshDay(new Date()), 10);
    const { calls } = mockApi({
      ...ME,
      ...TAXONOMY,
      [`GET /api/v1/employer/jobs/${live.id}`]: { status: 200, body: live },
      [`PUT /api/v1/employer/jobs/${live.id}/deadline`]: (body) => ({
        status: 200,
        body: { ...live, deadline: (body as { deadline: string | null }).deadline },
      }),
    });
    const { user } = renderApp(`/employer/jobs/${live.id}`);

    expect(await screen.findByRole('heading', { name: 'Closing date' })).toBeInTheDocument();
    expect(
      screen.getByText('No date set. Without one, the post closes 30 days after it is first published.'),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Save date' })).toBeDisabled();

    // More than 90 days after it went live: refused here, nothing sent
    const box = screen.getByLabelText('Last day to apply');
    fireEvent.change(box, { target: { value: addDays(bangladeshDay(new Date()), 95) } });
    await user.click(screen.getByRole('button', { name: 'Save date' }));
    expect(
      await screen.findByText('A post can stay open for at most 90 days after it first went live. Choose an earlier day.'),
    ).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'PUT')).toBe(false);

    fireEvent.change(box, { target: { value: lastDay } });
    await user.click(screen.getByRole('button', { name: 'Save date' }));
    expect(await screen.findByText('The last day to apply is saved.')).toBeInTheDocument();
    const date = formatDay(lastDay, 'en');
    expect(screen.getByText(`Job seekers can apply until the end of ${date}.`)).toBeInTheDocument();
    expect(
      screen.getByText(`Live: job seekers can see it and apply until ${date}. Then it closes by itself.`),
    ).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'PUT')?.body).toEqual({ deadline: lastDay });

    await user.click(screen.getByRole('button', { name: 'Remove date' }));
    expect(await screen.findByText('The last day to apply is removed.')).toBeInTheDocument();
    expect(calls.filter((call) => call.method === 'PUT').at(-1)?.body).toEqual({ deadline: null });
    expect(screen.queryByRole('button', { name: 'Remove date' })).not.toBeInTheDocument();
  });

  it('shows the server message when the date is refused there', async () => {
    const now = Date.now();
    const live: Job = { ...liveJob, publishedAt: new Date(now).toISOString(), expiresAt: new Date(now + 30 * DAY).toISOString() };
    mockApi({
      ...ME,
      ...TAXONOMY,
      [`GET /api/v1/employer/jobs/${live.id}`]: { status: 200, body: live },
      [`PUT /api/v1/employer/jobs/${live.id}/deadline`]: {
        status: 409,
        body: { status: 409, code: 'job.not-editable', detail: "This post can't be edited any more." },
      },
    });
    const { user } = renderApp(`/employer/jobs/${live.id}`);

    fireEvent.change(await screen.findByLabelText('Last day to apply'), {
      target: { value: addDays(bangladeshDay(new Date()), 5) },
    });
    await user.click(screen.getByRole('button', { name: 'Save date' }));
    expect(await screen.findByText("This post can't be edited any more.")).toBeInTheDocument();
  });

  it('has no closing date box for a closed post', async () => {
    mockApi({ ...ME, ...TAXONOMY, [`GET /api/v1/employer/jobs/${closedJob.id}`]: { status: 200, body: closedJob } });
    renderApp(`/employer/jobs/${closedJob.id}`);

    expect(
      await screen.findByText('Closed by itself when its time was over. Repost it to publish it again.'),
    ).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Closing date' })).not.toBeInTheDocument();
  });
});
