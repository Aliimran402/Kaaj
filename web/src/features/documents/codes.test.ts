import { describe, expect, it } from 'vitest';
import { certificateCode, licenceCode, licenceParts, parseCode } from './codes';

describe('document codes', () => {
  it('reads licence and certificate codes, and refuses anything else', () => {
    expect(parseCode('DRIVING_PRO_LIGHT')).toEqual({ kind: 'licence', professional: true, licenceClass: 'LIGHT' });
    expect(parseCode('DRIVING_THREE_WHEELER')).toEqual({
      kind: 'licence',
      professional: false,
      licenceClass: 'THREE_WHEELER',
    });
    expect(parseCode('CERT:ac-technician')).toEqual({ kind: 'certificate', trade: 'ac-technician' });
    expect(parseCode('DRIVING_PRO_BOAT')).toBeNull();
    expect(parseCode('CERT:Welder')).toBeNull();
  });

  it('writes codes the way the server does', () => {
    expect(licenceCode('HEAVY', true)).toBe('DRIVING_PRO_HEAVY');
    expect(licenceCode('MOTORCYCLE', false)).toBe('DRIVING_MOTORCYCLE');
    expect(certificateCode('welder')).toBe('CERT:welder');
  });

  it("collects a licence's classes, lightest first", () => {
    expect(licenceParts(['DRIVING_PRO_LIGHT', 'DRIVING_PRO_MOTORCYCLE', 'CERT:welder'])).toEqual({
      classes: ['MOTORCYCLE', 'LIGHT'],
      professional: true,
    });
    expect(licenceParts([])).toEqual({ classes: [], professional: false });
  });
});
