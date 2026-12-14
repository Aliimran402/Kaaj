import {
  CalendarDays,
  Inbox,
  KeyRound,
  MailCheck,
  MailWarning,
  RefreshCw,
  Search,
  ShieldBan,
  Trash2,
  UserRoundCog,
} from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Alert,
  Badge,
  Button,
  Card,
  Container,
  ErrorAlert,
  PageBanner,
  SelectField,
  Spinner,
  TextAreaField,
  TextField,
} from '../../components/ui';
import { formatDate, formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { AccountActionPanel } from './AccountActionPanel';
import { otherRole, useDeleteUser, useUserCounts, useUsers, type AccountAction } from './api';
import {
  BLOCK_UNITS,
  DELETE_REASON_MAX,
  DELETE_REASON_MIN,
  MANAGED_ROLES,
  QUICK_BLOCKS,
  QUICK_DELETE_REASONS,
  blockSeconds,
  deleteReasonError,
  type AdminUser,
  type BlockUnit,
  type ManagedRole,
} from './types';

/** The block the form starts with: the longest, 1 day. The admin can change it before confirming. */
const DEFAULT_BLOCK = QUICK_BLOCKS[2];
const BLOCK_UNIT_NAMES = Object.keys(BLOCK_UNITS) as BlockUnit[];

/**
 * View: the admin's users page. Job seekers and employers, newest first; suspending or reactivating one, changing a
 * job seeker into an employer or back, and deleting one with everything theirs. Each needs a reason (audit log).
 */
export function AdminUsersPage() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  usePageTitle(t('adminUsers.title'));
  const [role, setRole] = useState<ManagedRole>('SEEKER');
  const [text, setText] = useState('');
  const [query, setQuery] = useState('');
  const [notice, setNotice] = useState<string | null>(null);
  const users = useUsers(role, query);
  const counts = useUserCounts();
  const items = users.data?.pages.flatMap((page) => page.items) ?? [];

  function search(event: FormEvent) {
    event.preventDefault();
    setQuery(text.trim());
  }

  return (
    <>
      <PageBanner title={t('adminUsers.title')} subtitle={t('adminUsers.subtitle')} />
      <Container className="space-y-4 py-8 sm:py-10">
        <div role="group" aria-label={t('adminUsers.tabsLabel')} className="grid grid-cols-2 gap-1 rounded-xl bg-white p-1 sm:max-w-md">
          {MANAGED_ROLES.map((name) => (
            <button
              key={name}
              type="button"
              aria-pressed={role === name}
              onClick={() => {
                setRole(name);
                setNotice(null);
              }}
              className={`focus-ring min-h-11 rounded-lg px-3 text-sm font-semibold transition-colors ${
                role === name ? 'bg-brand-soft text-brand' : 'text-muted hover:text-ink'
              }`}
            >
              {t(`adminUsers.tabs.${name}`)}{' '}
              <span className="font-normal">({formatNumber(counts.data?.[name] ?? 0, language)})</span>
            </button>
          ))}
        </div>

        <form role="search" onSubmit={search} className="flex gap-2">
          <label htmlFor="user-search" className="sr-only">
            {t('adminUsers.searchLabel')}
          </label>
          <input
            id="user-search"
            type="search"
            value={text}
            onChange={(event) => setText(event.target.value)}
            placeholder={t('adminUsers.searchPlaceholder')}
            className="focus-ring block min-h-12 w-full min-w-0 rounded-lg border border-field bg-white px-3.5 text-base text-ink placeholder:text-muted/70"
          />
          <Button type="submit" variant="secondary" className="shrink-0">
            <Search aria-hidden className="size-4" />
            <span className="max-sm:sr-only">{t('adminUsers.search')}</span>
          </Button>
        </form>

        {notice && (
          <Alert tone="success">
            <p>{notice}</p>
          </Alert>
        )}

        {users.isPending && <Spinner />}
        {users.isError && <ErrorAlert error={users.error} />}
        {users.isSuccess && items.length === 0 && (
          <Card className="flex flex-col items-center gap-3 py-12 text-center text-muted">
            <Inbox aria-hidden className="size-10" />
            <p>{t(query ? 'adminUsers.noMatch' : 'adminUsers.empty')}</p>
          </Card>
        )}

        <ul className="space-y-3">
          {items.map((user) => (
            <li key={user.id}>
              <UserRow user={user} onNotice={setNotice} />
            </li>
          ))}
        </ul>
        {users.hasNextPage && (
          <Button
            variant="ghost"
            className="w-full"
            loading={users.isFetchingNextPage}
            onClick={() => void users.fetchNextPage()}
          >
            {t('common.loadMore')}
          </Button>
        )}
      </Container>
    </>
  );
}

