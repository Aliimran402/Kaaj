import { expect, it } from 'vitest';
import { certificateCode, parseCode } from './codes';

it('recognizes private certificate trade codes and ignores retired licence codes', () => {
  expect(parseCode(certificateCode('welder'))).toEqual({ kind: 'certificate', trade: 'welder' });
  expect(parseCode('DRIVING_PRO_LIGHT')).toBeNull();
  expect(parseCode('CERT:')).toBeNull();
});
