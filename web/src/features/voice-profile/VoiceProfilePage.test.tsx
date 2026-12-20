import { screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { rakib, taxonomyApi } from '../seeker-profile/testData';
import type { VoiceResult } from './types';

// No microphone in tests: the recorder is a stand-in the tests set up (the real one is tried in Chrome).
const recorder = vi.hoisted(() => ({
  state: 'idle' as string,
  seconds: 0,
  transcript: '',
  audio: null as Blob | null,
  speechSupported: true,
  start: vi.fn(),
  stop: vi.fn(),
  reset: vi.fn(),
}));
vi.mock('./recorder', () => ({ useVoiceRecorder: () => recorder }));
vi.mock('./wav', () => ({ toWav: async () => new Blob(['RIFF....WAVE'], { type: 'audio/wav' }) }));
vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const ME = { 'GET /api/v1/me': { status: 200, body: seeker } };
const NO_AI = { 'GET /api/v1/seeker/voice-profile/settings': { status: 200, body: { aiEnabled: false, maxSeconds: 90, perDay: 10 } } };
const SAID = 'Amar nam Rakib Hasan. Ami 6 bochor dhore driver. Uttara te thaki. Beton 20 hajar.';
const result: VoiceResult = {
  transcript: SAID,
  source: 'RULES',
  fields: {
    fullName: 'Rakib Hasan',
    phone: null,
    homeArea: 'Uttara',
    preferredArea: null,
    primaryOccupation: 'pickup-driver',
    otherOccupations: [],
    skills: [],
    experienceYears: 6,
    educationLevel: null,
    languages: ['BANGLA'],
    expectedWageMin: 20000,
    expectedWageMax: 20000,
    wagePeriod: 'MONTHLY',
    jobType: null,
    shifts: [],
  },
  heard: ['fullName', 'primaryOccupation', 'experienceYears', 'homeArea', 'expectedWage', 'languages'],
  notHeard: ['skills', 'preferredArea', 'shifts', 'educationLevel'],
};

beforeEach(() => {
  Object.assign(recorder, { state: 'idle', seconds: 0, transcript: '', audio: null, speechSupported: true });
  recorder.start.mockReset();
});

describe('VoiceProfilePage', () => {
  it('skips saved answers, sends edited words alone and requires confirmation of pay, phone and replacements', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    Object.assign(recorder, { state: 'done', transcript: 'day', audio: new Blob(['recording']) });
    const { calls } = mockApi({
      ...ME,
      ...taxonomyApi,
      'GET /api/v1/seeker/voice-profile/settings': { status: 200, body: { aiEnabled: true, maxSeconds: 90, perDay: 10 } },
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      'POST /api/v1/seeker/voice-profile': { status: 200, body: {
        ...result,
        fields: { ...result.fields, phone: '01812345678', shifts: ['NIGHT'] },
        heard: ['phone', 'expectedWage', 'homeArea', 'shifts'],
      } },
    });
    const { user } = renderApp('/seeker/profile/voice');
    const button = (name: string) => screen.getByRole('button', { name });
    await user.click(await screen.findByRole('button', { name: 'Guide me step by step' }));
    expect(screen.getByText(/Would you like day shifts/)).toBeInTheDocument();
    const words = screen.getByLabelText('Your answer');
    await user.clear(words);
    expect(button('Use answer')).toBeDisabled();
    await user.type(words, 'night, 20k monthly, 01812345678, Uttara');
    await user.click(button('Use answer'));
    expect(await screen.findByText(/highest level of education/)).toBeInTheDocument();
    const form = calls.find((call) => call.method === 'POST')?.rawBody as FormData;
    expect(form.get('question')).toBe('shifts');
    expect(form.get('transcript')).toBe('night, 20k monthly, 01812345678, Uttara');
    expect(form.has('audio')).toBe(false);
    await user.click(button('Skip question'));
    expect(screen.getByText(/No more questions/)).toBeInTheDocument();
    await user.click(button('Review answers'));
    for (const name of [/Expected wage/, /Mobile number/, /Home location/]) {
      expect(screen.getByRole('checkbox', { name })).not.toBeChecked();
    }
    expect(screen.getByRole('checkbox', { name: /Available shifts/ })).toBeChecked();
    await user.click(button('Back to questions'));
    await user.selectOptions(screen.getByLabelText('Choose a detail to change'), 'experienceYears');
    expect(screen.getByText(/How many years have you done/)).toBeInTheDocument();
    await user.click(button('Discard answers'));
    expect(calls.some((call) => call.method === 'PUT')).toBe(false);
  });

  it('starts recording with the big button', async () => {
    mockApi({ ...ME, ...taxonomyApi, ...NO_AI, 'GET /api/v1/seeker/profile': { status: 200, body: rakib } });
    const { user } = renderApp('/seeker/profile/voice');

    await user.click(await screen.findByRole('button', { name: 'Start recording' }));
    expect(recorder.start).toHaveBeenCalled();
    expect(screen.getByText('0:00 / 1:30')).toBeInTheDocument();
  });

  it('reads the words, shows what was heard next to the profile, and fills the form with what was ticked', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    Object.assign(recorder, { state: 'done', seconds: 24, transcript: SAID });
    const { calls } = mockApi({
      ...ME,
      ...taxonomyApi,
      ...NO_AI,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      'POST /api/v1/seeker/voice-profile': { status: 200, body: result },
    });
    const { user, router } = renderApp('/seeker/profile/voice');

    const words = await screen.findByLabelText('What you said (correct it if needed)');
    expect(words).toHaveValue(SAID);
    await user.click(screen.getByRole('button', { name: 'Fill my profile from this' }));

    expect(await screen.findByRole('heading', { name: 'What we heard' })).toBeInTheDocument();
    expect(screen.getByText("Read by Kaaj's rules")).toBeInTheDocument();
    expect(screen.getByText('Uttara')).toBeInTheDocument();
    expect(screen.getByText('Now: Mirpur 10, Dhaka')).toBeInTheDocument();
    expect(screen.getByText(/Next time you could also say: Skills, Preferred area/)).toBeInTheDocument();
    const form = calls.find((call) => call.method === 'POST')?.rawBody as FormData;
    expect(form.get('transcript')).toBe(SAID);
    expect(form.get('language')).toBe('en');
    expect(form.get('audio')).toBeNull(); // no AI: the recording isn't sent

    // Keep everything but the home area, then go to the form
    await user.click(screen.getByRole('checkbox', { name: /Home location/ }));
    await user.click(screen.getByRole('button', { name: 'Fill my profile form' }));

    expect(await screen.findByText('Filled in from your voice note. Check every field, then save.')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/seeker/profile/edit');
    expect(screen.getByLabelText('Full name *')).toHaveValue('Rakib Hasan');
    expect(screen.getByLabelText('Home location *')).toHaveValue('Mirpur 10, Dhaka'); // not ticked
    expect(screen.getByLabelText('Experience')).toHaveValue('6');
    expect(screen.getByLabelText('From (Tk)')).toHaveValue('20000');
    expect(calls.some((call) => call.method === 'PUT')).toBe(false); // nothing saved yet
  });

  it('sends the recording when an AI listens', async () => {
    Object.assign(recorder, { state: 'done', transcript: '', audio: new Blob(['webm'], { type: 'audio/webm' }) });
    const { calls } = mockApi({
      ...ME,
      ...taxonomyApi,
      'GET /api/v1/seeker/voice-profile/settings': { status: 200, body: { aiEnabled: true, maxSeconds: 90, perDay: 10 } },
      'GET /api/v1/seeker/profile': { status: 404 },
      'POST /api/v1/seeker/voice-profile': { status: 200, body: { ...result, source: 'AI' } },
    });
    const { user } = renderApp('/seeker/profile/voice');

    await user.click(await screen.findByRole('button', { name: 'Fill my profile from this' }));
    expect(await screen.findByText('Read by AI')).toBeInTheDocument();
    const form = calls.find((call) => call.method === 'POST')?.rawBody as FormData;
    expect(form.get('audio')).toBeInstanceOf(Blob);
  });

  it('lets the job seeker type when the microphone is refused, and shows the server message', async () => {
    Object.assign(recorder, { state: 'denied' });
    mockApi({
      ...ME,
      ...taxonomyApi,
      ...NO_AI,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      'POST /api/v1/seeker/voice-profile': {
        status: 429,
        body: { status: 429, code: 'voice.limit', detail: 'You have used your 10 voice notes for today.' },
      },
    });
    const { user } = renderApp('/seeker/profile/voice');

    expect(await screen.findByText(/wasn't allowed to use the microphone/)).toBeInTheDocument();
    const send = screen.getByRole('button', { name: 'Fill my profile from this' });
    expect(send).toBeDisabled();
    await user.type(screen.getByLabelText('What you said (correct it if needed)'), 'ami driver');
    await waitFor(() => expect(send).toBeEnabled());
    await user.click(send);
    expect(await screen.findByText('You have used your 10 voice notes for today.')).toBeInTheDocument();
  });
});
