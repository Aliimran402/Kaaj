import type { TFunction } from 'i18next';
import { formatNumber } from '../../lib/format';

// Model (browser): how long an admin's ban on an email has left, in words, as identity/internal/EmailBlocks.java
// says it on the sign-up page: seconds under a minute, otherwise minutes rounded up ("1 hour 30 minutes").

type Unit = 'day' | 'hour' | 'minute' | 'second';

/** "12 minutes", "1 hour 30 minutes", "45 seconds"; in Bangla "১২ মিনিট". Null for a missing or broken value. */
export function banWaitText(seconds: number, t: TFunction, language: string): string | null {
  if (!Number.isFinite(seconds) || seconds <= 0) return null;
  const whole = Math.ceil(seconds);
  const parts: [number, Unit][] = [];
  if (whole < 60) {
    parts.push([whole, 'second']);
  } else {
    const minutes = Math.ceil(whole / 60);
    const days = Math.floor(minutes / 1440);
    const hours = Math.floor((minutes % 1440) / 60);
    const rest = minutes % 60;
    if (days) parts.push([days, 'day']);
    if (hours) parts.push([hours, 'hour']);
    if (rest) parts.push([rest, 'minute']);
  }
  return parts
    .map(([count, unit]) => t(`auth.banned.units.${unit}${count === 1 ? '' : 's'}`, { n: formatNumber(count, language) }))
    .join(' ');
}
