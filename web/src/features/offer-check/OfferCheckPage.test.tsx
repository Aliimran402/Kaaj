import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import type { Assessment } from './api';

const path = '/seeker/offer-check';
const endpoint = '/api/v1' + path;
const settings = {
  'GET /api/v1/me': { status: 200, body: seeker },
  ['GET ' + endpoint + '/settings']: { status: 200, body: { aiEnabled: true, maxLength: 3000 } },
};
const offer = 'Uniform cost Tk 650';
const result: Assessment = {
  risk: 'UNCLEAR', aiUsed: false, answer: null, askPayment: true, example: null,
  evidence: [{ reason: 'COST', quote: 'Tk 650' }],
};
const button = (name: string) => screen.getByRole('button', { name });

describe('Check a job offer', () => {
  it('submits only on demand and separates the answer from quoted evidence', async () => {
    const { calls } = mockApi({
      ...settings,
      ['POST ' + endpoint]: (body) => ({
        status: 200,
        body: (body as { answer: string | null }).answer
          ? { ...result, risk: 'HIGH', answer: 'I_PAY', askPayment: false }
          : result,
      }),
    });
    const { user } = renderApp(path);
    const input = await screen.findByRole('textbox', { name: 'Job offer' });
    expect(button('Check offer')).toBeDisabled();
    await user.click(input);
    await user.paste(offer);
    expect(await screen.findByRole('checkbox', { name: /Gemini/ })).not.toBeChecked();
    const posts = () => calls.filter(c => c.method === 'POST' && c.url === endpoint).map(c => c.body);
    expect(posts()).toHaveLength(0);
    await user.click(button('Check offer'));
    expect(await screen.findByText('More information needed')).toHaveFocus();
    expect(screen.getByText('Tk 650', { selector: 'mark' })).toBeVisible();
    await user.click(button('Yes, I have to pay first'));
    expect(await screen.findByText('High risk')).toBeVisible();
    expect(screen.getByText('Your answer')).toBeVisible();
    expect(screen.queryByRole('group', { name: /Do you have to pay/ })).toBeNull();
    expect(posts()).toEqual([
      { text: offer, answer: null, useAi: false },
      { text: offer, answer: 'I_PAY', useAi: false },
    ]);
    await user.click(button('Edit offer'));
    expect(screen.getByRole('textbox', { name: 'Job offer' })).toHaveValue(offer);
    await user.click(button('Clear'));
    expect(screen.getByRole('textbox', { name: 'Job offer' })).toHaveValue('');
  });

  it('labels a rules-only fallback and resets consent for the next offer', async () => {
    const { calls } = mockApi({ ...settings, ['POST ' + endpoint]: { status: 200, body: result } });
    const { user } = renderApp(path);
    await user.type(await screen.findByRole('textbox', { name: 'Job offer' }), offer);
    await user.click(await screen.findByRole('checkbox', { name: /Gemini/ }));
    await user.click(button('Check offer'));
    expect(await screen.findByText(/No AI assessment was used/)).toBeVisible();
    expect(calls.find(c => c.url === endpoint)?.body).toEqual({ text: offer, answer: null, useAi: true });
    await user.click(button('Check another offer'));
    expect(screen.getByRole('checkbox', { name: /Gemini/ })).not.toBeChecked();
    expect(screen.getByRole('textbox', { name: 'Job offer' })).toHaveValue('');
  });

  it('rejects large screenshots locally and keeps the text alternative available', async () => {
    const { calls } = mockApi(settings);
    const { user } = renderApp(path);
    await user.click(await screen.findByRole('button', { name: 'Screenshot' }));
    const file = new File([new Uint8Array(4 * 1024 * 1024 + 1)], 'offer.png', { type: 'image/png' });
    await user.upload(screen.getByLabelText('Choose a screenshot', { selector: 'input' }), file);
    expect(await screen.findByText(/Choose a smaller JPG/)).toBeVisible();
    await user.click(button('Paste text'));
    expect(screen.getByRole('textbox', { name: 'Job offer' })).toBeEnabled();
    expect(calls.some(c => c.method === 'POST' && c.url === endpoint)).toBe(false);
  });
});
