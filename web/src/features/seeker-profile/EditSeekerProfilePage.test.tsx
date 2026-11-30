import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { rakib, taxonomyApi } from './testData';

// Leaflet needs a real browser layout; the map itself is not what these tests are about.
vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const ME = { 'GET /api/v1/me': { status: 200, body: seeker } };
const NO_PROFILE = { 'GET /api/v1/seeker/profile': { status: 404, body: { code: 'seeker.profile.missing' } } };

describe('EditSeekerProfilePage', () => {
  it('creates a profile, sending what the API expects, and then shows it', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const { calls } = mockApi({
      ...ME,
      ...taxonomyApi,
      ...NO_PROFILE,
      'PUT /api/v1/seeker/profile': { status: 200, body: rakib },
    });
    const { user, router } = renderApp('/seeker/profile/edit');

    expect(await screen.findByRole('heading', { level: 1, name: 'Create your profile' })).toBeInTheDocument();
    await user.type(screen.getByLabelText('Full name *'), 'Md. Rakib Hasan');
    await user.type(screen.getByLabelText('Mobile number *'), '০১৭১২-৩৪৫৬৭৮');
    await user.type(screen.getByLabelText('Home location *'), 'Mirpur 10, Dhaka');
    await waitFor(() => expect(screen.getByLabelText('Main occupation *')).toBeEnabled()); // the list has loaded
    await user.selectOptions(screen.getByLabelText('Main occupation *'), 'driver');
    await user.selectOptions(screen.getByLabelText('Experience'), '6');
    await user.click(screen.getByRole('button', { name: 'Heavy vehicle driving' })); // a suggestion for drivers
    await user.type(screen.getByLabelText('Skills'), 'Night driving{Enter}');
    await user.click(screen.getByRole('checkbox', { name: /^Day/ }));
    await user.type(screen.getByLabelText('From (Tk)'), '২২০০০');
    await user.type(screen.getByLabelText('To (Tk)'), '28,000');
    await user.click(screen.getByRole('button', { name: 'Create profile' }));

    expect(await screen.findByText('Your profile is saved.')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/seeker/profile');
    const put = calls.find((call) => call.method === 'PUT');
    expect(put?.headers.get('X-XSRF-TOKEN')).toBe('token-123');
    expect(put?.body).toEqual({
      fullName: 'Md. Rakib Hasan',
      phone: '01712-345678',
      homeArea: 'Mirpur 10, Dhaka',
      homeLatitude: null,
      homeLongitude: null,
      languages: ['BANGLA'],
      primaryOccupation: 'driver',
      otherOccupations: [],
      skills: ['Heavy vehicle driving', 'Night driving'],
      experienceYears: 6,
      educationLevel: null,
      institution: null,
      preferredArea: null,
      expectedWageMin: 22000,
      expectedWageMax: 28000,
      wagePeriod: 'MONTHLY',
      jobType: null,
      shifts: ['DAY'],
      openToWork: true,
      experiences: [],
    });
  });

  it('shows what is wrong next to each field and sends nothing', async () => {
    const { calls } = mockApi({ ...ME, ...taxonomyApi, ...NO_PROFILE });
    const { user } = renderApp('/seeker/profile/edit');

    await user.type(await screen.findByLabelText('From (Tk)'), '30000');
    await user.type(screen.getByLabelText('To (Tk)'), '20000');
    await user.click(screen.getByRole('button', { name: 'Add a job' }));
    await user.type(screen.getByLabelText('Job title *'), 'Driver');
    fireEvent.change(screen.getByLabelText('Started *'), { target: { value: '2022-05' } });
    fireEvent.change(screen.getByLabelText('Ended *'), { target: { value: '2021-01' } });
    await user.click(screen.getByRole('button', { name: 'Create profile' }));

    expect(await screen.findByText('Use 2 to 120 characters for the name.')).toBeInTheDocument();
    expect(screen.getByText('Choose your main occupation.')).toBeInTheDocument();
    expect(screen.getByText("The highest can't be less than the lowest.")).toBeInTheDocument();
    expect(screen.getByText("A job can't end before it starts.")).toBeInTheDocument();
    expect(screen.getByText('Please check the highlighted fields.')).toBeInTheDocument();
    expect(screen.getByLabelText('Full name *')).toHaveAttribute('aria-invalid', 'true');
    expect(calls.some((call) => call.method === 'PUT')).toBe(false);
  });

  it('starts with the saved profile, and a job seeker can remove an occupation or a skill', async () => {
    const { calls } = mockApi({
      ...ME,
      ...taxonomyApi,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      'PUT /api/v1/seeker/profile': { status: 200, body: rakib },
    });
    const { user } = renderApp('/seeker/profile/edit');

    expect(await screen.findByLabelText('Full name *')).toHaveValue('Md. Rakib Hasan');
    expect(screen.getByLabelText('Main occupation *')).toHaveValue('driver');
    expect(screen.getByLabelText('Experience')).toHaveValue('6');
    expect(screen.getByRole('heading', { level: 1, name: 'Edit profile' })).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: 'Basic English' })).toBeChecked();
    expect(screen.getByLabelText('Job title *')).toHaveValue('Driver');
    expect(screen.getByRole('checkbox', { name: 'I work here now' })).toBeChecked();
    // The sections the meter asks for show how much they add
    expect(screen.getByRole('region', { name: 'Education' })).toHaveTextContent('+10%');

    await user.click(await screen.findByRole('button', { name: 'Remove Pickup / truck driver' }));
    await user.click(screen.getByRole('button', { name: 'Remove Vehicle maintenance' }));
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    await screen.findByText('Your profile is saved.');
    const put = calls.find((call) => call.method === 'PUT');
    expect(put?.body).toMatchObject({
      otherOccupations: [],
      skills: ['Heavy vehicle driving', 'Route knowledge – Dhaka'],
      experiences: [{ jobTitle: 'Driver', startMonth: '2020-01', endMonth: null }],
    });
  });

  it('adds a photo only once the profile is saved', async () => {
    mockApi({ ...ME, ...taxonomyApi, ...NO_PROFILE });
    renderApp('/seeker/profile/edit');

    expect(await screen.findByText('Save your profile first, then add a photo.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Add a photo' })).toBeDisabled();
  });

  it('uploads a photo, and refuses a file that is not a JPG or PNG', async () => {
    const { calls } = mockApi({
      ...ME,
      ...taxonomyApi,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      'POST /api/v1/seeker/profile/photo': {
        status: 200,
        body: { ...rakib, photoUrl: '/api/v1/seeker/profile/photo?v=1a2b', completeness: 82, missing: rakib.missing.slice(1) },
      },
    });
    const { user } = renderApp('/seeker/profile/edit');

    const input = await screen.findByTestId('photo-input');
    // A browser's file dialog may still offer other files; userEvent would drop them because of the accept list
    await userEvent.setup({ applyAccept: false }).upload(input, new File(['%PDF-1.7'], 'me.pdf', { type: 'application/pdf' }));
    expect(await screen.findByText('Only JPG or PNG photos.')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    await user.upload(input, new File(['jpeg'], 'me.jpg', { type: 'image/jpeg' }));
    expect(await screen.findByText('Photo added.')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Photo of Md. Rakib Hasan' })).toHaveAttribute(
      'src',
      '/api/v1/seeker/profile/photo?v=1a2b',
    );
    expect(screen.getByRole('progressbar', { name: 'Profile completeness' })).toHaveAttribute('aria-valuenow', '82');
    const form = calls.find((call) => call.url === '/api/v1/seeker/profile/photo')?.rawBody;
    expect(form).toBeInstanceOf(FormData);
    expect(((form as FormData).get('file') as File).name).toBe('me.jpg');
  });
});
