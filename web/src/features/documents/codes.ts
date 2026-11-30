import { useTranslation } from 'react-i18next';
import { useOccupationName } from '../seeker-profile/api';
import { LICENCE_CLASSES, type LicenceClass } from './types';

// Model: DocumentCodes (shared/DocumentCode.java) as the app shows them.
//   DRIVING_PRO_LIGHT: professional licence, light vehicle · DRIVING_MOTORCYCLE: non-professional · CERT:welder

export type ParsedCode =
  | { kind: 'licence'; professional: boolean; licenceClass: LicenceClass }
  | { kind: 'certificate'; trade: string };

const LICENCE = /^DRIVING_(PRO_)?(MOTORCYCLE|THREE_WHEELER|LIGHT|MEDIUM|HEAVY)$/;
const CERTIFICATE = /^CERT:([a-z0-9]+(?:-[a-z0-9]+)*)$/;

export function parseCode(code: string): ParsedCode | null {
  const licence = LICENCE.exec(code);
  if (licence) return { kind: 'licence', professional: Boolean(licence[1]), licenceClass: licence[2] as LicenceClass };
  const certificate = CERTIFICATE.exec(code);
  if (certificate) return { kind: 'certificate', trade: certificate[1] };
  return null;
}

export function licenceCode(licenceClass: LicenceClass, professional: boolean): string {
  return `DRIVING_${professional ? 'PRO_' : ''}${licenceClass}`;
}

export function certificateCode(occupationCode: string): string {
  return `CERT:${occupationCode}`;
}

/** The classes in a licence's codes, lightest first, and whether it is professional. */
type LicenceCode = Extract<ParsedCode, { kind: 'licence' }>;

export function licenceParts(codes: readonly string[]): { classes: LicenceClass[]; professional: boolean } {
  const parsed = codes.map(parseCode).filter((code): code is LicenceCode => code?.kind === 'licence');
  return {
    classes: LICENCE_CLASSES.filter((licenceClass) => parsed.some((code) => code.licenceClass === licenceClass)),
    professional: parsed.some((code) => code.professional),
  };
}

/**
 * The words on a badge: "Professional driving licence · Light vehicle, Motorcycle", "Certificate · Welder".
 * Falls back to the category as printed when the codes say nothing.
 */
export function useCodeLabel() {
  const { t, i18n } = useTranslation();
  const occupationName = useOccupationName();
  const language = i18n.resolvedLanguage ?? 'bn';
  return (codes: readonly string[], category: string | null): string => {
    const list = new Intl.ListFormat(language === 'en' ? 'en' : 'bn', { type: 'conjunction' });
    const { classes, professional } = licenceParts(codes);
    if (classes.length > 0) {
      const names = list.format(classes.map((licenceClass) => t(`credential.classes.${licenceClass}`)));
      return professional ? t('credential.proLicence', { classes: names }) : t('credential.licence', { classes: names });
    }
    const trade = codes.map(parseCode).find((code) => code?.kind === 'certificate');
    if (trade?.kind === 'certificate') return t('credential.certificate', { trade: occupationName(trade.trade) });
    return category ?? '';
  };
}
