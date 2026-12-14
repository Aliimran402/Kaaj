import { screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { employerUser, pendingProfile, unverifiedProfile } from './testData';

// Leaflet needs a real browser layout; the map itself is not what these tests are about.
vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const ME = { 'GET /api/v1/me': { status: 200, body: employerUser } };

describe('EmployerProfilePage', () => {
  it('saves a new business profile, sending the phone number in ASCII digits', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const { calls } = mockApi({
      ...ME,
      'GET /api/v1/employer/profile': { status: 404, body: { status: 404, code: 'employer.profile.missing' } },
      'POST /api/v1/employer/profile/submit': { status: 200, body: pendingProfile },
      'PUT /api/v1/employer/profile': (body) => ({ status: 200, body: { ...unverifiedProfile, ...(body as object) } }),
    });
    const { user } = renderApp('/employer/profile');

    expect(await screen.findByRole('heading', { level: 1, name: 'Your business information' })).toBeInTheDocument();

    await user.type(await screen.findByLabelText('Business name'), 'Karim Transport');
    await user.selectOptions(screen.getByLabelText('Business type'), 'COMPANY');
    await user.type(screen.getByLabelText('Address'), 'Station Road, Tongi');
    await user.type(screen.getByLabelText('Contact person'), 'Md. Karim');
    await user.type(screen.getByLabelText('Contact number'), '০১৭১২-৩৪৫৬৭৮');
    await user.click(screen.getByRole('button', { name: 'Save information' }));

    expect(await screen.findByText('Your business information is saved.')).toBeInTheDocument();
    const put = calls.find((call) => call.method === 'PUT');
    expect(put?.headers.get('X-XSRF-TOKEN')).toBe('token-123');
    expect(put?.body).toEqual({
      name: 'Karim Transport',
      kind: 'COMPANY',
      address: 'Station Road, Tongi',
      contactPerson: 'Md. Karim',
      contactPhone: '01712-345678',
      contactEmail: null,
      latitude: null,
      longitude: null,
    });
    await user.click(screen.getByRole("button", { name: "Submit profile for review" }));
    expect(await screen.findAllByText("Under review")).not.toHaveLength(0);
  });

  it('shows what is wrong next to each field and sends nothing', async () => {
    const { calls } = mockApi({ ...ME, 'GET /api/v1/employer/profile': { status: 404 } });
    const { user } = renderApp('/employer/profile');

    await user.click(await screen.findByRole('button', { name: 'Save information' }));

    expect(await screen.findByText('Use 2 to 120 characters for the name.')).toBeInTheDocument();
    expect(screen.getAllByText('This field is required.')).toHaveLength(3); // address, contact person, phone
    expect(screen.getByLabelText('Business name')).toHaveAttribute('aria-invalid', 'true');
    expect(calls.some((call) => call.method === 'PUT')).toBe(false);
  });

  it('is only for employers', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: { ...employerUser, role: 'SEEKER' } } });
    renderApp('/employer/profile');

    expect(await screen.findByRole('heading', { name: "This page isn't for your account" })).toBeInTheDocument();
  });
});
