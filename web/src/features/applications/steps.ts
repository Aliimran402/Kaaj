import type { Step } from './types';

/** The latest note the employer wrote, for the card. */
export function latestNote(steps: readonly Step[]): string | null {
  for (let index = steps.length - 1; index >= 0; index--) {
    const note = steps[index].note;
    if (note) return note;
  }
  return null;
}