function UserRow({ user, onNotice }: { user: AdminUser; onNotice: (notice: string) => void }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const remove = useDeleteUser();
  const [confirming, setConfirming] = useState(false);
  const [action, setAction] = useState<AccountAction | null>(null);
  const onDeleted = () => onNotice(t('adminUsers.deleted', { email: user.email }));

  function actionDone(changed: AdminUser) {
    setAction(null);
    onNotice(
      t(`adminUsers.actions.${action ?? 'suspend'}.done`, {
        email: changed.email,
        role: t(`adminUsers.roleName.${changed.role}`),
      }),
    );
  }
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState<string | undefined>();
  const [blockAmount, setBlockAmount] = useState(String(DEFAULT_BLOCK.amount));
  const [blockUnit, setBlockUnit] = useState<BlockUnit>(DEFAULT_BLOCK.unit);
  const [blockError, setBlockError] = useState<string | undefined>();

  function confirmDelete() {
    if (remove.isPending) return;
    const problem = deleteReasonError(reason);
    const seconds = blockSeconds(blockAmount, blockUnit);
    setReasonError(
      problem
        ? t(`adminUsers.${problem}`, {
            min: formatNumber(DELETE_REASON_MIN, language),
            max: formatNumber(DELETE_REASON_MAX, language),
          })
        : undefined,
    );
    setBlockError(seconds === null ? t('adminUsers.block.range') : undefined);
    if (problem || seconds === null) return;
    remove.mutate({ user, reason, blockSeconds: seconds }, { onSuccess: onDeleted });
  }

  function cancel() {
    setConfirming(false);
    setReason('');
    setReasonError(undefined);
    setBlockAmount(String(DEFAULT_BLOCK.amount));
    setBlockUnit(DEFAULT_BLOCK.unit);
    setBlockError(undefined);
    remove.reset();
  }
  const methods = [user.google && t('adminUsers.signIn.google'), user.password && t('adminUsers.signIn.password')]
    .filter(Boolean)
    .join(' · ');

  return (
    <Card className="space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0 space-y-1">
          <p className="font-semibold break-all text-ink">{user.email}</p>
          <p className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-muted">
            <span className="inline-flex items-center gap-1">
              <CalendarDays aria-hidden className="size-4" />
              {t('adminUsers.joined', { date: formatDate(user.createdAt, language) })}
            </span>
            {methods && (
              <span className="inline-flex items-center gap-1">
                <KeyRound aria-hidden className="size-4" />
                {t('adminUsers.signInLabel')}: {methods}
              </span>
            )}
            <span className="inline-flex items-center gap-1">
              {user.emailVerified ? (
                <MailCheck aria-hidden className="size-4" />
              ) : (
                <MailWarning aria-hidden className="size-4" />
              )}
              {t(user.emailVerified ? 'adminUsers.emailConfirmed' : 'adminUsers.emailNotConfirmed')}
            </span>
          </p>
        </div>
        <div className="flex items-center gap-2">
          {user.status === 'SUSPENDED' && <Badge tone="warning">{t('adminUsers.suspended')}</Badge>}
        </div>
      </div>

      {!confirming && !action && (
        <div className="flex flex-wrap gap-2">
          {user.status === 'ACTIVE' ? (
            <Button variant="secondary" onClick={() => setAction('suspend')}>
              <ShieldBan aria-hidden className="size-4" />
              {t('adminUsers.suspend')}
            </Button>
          ) : (
            <Button variant="secondary" onClick={() => setAction('reactivate')}>
              <RefreshCw aria-hidden className="size-4" />
              {t('adminUsers.reactivate')}
            </Button>
          )}
          <Button variant="secondary" onClick={() => setAction('role')}>
            <UserRoundCog aria-hidden className="size-4" />
            {t('adminUsers.changeRole', { role: t(`adminUsers.roleName.${otherRole(user.role)}`) })}
          </Button>
          <Button variant="danger" onClick={() => setConfirming(true)}>
            <Trash2 aria-hidden className="size-4" />
            {t('adminUsers.delete')}
          </Button>
        </div>
      )}

      {action && (
        <AccountActionPanel user={user} action={action} onDone={actionDone} onCancel={() => setAction(null)} />
      )}

      {confirming && (
        <Alert tone="warning">
          <p className="font-semibold break-all">{t('adminUsers.confirmTitle', { email: user.email })}</p>
          <p>{t(`adminUsers.removes.${user.role}`)}</p>
          <p>{t('adminUsers.cannotUndo')}</p>
          <div>
            <p className="mb-2 text-sm font-semibold text-ink">{t('adminUsers.quickReasonsLabel')}</p>
            <div className="flex flex-wrap gap-2">
              {QUICK_DELETE_REASONS[user.role].map((key) => (
                <button
                  key={key}
                  type="button"
                  disabled={remove.isPending}
                  onClick={() => {
                    setReason(t(`adminUsers.quickReasons.${key}`));
                    setReasonError(undefined);
                  }}
                  className="focus-ring min-h-11 rounded-full border border-line-strong bg-white px-3 text-left text-sm text-ink hover:bg-brand-soft disabled:opacity-60"
                >
                  {t(`adminUsers.quickReasons.${key}`)}
                </button>
              ))}
            </div>
          </div>
          <TextAreaField
            label={t('adminUsers.reasonLabel')}
            hint={t('adminUsers.reasonHint', { min: formatNumber(DELETE_REASON_MIN, language) })}
            error={reasonError}
            maxLength={DELETE_REASON_MAX}
            required
            disabled={remove.isPending}
            value={reason}
            onChange={(event) => {
              setReason(event.target.value);
              setReasonError(undefined);
            }}
          />
          <fieldset className="space-y-3">
            <legend className="mb-2 text-sm font-semibold text-ink">{t('adminUsers.block.title')}</legend>
            <div className="flex flex-wrap gap-2">
              {QUICK_BLOCKS.map((block) => (
                <button
                  key={block.key}
                  type="button"
                  disabled={remove.isPending}
                  aria-pressed={blockUnit === block.unit && blockAmount === String(block.amount)}
                  onClick={() => {
                    setBlockAmount(String(block.amount));
                    setBlockUnit(block.unit);
                    setBlockError(undefined);
                  }}
                  className="focus-ring min-h-11 rounded-full border border-line-strong bg-white px-3 text-sm text-ink hover:bg-brand-soft disabled:opacity-60 aria-pressed:border-brand aria-pressed:bg-brand-soft aria-pressed:text-brand"
                >
                  {t(`adminUsers.block.quick.${block.key}`)}
                </button>
              ))}
            </div>
            <div className="grid grid-cols-[minmax(0,1fr)_auto] items-start gap-2 sm:max-w-sm">
              <TextField
                label={t('adminUsers.block.amount')}
                type="number"
                inputMode="numeric"
                min={1}
                step={1}
                required
                disabled={remove.isPending}
                value={blockAmount}
                error={blockError}
                onChange={(event) => {
                  setBlockAmount(event.target.value);
                  setBlockError(undefined);
                }}
              />
              <SelectField
                label={t('adminUsers.block.unit')}
                disabled={remove.isPending}
                value={blockUnit}
                onChange={(event) => {
                  setBlockUnit(event.target.value as BlockUnit);
                  setBlockError(undefined);
                }}
              >
                {BLOCK_UNIT_NAMES.map((unit) => (
                  <option key={unit} value={unit}>
                    {t(`adminUsers.block.units.${unit}`)}
                  </option>
                ))}
              </SelectField>
            </div>
            <p className="text-sm text-muted">{t('adminUsers.block.hint', { email: user.email })}</p>
          </fieldset>
          <ErrorAlert error={remove.error} />
          <div className="flex flex-wrap gap-2">
            <Button variant="danger" loading={remove.isPending} onClick={confirmDelete}>
              <Trash2 aria-hidden className="size-4" />
              {t('adminUsers.confirm')}
            </Button>
            <Button variant="secondary" disabled={remove.isPending} onClick={cancel}>
              {t('adminUsers.cancel')}
            </Button>
          </div>
        </Alert>
      )}
    </Card>
  );
}
