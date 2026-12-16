import { zodResolver } from '@hookform/resolvers/zod';
import { Building, Check, LockKeyhole, Mail, UserRound } from 'lucide-react';
import { useId, type MouseEvent } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import type { z } from 'zod';
import { Alert, ErrorAlert, FieldMessage, PasswordField, TextDivider, TextField, TextLink } from '../../components/ui';
import { ApiError } from '../../lib/api';
import { usePageTitle } from '../../lib/usePageTitle';
import { googleSignInUrl, useRegister, type SignUpRole } from './api';
import { AuthShell, AuthSubmit } from './AuthShell';
import { showServerFieldErrors, useFieldErrorText } from './formErrors';
import { GoogleButton } from './GoogleButton';
import { registerSchema } from './schemas';
import { useGoToVerify } from './useGoToVerify';

// The form starts with no role chosen (unless ?role= gives one); the schema then requires it.
type RegisterInput = z.input<typeof registerSchema>;
type RegisterValues = z.output<typeof registerSchema>;

const ROLE_OPTIONS = [
  { value: 'SEEKER', icon: UserRound },
  { value: 'EMPLOYER', icon: Building },
] as const;

function roleFromUrl(value: string | null): SignUpRole | undefined {
  return value === 'SEEKER' || value === 'EMPLOYER' ? value : undefined;
}

export function RegisterPage() {
  const { t } = useTranslation();
  usePageTitle(t('auth.register.title'));
  const [params] = useSearchParams();
  const registerAccount = useRegister();
  const goToVerify = useGoToVerify();
  const fieldError = useFieldErrorText();
  const roleNoteId = useId();
  const roleErrorId = useId();
  const {
    register,
    handleSubmit,
    setError,
    clearErrors,
    control,
    formState: { errors },
  } = useForm<RegisterInput, unknown, RegisterValues>({
    resolver: zodResolver(registerSchema),
    // ?role=EMPLOYER from the home page's "Sign up as an employer" picks the role in advance.
    defaultValues: { role: roleFromUrl(params.get('role')), email: '', password: '' },
  });
  // An unselected radio group can report null after the inputs mount.
  const role = useWatch({ control, name: 'role' }) || undefined;

  const onSubmit = handleSubmit((values) => {
    if (registerAccount.isPending) return;
    registerAccount.mutate(values, {
      onSuccess: () => goToVerify(values.email, true),
      onError: (error) => {
        // A second try within a minute: the first code still works, so go and enter it.
        if (error instanceof ApiError && error.code === 'auth.code.too-soon') goToVerify(values.email, false);
        else showServerFieldErrors(error, setError, ['role', 'email', 'password']);
      },
    });
  });

  // The server needs the role to create a new account from a Google sign-in.
  function requireRoleForGoogle(event: MouseEvent<HTMLAnchorElement>) {
    if (role) return;
    event.preventDefault();
    setError('role', { type: 'required', message: 'validation.roleRequired' }, { shouldFocus: true });
  }

  const roleError = fieldError(errors.role);

  return (
    <AuthShell title={t('auth.register.title')} subtitle={t('auth.register.subtitle')} registration={{ role }}>
      <form onSubmit={onSubmit} noValidate className="space-y-3 sm:space-y-3.5">
        <fieldset aria-describedby={roleError ? `${roleErrorId} ${roleNoteId}` : roleNoteId}>
          <legend className="text-sm font-semibold text-ink">{t('auth.register.roleLegend')}</legend>
          <div className="mt-2 grid grid-cols-2 gap-2 sm:gap-3">
            {ROLE_OPTIONS.map(({ value, icon: Icon }) => (
              <label
                key={value}
                className="auth-choice relative cursor-pointer rounded-control border-2 border-line-strong p-2.5 hover:border-brand/60 has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-brand sm:p-3"
              >
                <input
                  type="radio"
                  value={value}
                  className="sr-only"
                  {...register('role', { onChange: () => clearErrors('role') })}
                />
                <span className="flex items-center gap-1.5 text-sm font-bold sm:gap-2 sm:text-base">
                  <Icon aria-hidden className="size-5 shrink-0 text-brand max-[360px]:hidden" />
                  {t(`auth.register.roles.${value}.title`)}
                  <span aria-hidden className="auth-check ml-auto grid size-[18px] shrink-0 place-items-center rounded-full border border-field text-transparent">
                    <Check className="size-3.5" strokeWidth={3} />
                  </span>
                </span>
                <span className="mt-1 block text-xs text-muted sm:text-sm">{t(`auth.register.roles.${value}.text`)}</span>
              </label>
            ))}
          </div>
          <p id={roleNoteId} className="mt-2 text-xs text-muted">
            {t('auth.register.roleNote')}
          </p>
          {roleError && <FieldMessage id={roleErrorId}>{roleError}</FieldMessage>}
        </fieldset>

        <GoogleButton href={googleSignInUrl(role)} onClick={requireRoleForGoogle} />
        <TextDivider>{t('auth.register.orEmail')}</TextDivider>

        {registerAccount.error instanceof ApiError && registerAccount.error.code === 'auth.email.blocked' ? (
          // An admin deleted this email's account; the server says how long is left ("Try again after 12 minutes")
          <Alert tone="warning">
            <p>{registerAccount.error.message}</p>
          </Alert>
        ) : (
          <ErrorAlert error={registerAccount.error} />
        )}
        <TextField
          label={t('auth.email')}
          leadingIcon={Mail}
          type="email"
          autoComplete="email"
          placeholder={t('auth.emailPlaceholder')}
          error={fieldError(errors.email)}
          {...register('email')}
        />
        <PasswordField
          label={t('auth.password')}
          leadingIcon={LockKeyhole}
          autoComplete="new-password"
          hint={t('auth.register.passwordHint')}
          error={fieldError(errors.password)}
          {...register('password')}
        />
        <AuthSubmit loading={registerAccount.isPending}>
          {registerAccount.isPending ? t('auth.register.submitting') : t('auth.register.submit')}
        </AuthSubmit>

        <p className="text-center text-sm text-muted">
          {t('auth.register.haveAccount')} <TextLink to="/login" className="inline-flex min-h-touch items-center">{t('auth.register.signIn')}</TextLink>
        </p>
      </form>
    </AuthShell>
  );
}
