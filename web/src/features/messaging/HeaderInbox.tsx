import { Bell, MessageCircle } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { NavLink } from 'react-router';
import { formatNumber } from '../../lib/format';
import type { Me } from '../auth/api';
import { useLiveEvents, useUnreadCounts } from './api';

/**
 * The header's messages and notifications links with their unread counts, for job seekers and employers. While it is
 * shown, the page keeps the live stream open, so the counts change the moment something happens.
 */
export function HeaderInbox({ user }: { user: Me }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const enabled = user.role === 'SEEKER' || user.role === 'EMPLOYER';
  useLiveEvents(enabled);
  const counts = useUnreadCounts(enabled);
  if (!enabled) return null;
  const notifications = counts.data?.notifications ?? 0;
  const messages = counts.data?.messages ?? 0;
  return (
    <>
      <InboxLink
        to="/messages"
        icon={MessageCircle}
        count={messages}
        label={messages > 0 ? t('messaging.header.messagesUnread', { number: formatNumber(messages, language) }) : t('messaging.header.messages')}
      />
      <InboxLink
        to="/notifications"
        icon={Bell}
        count={notifications}
        label={
          notifications > 0
            ? t('messaging.header.notificationsUnread', { number: formatNumber(notifications, language) })
            : t('messaging.header.notifications')
        }
      />
    </>
  );
}

function InboxLink({ to, icon: Icon, count, label }: { to: string; icon: typeof Bell; count: number; label: string }) {
  const { i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  return (
    <NavLink
      to={to}
      aria-label={label}
      title={label}
      className={({ isActive }) =>
        `focus-ring relative inline-flex size-10 shrink-0 items-center justify-center rounded-full hover:bg-brand-soft ${
          isActive ? 'bg-brand-soft text-brand' : 'text-muted'
        }`
      }
    >
      <Icon aria-hidden className="size-5" />
      {count > 0 && (
        <span
          aria-hidden
          className="absolute -top-0.5 -right-0.5 flex h-5 min-w-5 items-center justify-center rounded-full bg-danger px-1 text-[11px] leading-none font-bold text-white ring-2 ring-white"
        >
          {count > 99 ? formatNumber(99, language) + '+' : formatNumber(count, language)}
        </span>
      )}
    </NavLink>
  );
}
