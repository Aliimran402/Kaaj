import { screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { reviewLicence, unreadCertificate } from '../documents/testData';
import type { AdminDocument } from '../documents/types';
import { adminUser } from '../employer-profile/testData';
import { taxonomyApi } from '../seeker-profile/testData';
import { QUEUE_REFRESH_MS } from './api';

const ADMIN = '/api/v1/admin/documents';
const decisionUrl = (id: string) => `POST ${ADMIN}/${id}/decision`;

function api(extra = {}) {
  return mockApi({
    'GET /api/v1/me': { status: 200, body: adminUser },
    ...taxonomyApi,
    [`GET ${ADMIN}?status=NEEDS_REVIEW&size=20`]: {
      status: 200,
      body: { items: [reviewLicence, unreadCertificate], nextCursor: null },
    },
    [`GET ${ADMIN}/counts`]: {
      status: 200,
      body: { PENDING: 0, VERIFIED: 4, NEEDS_REVIEW: 2, REJECTED: 1, EXPIRED: 0 },
    },
    [decisionUrl(reviewLicence.id)]: (body) => ({
      status: 200,
      body: { ...reviewLicence, status: (body as { decision: string }).decision },
    }),
    [decisionUrl(unreadCertificate.id)]: (body) => ({
      status: 200,
      body: { ...unreadCertificate, status: (body as { decision: string }).decision },
    }),
    ...extra,
  });
}

describe('AdminDocumentsPage', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('shows what the AI read, why the document needs a look and the photo', async () => {
    api();
    const { user } = renderApp('/admin/documents');

    expect(await screen.findByRole('heading', { level: 1, name: 'Documents to review' })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'To review (2)' })).toHaveAttribute('aria-pressed', 'true');
    await user.click(await screen.findByRole('button', { name: /Md\. Rahim Mia/ }));

    expect(screen.getByRole('heading', { level: 2, name: 'Driving licence' })).toBeInTheDocument();
    expect(screen.getByText("The name on the document doesn't match your profile.")).toBeInTheDocument();
    expect(screen.getByText('Name match: 62%')).toBeInTheDocument();
    expect(screen.getByText('KARIM UDDIN')).toBeInTheDocument();
    expect(screen.getByText('96% sure')).toBeInTheDocument();
    expect(screen.getByText('rahim@example.com')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'licence.jpg' })).toHaveAttribute(
      'src',
      `${reviewLicence.fileUrl}?v=${encodeURIComponent(reviewLicence.updatedAt)}`,
    );
  });

  it('shows a new upload, and a retaken photo, without reloading the page', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    let items: AdminDocument[] = [];
    api({ [`GET ${ADMIN}?status=NEEDS_REVIEW&size=20`]: () => ({ status: 200, body: { items, nextCursor: null } }) });
    const { user } = renderApp('/admin/documents');
    expect(await screen.findByText('Nothing here.')).toBeInTheDocument();

    items = [reviewLicence];
    await vi.advanceTimersByTimeAsync(QUEUE_REFRESH_MS);
    await user.click(await screen.findByRole('button', { name: /Md\. Rahim Mia/ }));
    const photo = screen.getByRole('img', { name: 'licence.jpg' }).getAttribute('src');
    await user.click(screen.getByRole('button', { name: 'The name does not match your profile' }));

    // The job seeker retakes the photo: the same document, a new version
    items = [{ ...reviewLicence, updatedAt: '2026-11-30T10:05:00Z' }];
    await vi.advanceTimersByTimeAsync(QUEUE_REFRESH_MS);

    await waitFor(() =>
      expect(screen.getByRole('img', { name: 'licence.jpg' }).getAttribute('src')).not.toBe(photo),
    );
    expect(screen.getByRole('textbox')).toHaveValue(''); // the half-written decision was about the old photo
  });

  it('verifies a licence with the classes and the last valid day the AI read', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/documents');
    await user.click(await screen.findByRole('button', { name: /Md\. Rahim Mia/ }));

    expect(screen.getByRole('checkbox', { name: 'Professional licence' })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: 'Light vehicle' })).toBeChecked();
    expect(screen.getByLabelText('Last valid day')).toHaveValue('2028-11-30');
    await user.click(screen.getByRole('button', { name: 'Verify' }));

    expect(await screen.findByText('Verified. The job seeker now has the badge.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
      decision: 'VERIFIED',
      note: null,
      codes: ['DRIVING_PRO_LIGHT'],
      expiresOn: '2028-11-30',
    });
  });

  it('rejects only with a note, which the job seeker will see', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/documents');
    await user.click(await screen.findByRole('button', { name: /Md\. Rahim Mia/ }));

    await user.click(screen.getByRole('button', { name: 'Reject' }));
    expect(screen.getByText('Write why the document is rejected.')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    await user.click(screen.getByRole('button', { name: 'The name does not match your profile' }));
    await user.click(screen.getByRole('button', { name: 'Reject' }));

    expect(await screen.findByText('Rejected. The job seeker will see your note.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
      decision: 'REJECTED',
      note: 'The name does not match your profile',
      codes: [],
      expiresOn: null,
    });
  });

  it('asks for the trade of a certificate the AI could not read', async () => {
    const { calls } = api();
    const { user } = renderApp('/admin/documents');
    await user.click(await screen.findByRole('button', { name: /Nusrat Jahan/ }));

    expect(screen.getByText("The AI couldn't read this document. Fill in everything from the photo.")).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Verify' }));
    expect(screen.getByText('Choose what the document proves.')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    await waitFor(() => expect(screen.getByRole('option', { name: 'Driver' })).toBeInTheDocument());
    await user.selectOptions(screen.getByLabelText('Trade'), 'driver');
    await user.click(screen.getByRole('button', { name: 'Verify' }));

    expect(await screen.findByText('Verified. The job seeker now has the badge.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
      decision: 'VERIFIED',
      note: null,
      codes: ['CERT:driver'],
      expiresOn: null,
    });
  });

  it('is only for admins', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: seeker } });
    renderApp('/admin/documents');

    expect(await screen.findByRole('heading', { name: "This page isn't for your account" })).toBeInTheDocument();
  });
});
