import { RefreshCw, ShieldBan, UserRoundCog } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, Button, ErrorAlert, TextAreaField } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { otherRole, useAccountAction, type AccountAction } from './api';
import { DELETE_REASON_MAX, DELETE_REASON_MIN, deleteReasonError, type AdminUser } from './types';

const ICONS = { suspend: ShieldBan, reactivate: RefreshCw, role: UserRoundCog } as const;

/**
 * View: the admin confirms suspending, reactivating or changing the type of an account, with a reason (required, like a
 * deletion's: 10 to 500 characters, kept in the audit log). `onDone` gets the account as it is now.
 */
export function AccountActionPanel({
  user,
  action,
  onDone,
  onCancel,
}: {
  user: AdminUser;
  action: AccountAction;
  onDone: (user: AdminUser) => void;
  onCancel: () => void;
}) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const run = useAccountAction();
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState<string | undefined>();
  const Icon = ICONS[action];
  const role = t(`adminUsers.roleName.${otherRole(user.role)}`);

  function confirm() {
    if (run.isPending) return;
    const problem = deleteReasonError(reason);
    if (problem) {
      setReasonError(
        t(problem === 'reasonRequired' ? 'adminUsers.actions.reasonRequired' : `adminUsers.${problem}`, {
          min: formatNumber(DELETE_REASON_MIN, language),
          max: formatNumber(DELETE_REASON_MAX, language),
        }),
      );
      return;
    }
    run.mutate({ user, action, reason }, { onSuccess: onDone });
  }

  return (
    <Alert tone={action === 'suspend' ? 'warning' : 'info'}>
      <p className="font-semibold break-all">{t(`adminUsers.actions.${action}.title`, { email: user.email, role })}</p>
      <p>
        {action === 'role'
          ? t('adminUsers.actions.role.explain', { role })
          : t(`adminUsers.actions.${action}.explain.${user.role}`)}
      </p>
      <TextAreaField
        label={t('adminUsers.actions.reasonLabel')}
        hint={t('adminUsers.reasonHint', { min: formatNumber(DELETE_REASON_MIN, language) })}
        error={reasonError}
        maxLength={DELETE_REASON_MAX}
        required
        disabled={run.isPending}
        value={reason}
        onChange={(event) => {
          setReason(event.target.value);
          setReasonError(undefined);
        }}
      />
      <ErrorAlert error={run.error} />
      <div className="flex flex-wrap gap-2">
        <Button variant={action === 'suspend' ? 'danger' : 'primary'} loading={run.isPending} onClick={confirm}>
          <Icon aria-hidden className="size-4" />
          {t(`adminUsers.actions.${action}.confirm`)}
        </Button>
        <Button variant="secondary" disabled={run.isPending} onClick={onCancel}>
          {t('adminUsers.cancel')}
        </Button>
      </div>
    </Alert>
  );
}
