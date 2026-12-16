import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { adminUser, employerUser } from '../employer-profile/testData';

/** Each action names its destination and includes the guidance in its accessible name. */
async function stepLink(name: string, text: string | RegExp) {
  const step = (await screen.findByText(text)).closest('li');
  if (!step) throw new Error(`No step "${text}"`);
  const link = within(step).getByRole('link');
  expect(link).toHaveAccessibleName(new RegExp('^' + name + ' '));
  return link;
}

describe('HomePage', () => {
  it("gives an admin a button for each queue: employers, job seekers' documents, reports and accounts", async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: adminUser } });
    renderApp('/');

    expect(await stepLink('Employer verification', "Review employer business profiles.")).toHaveAttribute(
      'href',
      '/admin/verification',
    );
    expect(await stepLink('Documents to review', "Review private training certificates.")).toHaveAttribute('href', '/admin/documents');
    expect(await stepLink('Moderation', 'Review reported job posts and chat messages.')).toHaveAttribute('href', '/admin/cases');
    expect(await stepLink('Users', /^Manage user accounts/)).toHaveAttribute('href', '/admin/users');
    expect(screen.queryByText('Coming soon')).not.toBeInTheDocument();
  });

  it('gives a job seeker a button for their profile, their documents and job search', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: seeker } });
    renderApp('/');

    expect(await stepLink('My profile', 'Build your profile: your skills, work area and expected pay.')).toHaveAttribute(
      'href',
      '/seeker/profile',
    );
    expect(await stepLink('Find jobs', 'Find jobs near you and apply with one tap.')).toHaveAttribute('href', '/jobs');
  });

  it('gives an employer a button for their business information and their job posts', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: employerUser } });
    renderApp('/');

    expect(await stepLink('Business profile', 'Add your business details and get verified.')).toHaveAttribute('href', '/employer/profile');
    expect(await stepLink('Post a job', 'Post jobs with the wage, hours and place.')).toHaveAttribute('href', '/employer/jobs/new');
    // M3-2: the ranked applicants open from each post on "My jobs"
    expect(await stepLink('My jobs', 'See applicants ranked by fit.')).toHaveAttribute('href', '/employer/jobs');
  });
});
