import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { adminUser } from '../employer-profile/testData';
import type { AdminUser } from './types';

const rahim: AdminUser = {
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5a6b',
  email: 'rahim@example.com',
  role: 'SEEKER',
  status: 'ACTIVE',
  emailVerified: true,
  google: true,
  password: false,
  createdAt: '2026-11-02T08:30:00Z',
};

const karim: AdminUser = {
  ...rahim,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5a6c',
  email: 'karim@example.com',
  role: 'EMPLOYER',
  google: false,
  password: true,
};

const SEEKERS = 'GET /api/v1/admin/users?role=SEEKER&size=20';

function api(extra = {}) {
  let deleted = false;
  const mock = mockApi({
    'GET /api/v1/me': { status: 200, body: adminUser },
    [SEEKERS]: () => ({ status: 200, body: { items: deleted ? [] : [rahim], nextCursor: null } }),
    'GET /api/v1/admin/users?role=EMPLOYER&size=20': { status: 200, body: { items: [karim], nextCursor: null } },
    'GET /api/v1/admin/users/counts': () => ({ status: 200, body: { SEEKER: deleted ? 0 : 1, EMPLOYER: 1 } }),
    [`DELETE /api/v1/admin/users/${rahim.id}`]: () => {
      deleted = true;
      return { status: 204 };
    },
    ...extra,
  });
  return mock;
}

