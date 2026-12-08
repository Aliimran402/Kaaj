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

  it('deletes only after the admin confirms, then says so and drops the account from the list', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Delete' }));
    expect(screen.getByText('Delete rahim@example.com for good?')).toBeInTheDocument();
    expect(screen.getByText(/licences and certificates, job applications and saved jobs/)).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'DELETE')).toBe(false);

    await user.click(screen.getByRole('button', { name: 'Yes, delete everything' }));

    expect(
      await screen.findByText('rahim@example.com was deleted, with everything that belonged to the account.'),
    ).toBeInTheDocument();
    expect(calls.filter((call) => call.method === 'DELETE').map((call) => call.url)).toEqual([
      `/api/v1/admin/users/${rahim.id}`,
    ]);
    expect(await screen.findByText('No accounts here.')).toBeInTheDocument();
  });

  it('tells an employer deletion removes the posts and the applications to them', async () => {
    api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Employers (1)' }));
    await user.click(await screen.findByRole('button', { name: 'Delete' }));

    expect(screen.getByText(/every job post, and the applications job seekers sent to those posts/)).toBeInTheDocument();
  });

  it('cancels without deleting', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/users');

    await user.click(await screen.findByRole('button', { name: 'Delete' }));
    await user.click(screen.getByRole('button', { name: 'Cancel' }));

    expect(screen.queryByText('Delete rahim@example.com for good?')).not.toBeInTheDocument();
    expect(calls.some((call) => call.method === 'DELETE')).toBe(false);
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
