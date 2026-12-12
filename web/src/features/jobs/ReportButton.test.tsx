import { screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { publicJob, TAXONOMY } from '../employer-jobs/testData';
import { rakibWithHome } from './testData';

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const JOB = { [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: publicJob } };
const SIGNED_IN = {
  'GET /api/v1/me': { status: 200, body: seeker },
  'GET /api/v1/seeker/profile': { status: 200, body: rakibWithHome },
  'GET /api/v1/seeker/saved-jobs/ids': { status: 200, body: { jobIds: [] } },
};

describe('Report this post', () => {
  it('offers guests to sign in first, coming back to the post', async () => {
    mockApi({ ...TAXONOMY, ...JOB });
    renderApp(`/jobs/${publicJob.id}`);

    const link = await screen.findByRole('link', { name: 'Sign in to report this post' });
    expect(link).toHaveAttribute('href', `/login?next=${encodeURIComponent(`/jobs/${publicJob.id}`)}`);
  });

  it('sends the reason and the details, and thanks the job seeker', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const { calls } = mockApi({
      ...TAXONOMY,
      ...JOB,
      ...SIGNED_IN,
      'POST /api/v1/reports': { status: 201, body: { received: true } },
    });
    const { user } = renderApp(`/jobs/${publicJob.id}`);

    await user.click(await screen.findByRole('button', { name: 'Report this post' }));
    const send = screen.getByRole('button', { name: 'Send report' });
    expect(send).toBeDisabled(); // a reason first
    await user.click(screen.getByLabelText('They asked me for money'));
    await user.type(screen.getByLabelText(/What happened/), 'Asked for 2000 taka on the phone.');
    expect(screen.getByText('The employer never sees who reported the post.')).toBeInTheDocument();
    await user.click(send);

    expect(await screen.findByText('Thank you. A Kaaj admin will check this post.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
      subjectType: 'JOB',
      subjectId: publicJob.id,
      reason: 'ASKED_FOR_MONEY',
      details: 'Asked for 2000 taka on the phone.',
    });
  });

  it('shows why a report was refused (a second report of the same post)', async () => {
    mockApi({
      ...TAXONOMY,
      ...JOB,
      ...SIGNED_IN,
      'POST /api/v1/reports': {
        status: 409,
        body: { code: 'report.duplicate', detail: 'You have already reported this post.' },
      },
    });
    const { user } = renderApp(`/jobs/${publicJob.id}`);

    await user.click(await screen.findByRole('button', { name: 'Report this post' }));
    await user.click(screen.getByLabelText('The job seems fake'));
    await user.click(screen.getByRole('button', { name: 'Send report' }));

    expect(await screen.findByText('You have already reported this post.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(screen.getByRole('button', { name: 'Report this post' })).toBeInTheDocument();
  });
});
