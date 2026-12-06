import { screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { publicJob, TAXONOMY } from '../employer-jobs/testData';
import { rakib } from '../seeker-profile/testData';
import { employerUser, justApplied, withdrawn } from './testData';

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const JOB = { [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: publicJob } };
const SEEKER = { 'GET /api/v1/me': { status: 200, body: seeker } };
const NOT_APPLIED = { [`GET /api/v1/seeker/applications/job/${publicJob.id}`]: { status: 404 } };

/** The button once the profile and any earlier application have loaded (it is greyed out until then). */
async function enabledApplyButton() {
  return waitFor(() => {
    const button = screen.getByRole('button', { name: 'Apply with my Kaaj profile' }); // a new element once loaded
    expect(button).toBeEnabled();
    return button;
  });
}

describe('ApplyButton on the job page', () => {
  it('applies with one tap, sending only the job, and then shows the application', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const { calls } = mockApi({
      ...TAXONOMY,
      ...JOB,
      ...SEEKER,
      ...NOT_APPLIED,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      'POST /api/v1/seeker/applications': { status: 201, body: justApplied },
    });
    const { user } = renderApp(`/jobs/${publicJob.id}`);

    await user.click(await enabledApplyButton());

    expect(await screen.findByText('Your application has reached the employer.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Follow it on "My applications"' })).toHaveAttribute('href', '/seeker/applications');
    const post = calls.find((call) => call.method === 'POST');
    expect(post?.body).toEqual({ jobId: publicJob.id });
    expect(post?.headers.get('X-XSRF-TOKEN')).toBe('token-123');
  });

  it('shows where an earlier application stands instead of the button', async () => {
    mockApi({
      ...TAXONOMY,
      ...JOB,
      ...SEEKER,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      [`GET /api/v1/seeker/applications/job/${publicJob.id}`]: { status: 200, body: justApplied },
    });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByText('You applied')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Apply/ })).not.toBeInTheDocument();
  });

  it('offers to apply again after withdrawing', async () => {
    mockApi({
      ...TAXONOMY,
      ...JOB,
      ...SEEKER,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      [`GET /api/v1/seeker/applications/job/${publicJob.id}`]: { status: 200, body: withdrawn },
    });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByRole('button', { name: 'Apply again' })).toBeInTheDocument();
  });

  it('sends a job seeker without a profile to create one, and nudges a thin profile', async () => {
    mockApi({ ...TAXONOMY, ...JOB, ...SEEKER, ...NOT_APPLIED, 'GET /api/v1/seeker/profile': { status: 404 } });
    renderApp(`/jobs/${publicJob.id}`);
    expect(await screen.findByRole('link', { name: 'Create your profile to apply' })).toHaveAttribute(
      'href',
      '/seeker/profile/edit',
    );
  });

  it('warns that a thin profile is the whole application', async () => {
    mockApi({
      ...TAXONOMY,
      ...JOB,
      ...SEEKER,
      ...NOT_APPLIED,
      'GET /api/v1/seeker/profile': { status: 200, body: { ...rakib, completeness: 36 } },
    });
    renderApp(`/jobs/${publicJob.id}`);
    expect(await screen.findByText(/Your profile is 36% complete/)).toBeInTheDocument();
  });

  it('shows the server message when applying is refused', async () => {
    mockApi({
      ...TAXONOMY,
      ...JOB,
      ...SEEKER,
      ...NOT_APPLIED,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      'POST /api/v1/seeker/applications': {
        status: 429,
        body: { status: 429, code: 'application.too-many', detail: 'You have applied to 30 jobs in the last 24 hours.' },
      },
    });
    const { user } = renderApp(`/jobs/${publicJob.id}`);
    await user.click(await enabledApplyButton());
    expect(await screen.findByText('You have applied to 30 jobs in the last 24 hours.')).toBeInTheDocument();
  });

  it('asks guests to sign in, and shows employers nothing', async () => {
    mockApi({ ...TAXONOMY, ...JOB });
    const guest = renderApp(`/jobs/${publicJob.id}`);
    expect(await screen.findByRole('link', { name: 'Sign in to apply' })).toHaveAttribute(
      'href',
      `/login?next=${encodeURIComponent(`/jobs/${publicJob.id}`)}`,
    );
    guest.unmount();

    mockApi({ ...TAXONOMY, ...JOB, 'GET /api/v1/me': { status: 200, body: employerUser } });
    renderApp(`/jobs/${publicJob.id}`);
    expect(await screen.findByRole('heading', { level: 1, name: 'Pickup driver' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Apply/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /apply/i })).not.toBeInTheDocument();
  });
});
