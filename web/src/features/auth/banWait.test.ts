import { describe, expect, it } from 'vitest';
import i18n from '../../i18n';
import { banWaitText } from './banWait';

describe('banWaitText', () => {
  const en = i18n.getFixedT('en');
  const bn = i18n.getFixedT('bn');

  it('uses seconds under a minute, otherwise minutes rounded up, as the server does', () => {
    expect(banWaitText(1, en, 'en')).toBe('1 second');
    expect(banWaitText(45, en, 'en')).toBe('45 seconds');
    expect(banWaitText(60, en, 'en')).toBe('1 minute');
    expect(banWaitText(61, en, 'en')).toBe('2 minutes');
    expect(banWaitText(3600, en, 'en')).toBe('1 hour');
    expect(banWaitText(5400, en, 'en')).toBe('1 hour 30 minutes');
    expect(banWaitText(86_400, en, 'en')).toBe('1 day');
  });

  it('writes Bangla with Bangla digits', () => {
    expect(banWaitText(720, bn, 'bn')).toBe('১২ মিনিট');
    expect(banWaitText(5400, bn, 'bn')).toBe('১ ঘণ্টা ৩০ মিনিট');
  });

  it('gives nothing for a missing or broken value', () => {
    expect(banWaitText(0, en, 'en')).toBeNull();
    expect(banWaitText(Number.NaN, en, 'en')).toBeNull();
    expect(banWaitText(-5, en, 'en')).toBeNull();
  });
});
