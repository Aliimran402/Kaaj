import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { employerUser } from '../employer-profile/testData';
import { rakib, taxonomyApi } from '../seeker-profile/testData';
import { CHECK_POLL_MS } from './api';
import { expiredLicence, nameMismatch, pendingLicence, rejectedCertificate, verifiedLicence } from './testData';

const DOCS = '/api/v1/seeker/documents';
const ME = { 'GET /api/v1/me': { status: 200, body: seeker } };
const PROFILE = { 'GET /api/v1/seeker/profile': { status: 200, body: rakib } };

function documentCard(heading: string, index = 0) {
  const card = screen.getAllByRole('heading', { level: 3, name: heading })[index].closest('li');
  if (!card) throw new Error(`No card for ${heading}`);
  return within(card);
}

describe('MyDocumentsPage', () => {
  it('shows each document with its status, the reason in plain words and what to do next', async () => {
    mockApi({
      ...ME,
      ...PROFILE,
      ...taxonomyApi,
      [`GET ${DOCS}`]: { status: 200, body: [verifiedLicence, nameMismatch, rejectedCertificate, expiredLicence] },
    });
    renderApp('/seeker/documents');

    expect(await screen.findByRole('heading', { level: 1, name: 'Licences & certificates' })).toBeInTheDocument();
    expect(await screen.findAllByRole('heading', { level: 3, name: 'Driving licence' })).toHaveLength(3); // the list has loaded

    const verified = documentCard('Driving licence', 0);
    expect(await verified.findByText('Professional driving licence · Light vehicle')).toBeInTheDocument();
    expect(verified.getByText('Valid until 30 Nov 2028')).toBeInTheDocument();

    const review = documentCard('Driving licence', 1);
    expect(review.getByText('Needs a look')).toBeInTheDocument();
    expect(review.getByText("The name on the document doesn't match your profile.")).toBeInTheDocument();
    expect(review.getByText('Name we read: KARIM UDDIN')).toBeInTheDocument();
    expect(review.getByRole('link', { name: 'Correct my profile' })).toHaveAttribute('href', '/seeker/profile/edit');
    expect(review.getByText('Or wait: an admin will take a look.')).toBeInTheDocument();
    expect(review.getByRole('link', { name: /View the photo/ })).toHaveAttribute('href', nameMismatch.fileUrl);

    const rejected = documentCard('Training certificate');
    expect(rejected.getByText('Rejected')).toBeInTheDocument();
    expect(rejected.getByText('The certificate is cut off: upload the whole page')).toBeInTheDocument();

    const expired = documentCard('Driving licence', 2);
    expect(expired.getByText('Driving licence · Motorcycle')).toBeInTheDocument();
    expect(expired.getByText('Expired after 29 Nov 2026')).toBeInTheDocument();
  });

  it('uploads a licence and shows the check until the result arrives', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    let lists = 0;
    const { calls } = mockApi({
      ...ME,
      ...PROFILE,
      ...taxonomyApi,
      [`GET ${DOCS}`]: () => {
        lists += 1;
        if (lists === 1) return { status: 200, body: [] };
        if (lists === 2) return { status: 200, body: [pendingLicence] };
        return { status: 200, body: [{ ...pendingLicence, ...verifiedLicence, id: pendingLicence.id }] };
      },
      [`POST ${DOCS}`]: { status: 202, body: pendingLicence },
    });
    const { user } = renderApp('/seeker/documents');

    expect(await screen.findByText('No documents yet. Add your first licence or certificate.')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByLabelText('Document type')).toBeEnabled()); // the profile has loaded
    await user.selectOptions(screen.getByLabelText('Document type'), 'DRIVING_LICENCE');
    await user.upload(screen.getByTestId('file-input'), new File(['%PDF-1.7'], 'licence.pdf', { type: 'application/pdf' }));

    expect(await screen.findByText('Uploaded. We are checking it now.')).toBeInTheDocument();
    expect(await screen.findByText('Checking… This usually takes a few seconds.')).toBeInTheDocument();
    const upload = calls.find((call) => call.method === 'POST');
    const form = upload?.rawBody as FormData;
    expect(form.get('type')).toBe('DRIVING_LICENCE');
    expect((form.get('file') as File).name).toBe('licence.pdf');
    expect(upload?.headers.get('X-XSRF-TOKEN')).toBe('token-123');

    // The list asks again while the document is being checked
    expect(
      await screen.findByText('Professional driving licence · Light vehicle', {}, { timeout: CHECK_POLL_MS + 3000 }),
    ).toBeInTheDocument();
  }, 15_000);

  it('takes a new photo for a document that needs a look', async () => {
    const { calls } = mockApi({
      ...ME,
      ...PROFILE,
      ...taxonomyApi,
      [`GET ${DOCS}`]: { status: 200, body: [nameMismatch] },
      [`POST ${DOCS}/${nameMismatch.id}/retake`]: { status: 202, body: { ...nameMismatch, status: 'PENDING', reasons: [] } },
    });
    const { user } = renderApp('/seeker/documents');

    expect(await screen.findByText('Add a new photo')).toBeInTheDocument();
    const [, retakeInput] = screen.getAllByTestId('file-input');
    await user.upload(retakeInput, new File(['jpeg'], 'clearer.jpg', { type: 'image/jpeg' }));

    await waitFor(() => expect(calls.some((call) => call.url.endsWith('/retake'))).toBe(true));
    const retake = calls.find((call) => call.url.endsWith('/retake'));
    expect(retake?.method).toBe('POST');
    const form = retake?.rawBody;
    expect(form).toBeInstanceOf(FormData);
    expect(((form as FormData).get('file') as File).name).toBe('clearer.jpg');
  });

  it('removes a document only after asking', async () => {
    const { calls } = mockApi({
      ...ME,
      ...PROFILE,
      ...taxonomyApi,
      [`GET ${DOCS}`]: { status: 200, body: [verifiedLicence] },
      [`DELETE ${DOCS}/${verifiedLicence.id}`]: { status: 204 },
    });
    const { user } = renderApp('/seeker/documents');

    await user.click(await screen.findByRole('button', { name: 'Remove' }));
    expect(screen.getByText('Remove this document and its badge?')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'DELETE')).toBe(false);

    await user.click(screen.getByRole('button', { name: 'Yes, remove' }));
    await waitFor(() =>
      expect(calls.some((call) => call.method === 'DELETE' && call.url === `${DOCS}/${verifiedLicence.id}`)).toBe(true),
    );
  });

  it('asks for a profile first: the name on each document is checked against it', async () => {
    mockApi({
      ...ME,
      ...taxonomyApi,
      'GET /api/v1/seeker/profile': { status: 404, body: { code: 'seeker.profile.missing' } },
      [`GET ${DOCS}`]: { status: 200, body: [] },
    });
    renderApp('/seeker/documents');

    expect(await screen.findByText('Create your profile first: we check the name on each document against it.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Create my profile' })).toHaveAttribute('href', '/seeker/profile/edit');
    expect(screen.getByRole('button', { name: 'Choose file' })).toBeDisabled();
  });

  it('is only for job seekers', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: employerUser } });
    renderApp('/seeker/documents');

    expect(await screen.findByRole('heading', { name: "This page isn't for your account" })).toBeInTheDocument();
  });
});
