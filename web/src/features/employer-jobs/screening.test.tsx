import { screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { employerUser } from '../employer-profile/testData';
import { noticeFor } from './notices';
import { heldJob, liveJob, TAXONOMY } from './testData';
import type { Job, Screening } from './types';

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

function api(job: Job, screening: Screening) {
  return mockApi({
    'GET /api/v1/me': { status: 200, body: employerUser },
    ...TAXONOMY,
    [`GET /api/v1/employer/jobs/${job.id}`]: { status: 200, body: job },
    [`GET /api/v1/employer/jobs/${job.id}/screening`]: { status: 200, body: screening },
  });
}

describe('Scam screening on the employer pages', () => {
  it('says why a post waits for an admin', async () => {
    api(heldJob, {
      caseStatus: 'OPEN',
      screening: 'REVIEW',
      findings: [{ kind: 'REVIEW', code: 'easy-money', quote: 'earn 50000 a week' }],
      decision: null,
      note: null,
      reported: false,
    });
    renderApp(`/employer/jobs/${heldJob.id}`);

    expect(await screen.findByText('Admin review')).toBeInTheDocument();
    expect(screen.getByText(/A Kaaj admin checks the post before it goes live/)).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'Why the post is held back' })).toBeInTheDocument();
    expect(screen.getByText(/Promises of easy or very high earnings/)).toBeInTheDocument();
    expect(screen.getByText('“earn 50000 a week”')).toBeInTheDocument();
    expect(screen.getByText('You don\'t need to do anything: an admin will decide soon.')).toBeInTheDocument();
  });

  it('shows the admin note on a removed post', async () => {
    const removed: Job = { ...heldJob, status: 'BLOCKED', statusReason: 'REMOVED' };
    api(removed, {
      caseStatus: 'REMOVED',
      screening: null,
      findings: [],
      decision: 'REMOVE_POST',
      note: 'Applicants were asked for a training fee.',
      reported: true,
    });
    renderApp(`/employer/jobs/${removed.id}`);

    expect(await screen.findByText('Removed by Kaaj')).toBeInTheDocument();
    expect(screen.getByText('A Kaaj admin removed this post. Their note is below.')).toBeInTheDocument();
    expect(await screen.findByText('Note from Kaaj')).toBeInTheDocument();
    expect(screen.getByText('Applicants were asked for a training fee.')).toBeInTheDocument();
  });

  it('turns the outcome of publishing into the right notice', () => {
    expect(noticeFor(liveJob, true)).toBe('published');
    expect(noticeFor({ ...heldJob, statusReason: 'SCREENING' }, true)).toBe('checking');
    expect(noticeFor(heldJob, true)).toBe('inReview');
    expect(noticeFor({ ...heldJob, status: 'BLOCKED', statusReason: 'SCREENING_BLOCKED' }, true)).toBe('blocked');
    // A live post that an edit sent back to review
    expect(noticeFor({ ...heldJob, statusReason: 'SCREENING' }, false)).toBe('checking');
  });
});
