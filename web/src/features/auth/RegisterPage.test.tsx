import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';

describe('RegisterPage', () => {
  it('shows the default illustration until a role is chosen and follows keyboard changes', async () => {
    mockApi();
    const { user } = renderApp('/register');
    const panel = await screen.findByRole('complementary', { name: 'Why Kaaj?' });
    const activeScene = () => panel.querySelector('img[data-active="true"]');
    expect(activeScene()).toHaveAttribute('src', expect.stringContaining('kaaj-auth-signup'));

    await user.click(screen.getByRole('radio', { name: /^Job seeker/ }));
    expect(activeScene()).toHaveAttribute('src', expect.stringContaining('kaaj-auth-seeker'));
    await user.keyboard('{ArrowRight}');
    expect(screen.getByRole('radio', { name: /^Employer/ })).toBeChecked();
    expect(activeScene()).toHaveAttribute('src', expect.stringContaining('kaaj-auth-employer'));
  });

  it('checks the role, the email and the password before calling the server', async () => {
    const { calls } = mockApi();
    const { user } = renderApp('/register');

    await user.type(await screen.findByLabelText('Email'), 'not-an-email');
    await user.type(screen.getByLabelText('Password'), 'short');
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByText('Choose job seeker or employer.')).toBeInTheDocument();
    expect(screen.getByText('Enter a valid email address, like name@example.com')).toBeInTheDocument();
    expect(screen.getByText('Use at least 8 characters.')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);
  });

  it('creates the account and opens the verify page for that email', async () => {
    const { calls } = mockApi({ 'POST /api/v1/auth/register': { status: 202, body: { status: 'CODE_SENT' } } });
    const { user } = renderApp('/register');

    await user.click(await screen.findByRole('radio', { name: /^Employer/ }));
    await user.type(screen.getByLabelText('Email'), ' karim@example.com ');
    await user.type(screen.getByLabelText('Password'), 'secret123');
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByRole('heading', { name: 'Confirm your email' })).toBeInTheDocument();
    expect(screen.getByText('karim@example.com')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Send a new code' })).toBeDisabled(); // a code just went out
    expect(calls.find((call) => call.url === '/api/v1/auth/register')?.body).toEqual({
      role: 'EMPLOYER',
      email: 'karim@example.com',
      password: 'secret123',
    });
  });

  it('goes on to the verify page when a code was already sent in the last minute', async () => {
    mockApi({
      'POST /api/v1/auth/register': {
        status: 429,
        body: { code: 'auth.code.too-soon', detail: 'Please wait 40 seconds before asking for a new code.' },
      },
    });
    const { user } = renderApp('/register?role=SEEKER');

    await user.type(await screen.findByLabelText('Email'), 'rahim@example.com');
    await user.type(screen.getByLabelText('Password'), 'secret123');
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByRole('heading', { name: 'Confirm your email' })).toBeInTheDocument();
  });

  it("warns when an admin banned the email, with the server's time left, and stays on the page", async () => {
    mockApi({
      'POST /api/v1/auth/register': {
        status: 403,
        body: { code: 'auth.email.blocked', detail: 'You have been banned by an admin. Try again after 12 minutes.' },
      },
    });
    const { user } = renderApp('/register?role=SEEKER');

    await user.type(await screen.findByLabelText('Email'), 'rahim@example.com');
    await user.type(screen.getByLabelText('Password'), 'secret123');
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByText('You have been banned by an admin. Try again after 12 minutes.')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument(); // a warning, not an error
    expect(screen.queryByRole('heading', { name: 'Confirm your email' })).not.toBeInTheDocument();
  });

  it('takes the role from ?role= and asks for one before Google sign-up', async () => {
    mockApi();
    const { user } = renderApp('/register');

    const google = await screen.findByRole('link', { name: 'Continue with Google' });
    await user.click(google);
    expect(await screen.findByText('Choose job seeker or employer.')).toBeInTheDocument();

    await user.click(screen.getByRole('radio', { name: /^Job seeker/ }));
    expect(screen.queryByText('Choose job seeker or employer.')).not.toBeInTheDocument();
    expect(google).toHaveAttribute('href', '/api/v1/auth/google?role=SEEKER');
  });

  it('starts with the role from the link that brought the user here', async () => {
    mockApi();
    renderApp('/register?role=EMPLOYER');

    expect(await screen.findByRole('radio', { name: /^Employer/ })).toBeChecked();
    expect(screen.getByRole('link', { name: 'Continue with Google' })).toHaveAttribute(
      'href',
      '/api/v1/auth/google?role=EMPLOYER',
    );
  });
});
