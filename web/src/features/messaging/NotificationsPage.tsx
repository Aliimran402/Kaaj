import {
  BadgeCheck,
  Bell,
  BriefcaseBusiness,
  CalendarClock,
  CircleCheck,
  CircleX,
  MessageCircle,
  ShieldExclamationPoint,
  UserMinus,
  UserPlus,
} from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Badge, Button, Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
import { usePageTitle } from '../../lib/usePageTitle';
import { useNotifications, useReadAllNotifications, useReadNotification } from './api';
import { formatWhen, useNotificationText } from './notificationText';
import type { Notification, NotificationType } from './types';

const ICONS: Record<NotificationType, typeof Bell> = {
  MESSAGE: MessageCircle,
  APPLICATION_RECEIVED: UserPlus,
  APPLICATION_WITHDRAWN: UserMinus,
  APPLICATION_STATUS: CircleCheck,
  JOB_MATCH: BriefcaseBusiness,
  JOB_REMOVED: ShieldExclamationPoint,
  DOCUMENT_EXPIRING: CalendarClock,
  EMPLOYER_VERIFIED: BadgeCheck,
  EMPLOYER_REJECTED: CircleX,
};

/** M3-4: the signed-in person's notifications, the latest first. Opening one marks it read. */
export function NotificationsPage() {
  const { t } = useTranslation();
  usePageTitle(t('messaging.notifications.title'));
  const list = useNotifications();
  const readAll = useReadAllNotifications();
  const items = list.data?.pages.flatMap((page) => page.items) ?? [];
  const anyUnread = items.some((item) => !item.read);

  return (
    <>
      <PageBanner title={t('messaging.notifications.title')} subtitle={t('messaging.notifications.subtitle')}>
        {anyUnread && (
          <Button variant="secondary" className="mt-5" loading={readAll.isPending} onClick={() => readAll.mutate()}>
            {t('messaging.notifications.readAll')}
          </Button>
        )}
      </PageBanner>
      <Container className="max-w-3xl space-y-4 py-5 sm:py-7">
        <ErrorAlert error={readAll.error} />
        {list.isPending ? (
          <Spinner />
        ) : list.isError ? (
          <ErrorAlert error={list.error} />
        ) : items.length === 0 ? (
          <Card className="text-center">
            <Bell aria-hidden className="mx-auto size-10 text-brand" />
            <p className="mt-3 text-muted">{t('messaging.notifications.empty')}</p>
          </Card>
        ) : (
          <ul className="divide-y divide-line overflow-hidden rounded-panel border border-line bg-white">
            {items.map((item) => (
              <li key={item.id}>
                <NotificationRow notification={item} />
              </li>
            ))}
          </ul>
        )}
        {list.hasNextPage && (
          <div className="text-center">
            <Button variant="secondary" loading={list.isFetchingNextPage} onClick={() => void list.fetchNextPage()}>
              {t('messaging.notifications.loadMore')}
            </Button>
          </div>
        )}
      </Container>
    </>
  );
}

function NotificationRow({ notification }: { notification: Notification }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const text = useNotificationText();
  const read = useReadNotification();
  const { title, detail } = text(notification);
  const Icon = ICONS[notification.type];
  const warning = notification.type === 'JOB_REMOVED' || notification.type === 'EMPLOYER_REJECTED';

  const body = (
    <>
      <span
        aria-hidden
        className={`flex size-10 shrink-0 items-center justify-center rounded-full ${
          warning ? 'bg-danger-soft text-danger' : 'bg-brand-soft text-brand'
        }`}
      >
        <Icon className="size-5" />
      </span>
      <span className="min-w-0 flex-1">
        <span className={`block text-ink ${notification.read ? '' : 'font-semibold'}`}>{title}</span>
        {detail && <span className="mt-0.5 block text-sm break-words text-muted">{detail}</span>}
        <span className="mt-1 block text-xs text-muted">{formatWhen(notification.at, language)}</span>
      </span>
      {!notification.read && <Badge tone="brand">{t('messaging.notifications.new')}</Badge>}
    </>
  );
  const className = `focus-ring flex items-start gap-3 p-4 transition-colors focus-visible:-outline-offset-2 ${
    notification.read ? 'bg-white' : 'bg-brand-soft/60'
  }`;
  const markRead = () => {
    if (!notification.read) read.mutate(notification.id);
  };

  return notification.link ? (
    <Link to={notification.link} onClick={markRead} className={`${className} hover:bg-brand-soft`}>
      {body}
    </Link>
  ) : (
    <button type="button" onClick={markRead} className={`${className} w-full text-left`}>
      {body}
    </button>
  );
}
