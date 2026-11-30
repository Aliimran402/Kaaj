import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { adminUser } from '../employer-profile/testData';

/** The "Open" link of the home page step with this text. */
async function stepLink(text: string) {
  const step = (await screen.findByText(text)).closest('li');
  if (!step) throw new Error(`No step "${text}"`);
  return within(step).getByRole('link', { name: 'Open' });
}

describe('HomePage', () => {
  it("gives an admin a button for each review queue: employers, and job seekers' documents", async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: adminUser } });
    renderApp('/');

    expect(await stepLink("Verify employers' trade licences and national IDs.")).toHaveAttribute(
      'href',
      '/admin/verification',
    );
    expect(await stepLink("Review job seekers' licences and certificates.")).toHaveAttribute('href', '/admin/documents');
  });
});
