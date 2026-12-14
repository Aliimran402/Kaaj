import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { employerUser } from '../employer-profile/testData';
import { rakib, taxonomyApi } from '../seeker-profile/testData';
import { CHECK_POLL_MS } from './api';
import { expiredCertificate, nameMismatch, pendingCertificate, rejectedCertificate, verifiedCertificate } from './testData';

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
      [`GET ${DOCS}`]: { status: 200, body: [verifiedCertificate, nameMismatch, rejectedCertificate, expiredCertificate] },
    });
    renderApp('/seeker/documents');

    expect(await screen.findByRole('heading', { level: 1, name: 'Training certificates' })).toBeInTheDocument();
    expect(await screen.findAllByRole('heading', { level: 3, name: 'Private training certificate' })).toHaveLength(3); // the list has loaded

    const verified = documentCard('Private training certificate', 0);
    expect(await verified.findByText('Certificate · pickup-driver')).toBeInTheDocument();
    expect(verified.getByText('Valid until 30 Nov 2028')).toBeInTheDocument();

    const review = documentCard('Private training certificate', 1);
    expect(review.getByText('Needs a look')).toBeInTheDocument();
    expect(review.getByText("The name on the document doesn't match your profile.")).toBeInTheDocument();
    expect(review.getByText('Name we read: KARIM UDDIN')).toBeInTheDocument();
    expect(review.getByRole('link', { name: 'Correct my profile' })).toHaveAttribute('href', '/seeker/profile/edit');
    expect(review.getByText('Or wait: an admin will take a look.')).toBeInTheDocument();
    expect(review.getByRole('link', { name: /View the photo/ })).toHaveAttribute('href', nameMismatch.fileUrl);

    const rejected = documentCard('Private vocational certificate');
    expect(rejected.getByText('Rejected')).toBeInTheDocument();
    expect(rejected.getByText('The certificate is cut off: upload the whole page')).toBeInTheDocument();

    const expired = documentCard('Private training certificate', 2);
    expect(expired.getByText('Certificate · Cook')).toBeInTheDocument();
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
        if (lists === 2) return { status: 200, body: [pendingCertificate] };
        return { status: 200, body: [{ ...pendingCertificate, ...verifiedCertificate, id: pendingCertificate.id }] };
      },
      [`POST ${DOCS}`]: { status: 202, body: pendingCertificate },
    });
    const { user } = renderApp('/seeker/documents');

    expect(await screen.findByText('Add your first private training certificate.')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByLabelText('Document type')).toBeEnabled()); // the profile has loaded
    await user.selectOptions(screen.getByLabelText('Document type'), 'PRIVATE_TRAINING_CERT');
    await user.upload(screen.getByTestId('file-input'), new File(['%PDF-1.7'], 'course.pdf', { type: 'application/pdf' }));

    expect(await screen.findByText('Uploaded. We are checking it now.')).toBeInTheDocument();
    expect(await screen.findByText('Checking… This usually takes a few seconds.')).toBeInTheDocument();
    const upload = calls.find((call) => call.method === 'POST');
    const form = upload?.rawBody as FormData;
    expect(form.get('type')).toBe('PRIVATE_TRAINING_CERT');
    expect((form.get('file') as File).name).toBe('course.pdf');
    expect(upload?.headers.get('X-XSRF-TOKEN')).toBe('token-123');
    expect(upload?.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);

    // The list asks again while the document is being checked
    expect(
      await screen.findByText(/Certificate · (pickup-driver|Pickup \/ truck driver)/, {}, { timeout: CHECK_POLL_MS + 3000 }),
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
    expect(retake?.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);
  });

  it('sends the same key again when an upload is retried after an error, and a new one after a success', async () => {
    let posts = 0;
    const { calls } = mockApi({
      ...ME,
      ...PROFILE,
      ...taxonomyApi,
      [`GET ${DOCS}`]: { status: 200, body: [] },
      [`POST ${DOCS}`]: () => {
        posts += 1;
        return posts === 1
          ? { status: 503, body: { code: 'server.unavailable', detail: 'Try again.' } }
          : { status: 202, body: pendingCertificate };
      },
    });
    const { user } = renderApp('/seeker/documents');
    await waitFor(() => expect(screen.getByLabelText('Document type')).toBeEnabled());
    await user.selectOptions(screen.getByLabelText('Document type'), 'PRIVATE_TRAINING_CERT');
    const file = new File(['%PDF-1.7'], 'course.pdf', { type: 'application/pdf' });

    await user.upload(screen.getByTestId('file-input'), file);
    expect(await screen.findByText('Try again.')).toBeInTheDocument();
    await user.upload(screen.getByTestId('file-input'), file);
    expect(await screen.findByText('Uploaded. We are checking it now.')).toBeInTheDocument();
    await user.upload(screen.getByTestId('file-input'), file);
    await waitFor(() => expect(posts).toBe(3));

    const keys = calls.filter((call) => call.method === 'POST').map((call) => call.headers.get('Idempotency-Key'));
    expect(keys[0]).toBe(keys[1]);
    expect(keys[2]).not.toBe(keys[1]);
  });

  it('removes a document only after asking', async () => {
    const { calls } = mockApi({
      ...ME,
      ...PROFILE,
      ...taxonomyApi,
      [`GET ${DOCS}`]: { status: 200, body: [verifiedCertificate] },
      [`DELETE ${DOCS}/${verifiedCertificate.id}`]: { status: 204 },
    });
    const { user } = renderApp('/seeker/documents');

    await user.click(await screen.findByRole('button', { name: 'Remove' }));
    expect(screen.getByText('Remove this document and its badge?')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'DELETE')).toBe(false);

    await user.click(screen.getByRole('button', { name: 'Yes, remove' }));
    await waitFor(() =>
      expect(calls.some((call) => call.method === 'DELETE' && call.url === `${DOCS}/${verifiedCertificate.id}`)).toBe(true),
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
