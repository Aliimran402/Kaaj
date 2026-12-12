import { describe, expect, it } from 'vitest';
import { decisionNoteError, highlightParts, sortFindings, type Finding } from './trust';

const hits = (text: string, quotes: (string | null)[]) =>
  highlightParts(text, quotes)
    .filter((part) => part.hit)
    .map((part) => part.text);

describe('highlightParts', () => {
  it('marks every quoted red flag, ignoring letter case', () => {
    const text = 'Registration fee 500 taka. Pay the FEE before joining.';
    expect(hits(text, ['fee'])).toEqual(['fee', 'FEE']);
    expect(highlightParts(text, ['fee']).map((part) => part.text).join('')).toBe(text);
  });

  it('matches Bangla digits against a quote written with English digits, and the other way round', () => {
    expect(hits('যোগাযোগ: ০১৭১২৩৪৫৬৭৮', ['01712345678'])).toEqual(['০১৭১২৩৪৫৬৭৮']);
    expect(hits('Call 01712345678 now', ['০১৭১২৩৪৫৬৭৮'])).toEqual(['01712345678']);
  });

  it('never leaves a Bangla vowel sign on its own after a highlight', () => {
    // "জামানত" inside "জামানতে": the "ে" stays with its letter
    expect(hits('আগে জামানতে ৫০০ টাকা', ['জামানত'])).toEqual(['জামানতে']);
  });

  it('ignores empty and one-letter quotes, and a trailing ellipsis', () => {
    expect(hits('a b c', [null, '', 'a'])).toEqual([]);
    expect(hits('Send money by bKash today', ['money by bKash…'])).toEqual(['money by bKash']);
    expect(highlightParts('', ['x'])).toEqual([]);
  });
});

describe('sortFindings', () => {
  it('puts what blocks first, then reviews, questions, tips and removals, without repeats', () => {
    const findings: Finding[] = [
      { kind: 'REMOVED', code: 'contact-details', quote: '01712345678' },
      { kind: 'QUESTION', code: 'long-day', quote: null },
      { kind: 'BLOCK', code: 'money-request', quote: 'fee' },
      { kind: 'REVIEW', code: 'easy-money', quote: null },
      { kind: 'BLOCK', code: 'money-request', quote: 'fee' },
    ];
    expect(sortFindings(findings).map((finding) => finding.kind)).toEqual(['BLOCK', 'REVIEW', 'QUESTION', 'REMOVED']);
  });
});

describe('decisionNoteError', () => {
  it('needs a note of 3 to 500 characters for every decision, like the server', () => {
    expect(decisionNoteError('')).toBe('cases.noteRequired');
    expect(decisionNoteError('  ok  ')).toBe('cases.noteRequired');
    expect(decisionNoteError('Asked for a fee')).toBeNull();
    expect(decisionNoteError('x'.repeat(500))).toBeNull();
    expect(decisionNoteError('x'.repeat(501))).toBe('cases.noteTooLong');
  });
});
