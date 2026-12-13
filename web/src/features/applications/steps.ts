import type { Interview, Step } from './types';

/** The latest note the employer wrote, for the card. */
export function latestNote(steps: readonly Step[]): string | null {
  for (let index = steps.length - 1; index >= 0; index--) {
    const note = steps[index].note;
    if (note) return note;
  }
  return null;
}

/** The interview the employer called the person to last (M3-2), or null. */
export function latestInterview(steps: readonly Step[]): Interview | null {
  for (let index = steps.length - 1; index >= 0; index--) {
    const interview = steps[index].interview;
    if (interview) return interview;
  }
  return null;
}