describe('AdminUsersPage', () => {
  it('lists job seekers, then employers, with how each signs in', async () => {
    api();
    const { user } = renderApp('/admin/users');

    expect(await screen.findByRole('heading', { level: 1, name: 'Users' })).toBeInTheDocument();
    expect(await screen.findByText('rahim@example.com')).toBeInTheDocument();
    expect(screen.getByText(/Signs in with: Google/)).toBeInTheDocument();

    const tabs = screen.getByRole('group', { name: 'Account type' });
    expect(within(tabs).getByRole('button', { name: 'Job seekers (1)' })).toHaveAttribute('aria-pressed', 'true');
    await user.click(within(tabs).getByRole('button', { name: 'Employers (1)' }));

    expect(await screen.findByText('karim@example.com')).toBeInTheDocument();
    expect(screen.getByText(/Signs in with: Password/)).toBeInTheDocument();
  });

  it('deletes only after the admin confirms with a reason, then says so and drops the account from the list', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Delete' }));
    expect(screen.getByText('Delete rahim@example.com for good?')).toBeInTheDocument();
    expect(screen.getByText(/certificates, applications and saved jobs/)).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'DELETE')).toBe(false);

    await user.type(screen.getByRole('textbox', { name: 'Reason for deleting' }), '  Sent abusive messages to employers  ');
    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));

    expect(
      await screen.findByText('rahim@example.com was deleted, with everything that belonged to the account.'),
    ).toBeInTheDocument();
    const deletes = calls.filter((call) => call.method === 'DELETE');
    expect(deletes.map((call) => call.url)).toEqual([`/api/v1/admin/users/${rahim.id}`]);
    expect(deletes[0].body).toEqual({ reason: 'Sent abusive messages to employers', blockSeconds: 86_400 });
    expect(await screen.findByText('No accounts here.')).toBeInTheDocument();
  });

  it('sends nothing until the reason is long enough', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Delete' }));
    const reason = screen.getByRole('textbox', { name: 'Reason for deleting' });
    expect(reason).toHaveAccessibleDescription(/Required, at least 10 characters/);

    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));
    expect(reason).toHaveAccessibleDescription(/Write why you are deleting this account\./);
    expect(reason).toHaveAttribute('aria-invalid', 'true');

    await user.type(reason, 'spam');
    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));
    expect(reason).toHaveAccessibleDescription(/Write a little more: at least 10 characters\./);
    expect(calls.some((call) => call.method === 'DELETE')).toBe(false);
  });

  it('fills the reason from a common one, which the admin can still edit', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Delete' }));
    expect(screen.queryByRole('button', { name: 'Posted fake or scam job posts' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Submitted a false training certificate' }));
    const reason = screen.getByRole('textbox', { name: 'Reason for deleting' });
    expect(reason).toHaveValue('Submitted a false training certificate');

    await user.type(reason, ' (school confirmed)');
    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));

    await screen.findByText('rahim@example.com was deleted, with everything that belonged to the account.');
    expect(calls.find((call) => call.method === 'DELETE')?.body).toEqual({
      reason: 'Submitted a false training certificate (school confirmed)',
      blockSeconds: 86_400,
    });
  });

  it('blocks the email for the time the admin chooses, from 30 seconds to 1 day', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Delete' }));
    await user.click(screen.getByRole('button', { name: 'The person asked us to delete their account' }));
    const block = screen.getByRole('group', { name: 'Block this email from new accounts for' });
    const amount = within(block).getByRole('spinbutton', { name: 'How long' });
    const unit = within(block).getByRole('combobox', { name: 'Unit' });
    expect(within(block).getByRole('button', { name: '1 day' })).toHaveAttribute('aria-pressed', 'true');
    expect(amount).toHaveValue(24);
    expect(unit).toHaveValue('hours');
    expect(screen.getByText(/We email the reason and this time to rahim@example\.com/)).toBeInTheDocument();

    // Too short, then too long: nothing is sent
    await user.clear(amount);
    await user.type(amount, '20');
    await user.selectOptions(unit, 'seconds');
    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));
    expect(amount).toHaveAccessibleDescription(/from 30 seconds to 1 day/);
    await user.clear(amount);
    await user.type(amount, '25');
    await user.selectOptions(unit, 'hours');
    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));
    expect(amount).toHaveAccessibleDescription(/from 30 seconds to 1 day/);
    expect(calls.some((call) => call.method === 'DELETE')).toBe(false);

    await user.clear(amount);
    await user.type(amount, '90');
    await user.selectOptions(unit, 'minutes');
    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));

    await screen.findByText('rahim@example.com was deleted, with everything that belonged to the account.');
    expect(calls.find((call) => call.method === 'DELETE')?.body).toEqual({
      reason: 'The person asked us to delete their account',
      blockSeconds: 5400,
    });
  });

  it('sends a 30-second block from the ready-made choice', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Delete' }));
    await user.click(screen.getByRole('button', { name: 'A second account of the same person (duplicate)' }));
    await user.click(screen.getByRole('button', { name: '30 seconds' }));
    expect(screen.getByRole('button', { name: '30 seconds' })).toHaveAttribute('aria-pressed', 'true');
    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));

    await screen.findByText('rahim@example.com was deleted, with everything that belonged to the account.');
    expect(calls.find((call) => call.method === 'DELETE')?.body).toEqual({
      reason: 'A second account of the same person (duplicate)',
      blockSeconds: 30,
    });
  });

  it('tells an employer deletion removes the posts and the applications to them', async () => {
    api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Employers (1)' }));
    await user.click(await screen.findByRole('button', { name: 'Delete' }));

    expect(screen.getByText(/job posts and their applications/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Posted fake or scam job posts' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'False business information' })).toBeInTheDocument();
  });

  it('cancels without deleting, and forgets the reason', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Delete' }));
    await user.type(screen.getByRole('textbox', { name: 'Reason for deleting' }), 'Changed my mind about this one');
    await user.click(screen.getByRole('button', { name: 'Cancel' }));

    expect(screen.queryByText('Delete rahim@example.com for good?')).not.toBeInTheDocument();
    expect(calls.some((call) => call.method === 'DELETE')).toBe(false);

    await user.click(screen.getByRole('button', { name: 'Delete' }));
    expect(screen.getByRole('textbox', { name: 'Reason for deleting' })).toHaveValue('');
  });

  it('shows the server message when the deletion is refused', async () => {
    api({
      [`DELETE /api/v1/admin/users/${rahim.id}`]: {
        status: 404,
        body: { status: 404, code: 'admin.user.not-found', detail: 'This account no longer exists. Reload the page.' },
      },
    });
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Delete' }));
    await user.click(screen.getByRole('button', { name: 'The person asked us to delete their account' }));
    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('This account no longer exists.');
  });

  it('searches by email', async () => {
    const { calls } = api({
      'GET /api/v1/admin/users?role=SEEKER&size=20&q=nobody': { status: 200, body: { items: [], nextCursor: null } },
    });
    const { user } = renderApp('/admin/users');
    await screen.findByText('rahim@example.com');

    await user.type(screen.getByRole('searchbox', { name: 'Search by email' }), 'nobody');
    await user.click(screen.getByRole('button', { name: 'Search' }));

    expect(await screen.findByText('No account matches this search.')).toBeInTheDocument();
    expect(calls.some((call) => call.url === '/api/v1/admin/users?role=SEEKER&size=20&q=nobody')).toBe(true);
  });

  it('is only for admins', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: { ...adminUser, role: 'EMPLOYER' } } });
    renderApp('/admin/users');

    expect(await screen.findByRole('heading', { name: "This page isn't for your account" })).toBeInTheDocument();
  });
});

