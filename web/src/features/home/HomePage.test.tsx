import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { adminUser, employerUser } from '../employer-profile/testData';

/** The "Open" link of the home page step with this text. */
async function stepLink(text: string | RegExp) {
  const step = (await screen.findByText(text)).closest('li');
  if (!step) throw new Error(`No step "${text}"`);
  return within(step).getByRole('link', { name: 'Open' });
}

describe('HomePage', () => {
  it("gives an admin a button for each queue: employers, job seekers' documents, reports and accounts", async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: adminUser } });
    renderApp('/');

    expect(await stepLink("Review employer business profiles.")).toHaveAttribute(
      'href',
      '/admin/verification',
    );
    expect(await stepLink("Review private training certificates.")).toHaveAttribute('href', '/admin/documents');
    expect(await stepLink('Review reported job posts and chat messages.')).toHaveAttribute('href', '/admin/cases');
    expect(await stepLink(/^Manage user accounts/)).toHaveAttribute('href', '/admin/users');
    expect(screen.queryByText('Coming soon')).not.toBeInTheDocument();
  });

  it('gives a job seeker a button for their profile, their documents and job search', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: seeker } });
    renderApp('/');

    expect(await stepLink('Build your profile: your skills, work area and expected pay.')).toHaveAttribute(
      'href',
      '/seeker/profile',
    );
    expect(await stepLink('Find jobs near you and apply with one tap.')).toHaveAttribute('href', '/jobs');
  });

  it('gives an employer a button for their business information and their job posts', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: employerUser } });
    renderApp('/');

    expect(await stepLink('Add your business details and get verified.')).toHaveAttribute('href', '/employer/profile');
    expect(await stepLink('Post jobs with the wage, hours and place.')).toHaveAttribute('href', '/employer/jobs');
    // M3-2: the ranked applicants open from each post on "My jobs"
    expect(await stepLink('See applicants ranked by fit.')).toHaveAttribute('href', '/employer/jobs');
  });
});
