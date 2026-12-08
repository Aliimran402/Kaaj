import { CalendarDays, Inbox, KeyRound, MailCheck, MailWarning, Search, Trash2 } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, Badge, Button, Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
import { formatDate, formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { useDeleteUser, useUserCounts, useUsers } from './api';
import { MANAGED_ROLES, type AdminUser, type ManagedRole } from './types';

/** View: the admin's users page. Job seekers and employers, newest first, and deleting one with everything theirs. */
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
              <UserRow
                user={user}
                onDeleted={() => setNotice(t('adminUsers.deleted', { email: user.email }))}
              />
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

function UserRow({ user, onDeleted }: { user: AdminUser; onDeleted: () => void }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const remove = useDeleteUser();
  const [confirming, setConfirming] = useState(false);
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
          {!confirming && (
            <Button variant="danger" onClick={() => setConfirming(true)}>
              <Trash2 aria-hidden className="size-4" />
              {t('adminUsers.delete')}
            </Button>
          )}
        </div>
      </div>

      {confirming && (
        <Alert tone="warning">
          <p className="font-semibold break-all">{t('adminUsers.confirmTitle', { email: user.email })}</p>
          <p>{t(`adminUsers.removes.${user.role}`)}</p>
          <p>{t('adminUsers.cannotUndo')}</p>
          <ErrorAlert error={remove.error} />
          <div className="flex flex-wrap gap-2">
            <Button
              variant="danger"
              loading={remove.isPending}
              onClick={() => remove.mutate(user, { onSuccess: onDeleted })}
            >
              <Trash2 aria-hidden className="size-4" />
              {t('adminUsers.confirm')}
            </Button>
            <Button
              variant="secondary"
              disabled={remove.isPending}
              onClick={() => {
                setConfirming(false);
                remove.reset();
              }}
            >
              {t('adminUsers.cancel')}
            </Button>
          </div>
        </Alert>
      )}
    </Card>
  );
}