describe('AdminUsersPage: suspend, reactivate and change the account type', () => {
  it('suspends a job seeker with a reason, then shows the account as suspended with a reactivate button', async () => {
    let status: AdminUser['status'] = 'ACTIVE';
    const { calls } = api({
      [SEEKERS]: () => ({ status: 200, body: { items: [{ ...rahim, status }], nextCursor: null } }),
      [`POST /api/v1/admin/users/${rahim.id}/suspend`]: () => {
        status = 'SUSPENDED';
        return { status: 200, body: { ...rahim, status } };
      },
    });
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Suspend' }));
    expect(screen.getByText('Suspend rahim@example.com?')).toBeInTheDocument();
    expect(screen.getByText(/can't sign in until an admin reactivates the account/)).toBeInTheDocument();

    // A reason is required first, like a deletion's
    await user.click(screen.getByRole('button', { name: 'Suspend the account' }));
    expect(await screen.findByText('Write the reason.')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    await user.type(screen.getByRole('textbox', { name: 'Reason' }), 'Threatened an employer in a chat');
    await user.click(screen.getByRole('button', { name: 'Suspend the account' }));

    expect(await screen.findByText('rahim@example.com is suspended.')).toBeInTheDocument();
    const posts = calls.filter((call) => call.method === 'POST');
    expect(posts.map((call) => call.url)).toEqual([`/api/v1/admin/users/${rahim.id}/suspend`]);
    expect(posts[0].body).toEqual({ reason: 'Threatened an employer in a chat' });
    expect(await screen.findByRole('button', { name: 'Reactivate' })).toBeInTheDocument();
    expect(screen.getByText('Suspended')).toBeInTheDocument();
  });

  it('tells the admin that reactivating an employer gives their posts back, paused', async () => {
    const { calls } = api({
      'GET /api/v1/admin/users?role=EMPLOYER&size=20': {
        status: 200,
        body: { items: [{ ...karim, status: 'SUSPENDED' }], nextCursor: null },
      },
      [`POST /api/v1/admin/users/${karim.id}/reactivate`]: { status: 200, body: { ...karim, status: 'ACTIVE' } },
    });
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Employers (1)' }));
    await user.click(await screen.findByRole('button', { name: 'Reactivate' }));
    expect(screen.getByText(/the job posts the suspension took offline come back paused/)).toBeInTheDocument();
    await user.type(screen.getByRole('textbox', { name: 'Reason' }), 'The business sent its real licence');
    await user.click(screen.getByRole('button', { name: 'Reactivate the account' }));

    expect(await screen.findByText('karim@example.com is active again.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.url).toBe(`/api/v1/admin/users/${karim.id}/reactivate`);
  });

  it("makes a job seeker an employer, or says why it can't", async () => {
    let refuse = true;
    const { calls } = api({
      [`PUT /api/v1/admin/users/${rahim.id}/role`]: () =>
        refuse
          ? {
              status: 409,
              body: {
                status: 409,
                code: 'admin.user.role-has-data',
                detail: "This account already has a profile, documents, saved jobs or a business, so its role can't change.",
              },
            }
          : { status: 200, body: { ...rahim, role: 'EMPLOYER' } },
    });
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Make an employer' }));
    expect(screen.getByText('Make rahim@example.com an employer?')).toBeInTheDocument();
    await user.type(screen.getByRole('textbox', { name: 'Reason' }), 'Signed up as a job seeker by mistake');
    await user.click(screen.getByRole('button', { name: 'Change the account type' }));
    expect(await screen.findByText(/so its role can't change/)).toBeInTheDocument();

    refuse = false;
    await user.click(screen.getByRole('button', { name: 'Change the account type' }));
    expect(await screen.findByText('rahim@example.com is now an employer.')).toBeInTheDocument();
    const puts = calls.filter((call) => call.method === 'PUT');
    expect(puts.at(-1)?.body).toEqual({ role: 'EMPLOYER', reason: 'Signed up as a job seeker by mistake' });
  });
});
