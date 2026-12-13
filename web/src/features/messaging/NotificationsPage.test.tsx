import { screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import i18n from '../../i18n';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { everyNotification } from './testData';

const ME = { 'GET /api/v1/me': { status: 200, body: seeker } };
const UNREAD = { 'GET /api/v1/notifications/unread-count': { status: 200, body: { notifications: 8, messages: 1 } } };
const LIST = { 'GET /api/v1/notifications': { status: 200, body: { items: everyNotification, nextCursor: null } } };

afterEach(async () => {
  await i18n.changeLanguage('en');
});

describe('NotificationsPage', () => {
  it('writes every kind of notification as a sentence, with the unread ones marked', async () => {
    mockApi({ ...ME, ...UNREAD, ...LIST });
    renderApp('/notifications');

    expect(await screen.findByText('Karim Transport sent you 2 messages')).toBeInTheDocument();
    expect(screen.getByText('“Bring your licence”')).toBeInTheDocument();
    expect(
      screen.getByText('You are on the shortlist for “Pickup driver”! You can now message Karim Transport on Kaaj.'),
    ).toBeInTheDocument();
    expect(screen.getByText('New job for you: “Pickup driver”')).toBeInTheDocument();
    expect(screen.getByText('Karim Transport · Tongi, 2.2 km from home')).toBeInTheDocument();
    expect(screen.getByText('“Pickup driver”, a job you applied for, was removed as a scam')).toBeInTheDocument();
    expect(screen.getByText('3 new applicants for “Pickup driver”')).toBeInTheDocument();
    expect(screen.getByText('Sumi Akter withdrew their application for “Pickup driver”')).toBeInTheDocument();
    expect(screen.getByText('Your driving licence expires on 10 Jan 2027')).toBeInTheDocument();
    expect(screen.getByText('Your business is verified! Your job posts now show the “Verified” badge.')).toBeInTheDocument();
    expect(screen.getByText('Reason: The trade licence is unreadable')).toBeInTheDocument();
    // eight unread, the rejection was read already
    expect(screen.getAllByText('New')).toHaveLength(8);
    expect(screen.getByRole('link', { name: /sent you 2 messages/ })).toHaveAttribute('href', '/messages/0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d01');
  });

  it('says it in Bangla too, with Bangla digits', async () => {
    await i18n.changeLanguage('bn');
    mockApi({ ...ME, ...UNREAD, ...LIST });
    renderApp('/notifications');

    expect(await screen.findByText('Karim Transport আপনাকে ২টি মেসেজ পাঠিয়েছেন')).toBeInTheDocument();
    expect(screen.getByText('“পিকআপ ড্রাইভার” কাজে ৩টি নতুন আবেদন')).toBeInTheDocument();
    expect(screen.getByText('Karim Transport · Tongi, বাসা থেকে ২.২ কিমি')).toBeInTheDocument();
  });

  it('marks one read when it is opened, and all at once', async () => {
    const { calls } = mockApi({
      ...ME,
      ...UNREAD,
      ...LIST,
      'POST /api/v1/notifications/n3/read': { status: 204 },
      'POST /api/v1/notifications/read-all': { status: 204 },
    });
    const { user, router } = renderApp('/notifications');

    await user.click(await screen.findByRole('button', { name: 'Mark all as read' }));
    await waitFor(() => expect(calls.some((c) => c.method === 'POST' && c.url === '/api/v1/notifications/read-all')).toBe(true));

    await user.click(screen.getByRole('link', { name: /New job for you/ }));
    await waitFor(() => expect(calls.some((c) => c.url === '/api/v1/notifications/n3/read')).toBe(true));
    await waitFor(() => expect(router.state.location.pathname).toBe('/jobs/' + everyNotification[2].params.jobId));
  });

  it('shows the counts in the header', async () => {
    mockApi({ ...ME, ...UNREAD, ...LIST });
    renderApp('/notifications');

    const header = await screen.findByRole('banner');
    expect(await within(header).findByRole('link', { name: 'Notifications: 8 new' })).toHaveAttribute('href', '/notifications');
    expect(within(header).getByRole('link', { name: 'Messages: new messages in 1 conversations' })).toHaveAttribute(
      'href',
      '/messages',
    );
  });

  it('has a friendly empty page', async () => {
    mockApi({ ...ME, 'GET /api/v1/notifications': { status: 200, body: { items: [], nextCursor: null } } });
    renderApp('/notifications');

    expect(await screen.findByText(/No notifications yet/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Mark all as read' })).not.toBeInTheDocument();
  });
});
