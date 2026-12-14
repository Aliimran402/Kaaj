import { useTranslation } from 'react-i18next';
import { useOccupationName } from '../seeker-profile/api';
const CERTIFICATE = /^CERT:([a-z0-9]+(?:-[a-z0-9]+)*)$/;

export function parseCode(code: string): { kind: 'certificate'; trade: string } | null {
  const certificate = CERTIFICATE.exec(code);
  if (certificate) return { kind: 'certificate', trade: certificate[1] };
  return null;
}

export function certificateCode(occupationCode: string): string {
  return `CERT:${occupationCode}`;
}

export function useCodeLabel() {
  const { t } = useTranslation();
  const occupationName = useOccupationName();
  return (codes: readonly string[], category: string | null): string => {
    const trade = codes.map(parseCode).find((code) => code?.kind === 'certificate');
    if (trade?.kind === 'certificate') return t('credential.certificate', { trade: occupationName(trade.trade) });
    return category ?? '';
  };
}
