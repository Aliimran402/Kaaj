import { screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { employerUser } from '../employer-profile/testData';
import { EXAMPLES } from './draft';
import { draftJob, liveJob, pickupDraft, TAXONOMY, verifiedProfile } from './testData';
import type { JobDraft } from './types';

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const DRAFTS = 'POST /api/v1/employer/jobs/drafts';

function api(draft: (body: unknown) => { status: number; body?: unknown }) {
  return mockApi({
    'GET /api/v1/me': { status: 200, body: employerUser },
    'GET /api/v1/employer/profile': { status: 200, body: verifiedProfile },
    ...TAXONOMY,
    [`GET /api/v1/employer/jobs/${liveJob.id}`]: { status: 200, body: liveJob },
    [`GET /api/v1/employer/jobs/${draftJob.id}`]: { status: 200, body: draftJob },
    [DRAFTS]: draft,
  });
}

describe('The job-post assistant on "Post a job"', () => {
  it('drafts a post from one sentence, takes tap answers, and fills the form', async () => {
    const { calls } = api(() => ({ status: 200, body: pickupDraft }));
    const { user } = renderApp('/employer/jobs/new');

    expect(await screen.findByRole('heading', { name: 'Write the post with the assistant' })).toBeInTheDocument();
    await screen.findByRole('option', { name: 'Pickup / truck driver' }); // the category list has loaded
    await user.click(screen.getByRole('button', { name: EXAMPLES[0] }));
    expect(screen.getByLabelText('The job in one sentence')).toHaveValue(EXAMPLES[0]);
    await user.click(screen.getByRole('button', { name: 'Write the draft' }));

    const draft = await screen.findByRole('region', { name: 'The draft' });
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({ text: EXAMPLES[0] });
    expect(within(draft).getByText('Written with AI')).toBeInTheDocument();
    // Both languages, and the facts read from the sentence
    expect(within(draft).getByText('পিকআপ ড্রাইভার')).toBeInTheDocument();
    expect(within(draft).getByText('We need 2 pickup drivers in Tongi.')).toBeInTheDocument();
    expect(within(draft).getByText('৳16,000–20,000 / month')).toBeInTheDocument();
    expect(within(draft).getByText('Day · 8:00 AM – 6:00 PM')).toBeInTheDocument();
    // Questions: a tap adds the answer to both descriptions; the AI's own question is shown as it is
    expect(within(draft).getByText('Is lunch provided?')).toBeInTheDocument();
    await user.click(within(draft).getByRole('button', { name: 'Weekly holiday: Friday.' }));
    expect(within(draft).getByText('We need 2 pickup drivers in Tongi. Weekly holiday: Friday.')).toBeInTheDocument();
    expect(within(draft).getByText('টঙ্গীতে ২ জন পিকআপ ড্রাইভার দরকার। সাপ্তাহিক ছুটি: শুক্রবার।')).toBeInTheDocument();
    expect(within(draft).getAllByText('Added to the draft')).toHaveLength(1);
    // The rule finding, in plain words
    expect(within(draft).getByText('The working day is longer than 8 hours. Say how overtime is paid.')).toBeInTheDocument();

    await user.click(within(draft).getByRole('button', { name: 'Use this draft' }));

    expect(await screen.findByText(/The draft is in the form/)).toBeInTheDocument();
    expect(screen.getByLabelText('Job title')).toHaveValue('পিকআপ ড্রাইভার');
    expect(screen.getByLabelText('Job category')).toHaveValue('pickup-driver');
    expect(screen.getByLabelText('People needed')).toHaveValue('2');
    expect(screen.getByLabelText('Job description')).toHaveValue('টঙ্গীতে ২ জন পিকআপ ড্রাইভার দরকার।\nসাপ্তাহিক ছুটি: শুক্রবার।');
    await user.click(screen.getByRole('button', { name: 'Next' }));
    expect(await screen.findByLabelText('Lowest wage (Tk)')).toHaveValue('16000');
    expect(screen.getByLabelText('Work starts')).toHaveValue('08:00');
    await user.click(screen.getByRole('button', { name: 'Next' }));
    expect(await screen.findByLabelText('Area')).toHaveValue('Tongi');
    await user.click(screen.getByRole('button', { name: 'Next' }));
    expect(await screen.findByRole('checkbox', { name: /Ask for a certificate/ })).not.toBeChecked();
    expect(screen.getByRole('button', { name: /Light vehicle driving/ })).toBeInTheDocument();
  });

  it('will not use a draft that asks job seekers for money, and says when the AI is not there', async () => {
    const blocked: JobDraft = {
      ...pickupDraft,
      source: 'TEMPLATE',
      questions: [],
      findings: [{ kind: 'BLOCK', code: 'money-request', quote: 'joining fee 2000' }],
      blocked: true,
    };
    api(() => ({ status: 200, body: blocked }));
    const { user } = renderApp('/employer/jobs/new');

    await user.type(await screen.findByLabelText('The job in one sentence'), 'driver lagbe, joining fee 2000');
    await user.click(screen.getByRole('button', { name: 'Write the draft' }));

    const draft = await screen.findByRole('region', { name: 'The draft' });
    expect(within(draft).getByText('This post can\'t be published')).toBeInTheDocument();
    expect(within(draft).getByText(/simple draft made from your sentence/)).toBeInTheDocument();
    expect(within(draft).getByText(/Job seekers must never be asked to pay for a job/)).toBeInTheDocument();
    expect(within(draft).getByText('“joining fee 2000”')).toBeInTheDocument();
    expect(within(draft).getByRole('button', { name: 'Use this draft' })).toBeDisabled();
  });

  it('shows the server message over the daily limit', async () => {
    api(() => ({ status: 429, body: { code: 'job.draft.limit', detail: 'You can make 20 drafts a day. Try again tomorrow.' } }));
    const { user } = renderApp('/employer/jobs/new');

    await user.type(await screen.findByLabelText('The job in one sentence'), 'cleaner lagbe');
    await user.click(screen.getByRole('button', { name: 'Write the draft' }));

    expect(await screen.findByText('You can make 20 drafts a day. Try again tomorrow.')).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'The draft' })).not.toBeInTheDocument();
  });

  it('is not offered when editing a post that was submitted', async () => {
    api(() => ({ status: 200, body: pickupDraft }));
    renderApp(`/employer/jobs/${liveJob.id}/edit`);

    expect(await screen.findByLabelText('Job title')).toHaveValue('পিকআপ ড্রাইভার');
    expect(screen.queryByRole('heading', { name: 'Write the post with the assistant' })).not.toBeInTheDocument();
  });

  it('helps finish a saved draft: the draft fills the fields it has, the rest stays', async () => {
    api(() => ({ status: 200, body: pickupDraft }));
    const { user } = renderApp(`/employer/jobs/${draftJob.id}/edit`);

    expect(await screen.findByLabelText('Job title')).toHaveValue('ওয়েল্ডার');
    expect(screen.getByRole('heading', { name: 'Write the post with the assistant' })).toBeInTheDocument();
    await screen.findByRole('option', { name: 'Pickup / truck driver' });
    await user.type(screen.getByLabelText('The job in one sentence'), EXAMPLES[0]);
    await user.click(screen.getByRole('button', { name: 'Write the draft' }));
    await user.click(await screen.findByRole('button', { name: 'Use this draft' }));

    expect(await screen.findByText(/The draft is in the form/)).toBeInTheDocument();
    expect(screen.getByLabelText('Job title')).toHaveValue('পিকআপ ড্রাইভার');
    expect(screen.getByLabelText('Job category')).toHaveValue('pickup-driver');
  });
});
