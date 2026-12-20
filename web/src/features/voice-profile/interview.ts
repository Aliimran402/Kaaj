import { useState } from 'react';
import type { SeekerProfile } from '../seeker-profile/types';
import type { VoiceField, VoiceResult } from './types';
import { useVoiceValueText } from './voiceText';

export const QUESTIONS = [
  'fullName', 'primaryOccupation', 'experienceYears', 'preferredArea', 'expectedWage', 'shifts',
  'homeArea', 'skills', 'jobType', 'educationLevel', 'languages', 'phone',
] as const satisfies readonly VoiceField[];
export type Question = (typeof QUESTIONS)[number];

/** Only fields actually heard in this turn replace earlier answers. A pay range and unit move together. */
export function mergeAnswers(previous: VoiceResult | null, answer: VoiceResult): VoiceResult {
  if (!previous) return { ...answer, notHeard: [] };
  const fields = { ...previous.fields };
  for (const field of answer.heard) {
    if (field === 'expectedWage') {
      const { expectedWageMin, expectedWageMax, wagePeriod } = answer.fields;
      Object.assign(fields, { expectedWageMin, expectedWageMax, wagePeriod });
    } else {
      Object.assign(fields, { [field]: answer.fields[field] });
    }
  }
  return {
    fields,
    heard: [...new Set([...previous.heard, ...answer.heard])],
    notHeard: [],
    transcript: [previous.transcript, answer.transcript].join('\n'),
    source: previous.source === 'AI' ? 'AI' : answer.source,
  };
}

export function useInterview(profile: SeekerProfile | null) {
  const valueText = useVoiceValueText();
  const [draft, setDraft] = useState<VoiceResult | null>(null);
  const [skipped, setSkipped] = useState<Question[]>([]);
  const [editing, setEditing] = useState<Question>();
  const [review, setReview] = useState(false);
  const question = editing ?? QUESTIONS.find((field) =>
    !skipped.includes(field) && !draft?.heard.includes(field) && !valueText(field, profile));

  function accept(result: VoiceResult) {
    setDraft((current) => mergeAnswers(current, result));
    if (editing && result.heard.includes(editing)) setEditing(undefined);
  }

  function skip() {
    if (question && !skipped.includes(question)) setSkipped([...skipped, question]);
    setEditing(undefined);
  }

  function discard() {
    setDraft(null);
    setSkipped([]);
    setEditing(undefined);
    setReview(false);
  }

  return { draft, question, review, editing, accept, skip, discard, setEditing, setReview, valueText };
}
