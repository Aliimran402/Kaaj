import { toAsciiDigits } from './format';

// Model: what the rule checks and the AI check found in a job post (job/Finding.java), shared by the job-post
// assistant (M3-5), the employer's screening notice and the admin's moderation queue (M3-6).

export const FINDING_KINDS = ['BLOCK', 'REVIEW', 'QUESTION', 'NUDGE', 'REMOVED'] as const;
/** BLOCK stops a post; REVIEW sends it to an admin; QUESTION and NUDGE only ask; REMOVED: the assistant took it out. */
export type FindingKind = (typeof FINDING_KINDS)[number];

/** The codes the app has words for (findings.code.*); any other code shows a general sentence. */
export const FINDING_CODES = [
  'money-request',
  'contact-details',
  'unfair-requirement',
  'easy-money',
  'overseas-no-licence',
  'wage-missing',
  'long-day',
  'ai-high-risk',
  'ai-unavailable',
] as const;
export type FindingCode = (typeof FINDING_CODES)[number];

export type Finding = {
  kind: FindingKind;
  code: string;
  /** The words of the post the finding is about, when there are any. */
  quote: string | null;
};

export function isKnownCode(code: string): code is FindingCode {
  return (FINDING_CODES as readonly string[]).includes(code);
}

/** Most serious first: what blocks, then what sends to review, then questions, nudges and removals. No repeats. */
export function sortFindings(findings: readonly Finding[]): Finding[] {
  const seen = new Set<string>();
  return [...findings]
    .sort((a, b) => FINDING_KINDS.indexOf(a.kind) - FINDING_KINDS.indexOf(b.kind))
    .filter((finding) => {
      const key = `${finding.kind}|${finding.code}|${finding.quote ?? ''}`;
      if (seen.has(key)) return false;
      seen.add(key);
      return true;
    });
}

/** A piece of text, and whether it is one of the quoted red flags. */
export type TextPart = { text: string; hit: boolean };

const COMBINING = /\p{M}/u;

/**
 * Splits a post's text so the quoted red flags can be highlighted for the moderator. Matching ignores letter case and
 * Bangla vs. English digits ("০১৭১২…" matches the quote "01712…"), and never cuts a Bangla vowel sign off its letter.
 */
export function highlightParts(text: string, quotes: readonly (string | null | undefined)[]): TextPart[] {
  if (!text) return [];
  // Bangla digits are one UTF-16 unit each, like ASCII digits, so positions in the copy match the text.
  const haystack = toAsciiDigits(text).toLowerCase();
  const marks = new Array<boolean>(text.length).fill(false);
  for (const quote of quotes) {
    const needle = quote ? toAsciiDigits(quote).toLowerCase().replace(/…$/, '').trim() : '';
    if (needle.length < 2) continue;
    let from = 0;
    for (;;) {
      const at = haystack.indexOf(needle, from);
      if (at < 0) break;
      let end = at + needle.length;
      while (end < text.length && COMBINING.test(text[end])) end++;
      marks.fill(true, at, end);
      from = end;
    }
  }
  const parts: TextPart[] = [];
  for (let i = 0; i < text.length; i++) {
    const last = parts.at(-1);
    if (last && last.hit === marks[i]) last.text += text[i];
    else parts.push({ text: text[i], hit: marks[i] });
  }
  return parts;
}

/** What an admin can decide about a reported or held-back post (M3-6). */
export const JOB_DECISIONS = ['REMOVE_POST', 'SUSPEND_EMPLOYER', 'DISMISS'] as const;
/** What an admin can decide about a reported chat message (M3-4). */
export const MESSAGE_DECISIONS = ['REMOVE_MESSAGE', 'SUSPEND_SENDER', 'DISMISS'] as const;
export const CASE_DECISIONS = ['REMOVE_POST', 'SUSPEND_EMPLOYER', 'REMOVE_MESSAGE', 'SUSPEND_SENDER', 'DISMISS'] as const;
export type CaseDecision = (typeof CASE_DECISIONS)[number];

export const NOTE_MIN = 3;
export const NOTE_MAX = 500;

/**
 * Every decision needs a note of 3 to 500 characters, like on the server (TrustService.decide): the audit log keeps
 * why a post was removed, an employer suspended, or a case dismissed. Returns an i18n key, or null.
 */
export function decisionNoteError(note: string): 'cases.noteRequired' | 'cases.noteTooLong' | null {
  const length = note.trim().length;
  if (length < NOTE_MIN) return 'cases.noteRequired';
  if (length > NOTE_MAX) return 'cases.noteTooLong';
  return null;
}
