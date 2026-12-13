import { useTranslation } from 'react-i18next';
import { formatDay, formatNumber } from '../../lib/format';
import type { Notification, NotificationParams } from './types';

// View helpers: the server sends what happened as values; these put them into a sentence in the reader's language.

/** The post's title in the reader's language, the other one if that is missing. */
export function jobTitle(params: { jobTitleBn?: string | null; jobTitleEn?: string | null }, language: string) {
  return (language === 'en' ? params.jobTitleEn || params.jobTitleBn : params.jobTitleBn || params.jobTitleEn) || null;
}

/** A sentence for the notification (title) and, for some, a second line (detail). */
export function useNotificationText() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';

  return ({ type, params }: Notification): { title: string; detail: string | null } => {
    const p: NotificationParams = params;
    const job = jobTitle(p, language) ?? t('messaging.notifications.aJob');
    const name = p.name || t('messaging.notifications.someone');
    const employer = p.employerName || t('messaging.notifications.theEmployer');
    const count = p.count ?? 1;
    const many = count > 1;
    const countText = formatNumber(count, language);

    switch (type) {
      case 'MESSAGE':
        return {
          title: many
            ? t('messaging.notifications.text.messageMany', { name, number: countText })
            : t('messaging.notifications.text.message', { name }),
          detail: p.preview ? `“${p.preview}”` : null,
        };
      case 'APPLICATION_RECEIVED':
        return {
          title: many
            ? t('messaging.notifications.text.receivedMany', { job, number: countText })
            : t('messaging.notifications.text.received', { name, job }),
          detail: null,
        };
      case 'APPLICATION_WITHDRAWN':
        return { title: t('messaging.notifications.text.withdrawn', { name, job }), detail: null };
      case 'APPLICATION_STATUS':
        return {
          title: t(`messaging.notifications.text.status.${p.status ?? 'VIEWED'}`, { employer, job }),
          detail: null,
        };
      case 'JOB_MATCH': {
        const area = p.areaName ?? '';
        let detail: string;
        if (p.remote) detail = t('messaging.notifications.text.matchRemote', { employer });
        else if (p.km != null)
          detail = t('messaging.notifications.text.matchNear', {
            employer,
            area,
            km: formatNumber(p.km, language, { maximumFractionDigits: 1 }),
          });
        else detail = t('messaging.notifications.text.matchArea', { employer, area });
        return { title: t('messaging.notifications.text.match', { job }), detail };
      }
      case 'JOB_REMOVED':
        return {
          title: t('messaging.notifications.text.removed', { job }),
          detail: t('messaging.notifications.text.removedHint'),
        };
      case 'DOCUMENT_EXPIRING': {
        const date = formatDay(p.expiresOn, language);
        const licence = (p.codes ?? []).some((code) => code.startsWith('DRIVING_'));
        return {
          title: licence
            ? t('messaging.notifications.text.expiringLicence', { date })
            : t('messaging.notifications.text.expiringCertificate', { date }),
          detail: t('messaging.notifications.text.expiringHint'),
        };
      }
      case 'EMPLOYER_VERIFIED':
        return { title: t('messaging.notifications.text.verified'), detail: null };
      case 'EMPLOYER_REJECTED':
        return {
          title: t('messaging.notifications.text.rejected'),
          detail: p.reason ? t('messaging.notifications.text.rejectedReason', { reason: p.reason }) : null,
        };
    }
  };
}

/** Today: the time ("10:05 am"); before: the day and time. */
export function formatWhen(iso: string | null | undefined, language: string, now: Date = new Date()): string {
  if (!iso) return '';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '';
  const locale = language === 'en' ? 'en-GB' : 'bn-BD';
  const time: Intl.DateTimeFormatOptions = { hour: 'numeric', minute: '2-digit', hour12: true };
  if (date.toDateString() === now.toDateString()) return new Intl.DateTimeFormat(locale, time).format(date);
  return new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short', ...time }).format(date);
}
