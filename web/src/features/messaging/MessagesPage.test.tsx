import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { counts, shortlisted } from '../applications/testData';
import { CHAT_ID, chatWithKarim, messages } from './testData';

const ME = { 'GET /api/v1/me': { status: 200, body: seeker } };
const CHAT = `/api/v1/conversations/${CHAT_ID}`;

function chatApi(conversation = chatWithKarim) {
  return {
    ...ME,
    'GET /api/v1/conversations': { status: 200, body: [conversation] },
    [`GET ${CHAT}`]: { status: 200, body: conversation },
    [`GET ${CHAT}/messages`]: { status: 200, body: { items: messages, olderCursor: null } },
    [`POST ${CHAT}/read`]: { status: 204 },
  };
}

describe('MessagesPage', () => {
  it('lists the conversations with the last message and the unread count', async () => {
    mockApi(chatApi());
    renderApp('/messages');

    const item = await screen.findByRole('link', { name: /Karim Transport/ });
    expect(item).toHaveAttribute('href', `/messages/${CHAT_ID}`);
    expect(item).toHaveTextContent('Employer · Pickup driver');
    expect(item).toHaveTextContent('Bring your licence');
    expect(item).toHaveTextContent('2 new');
    expect(screen.getByText('Choose a conversation to read it.')).toBeInTheDocument();
  });

  it('opens a conversation, reads it, shows hidden contacts and sends with Enter', async () => {
    let sent: unknown;
    const { calls } = mockApi({
      ...chatApi(),
      [`POST ${CHAT}/messages`]: (body) => {
        sent = body;
        return {
          status: 201,
          body: { id: 'm3', body: 'I will come', mine: true, masked: false, removed: false, at: '2026-12-03T05:01:00Z' },
        };
      },
    });
    const { user } = renderApp(`/messages/${CHAT_ID}`);

    expect(await screen.findByRole('heading', { name: 'Karim Transport' })).toBeInTheDocument();
    expect(screen.getByText('Come on Sunday 10 am. Call … or …')).toBeInTheDocument();
    expect(screen.getByText('A phone number or contact was hidden')).toBeInTheDocument();
    expect(screen.getByText(/Phone numbers, e-mail addresses and WhatsApp\/IMO names are hidden/)).toBeInTheDocument();
    // the newest message is from Karim, so the conversation is read
    await waitFor(() => expect(calls.some((c) => c.method === 'POST' && c.url === `${CHAT}/read`)).toBe(true));

    const box = screen.getByRole('textbox', { name: 'Write a message' });
    await user.type(box, 'I will come{Enter}');
    await waitFor(() => expect(sent).toEqual({ body: 'I will come' }));
    await waitFor(() => expect(box).toHaveValue(''));
  });

  it('keeps a closed conversation readable but lets nobody write', async () => {
    mockApi(chatApi({ ...chatWithKarim, status: 'NOT_SELECTED', open: false }));
    renderApp(`/messages/${CHAT_ID}`);

    expect(await screen.findByText(/This conversation is closed/)).toBeInTheDocument();
    expect(within(await screen.findByRole('list', { name: 'Messages' })).getByText('Bring your licence')).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Write a message' })).not.toBeInTheDocument();
  });

  it('reports a message from the other person, and shows one Kaaj removed', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const removed = { id: 'm0', body: '', mine: false, masked: false, removed: true, at: '2026-12-03T04:58:00Z' };
    const mine = { id: 'm4', body: 'OK', mine: true, masked: false, removed: false, at: '2026-12-03T05:02:00Z' };
    let report: unknown;
    mockApi({
      ...chatApi(),
      [`GET ${CHAT}/messages`]: { status: 200, body: { items: [removed, ...messages, mine], olderCursor: null } },
      'POST /api/v1/reports': (body) => {
        report = body;
        return { status: 201, body: { received: true } };
      },
    });
    const { user } = renderApp(`/messages/${CHAT_ID}`);

    expect(await screen.findByText('Kaaj removed this message after a report.')).toBeInTheDocument();
    // only the other person's messages that are still there can be reported
    const buttons = await screen.findAllByRole('button', { name: 'Report this message from Karim Transport' });
    expect(buttons).toHaveLength(2);

    await user.click(buttons[1]);
    const form = screen.getByRole('region', { name: 'Report this message' });
    await user.click(within(form).getByRole('radio', { name: 'They asked me for money' }));
    await user.click(within(form).getByRole('button', { name: 'Send report' }));

    expect(await screen.findByText('Thank you. A Kaaj admin will check this message.')).toBeInTheDocument();
    expect(report).toEqual({ subjectType: 'MESSAGE', subjectId: 'm2', reason: 'ASKED_FOR_MONEY', details: null });
  });

  it('tells a job seeker without conversations how one starts', async () => {
    mockApi({ ...ME, 'GET /api/v1/conversations': { status: 200, body: [] } });
    renderApp('/messages');

    expect(await screen.findByText(/When an employer shortlists your application/)).toBeInTheDocument();
    expect(within(screen.getByRole('main')).getByRole('link', { name: 'My applications' })).toHaveAttribute(
      'href',
      '/seeker/applications',
    );
  });

  it('starts the chat from a shortlisted application', async () => {
    const { calls } = mockApi({
      ...chatApi(),
      'GET /api/v1/seeker/applications/counts': { status: 200, body: counts({ SHORTLISTED: 1 }) },
      'GET /api/v1/seeker/applications': { status: 200, body: { items: [shortlisted], nextCursor: null } },
      'POST /api/v1/conversations': { status: 200, body: chatWithKarim },
    });
    const { user, router } = renderApp('/seeker/applications');

    await user.click(await screen.findByRole('button', { name: 'Message the employer' }));
    await waitFor(() => expect(router.state.location.pathname).toBe(`/messages/${CHAT_ID}`));
    expect(calls.find((c) => c.method === 'POST' && c.url === '/api/v1/conversations')?.body).toEqual({
      applicationId: shortlisted.id,
    });
  });
});
