import { ChevronLeft, ChevronRight } from 'lucide-react';

export function SlideArrow({ label, previous, disabled, move }: {
  label: string;
  previous?: boolean;
  disabled?: boolean;
  move: (direction: -1 | 1) => void;
}) {
  const Icon = previous ? ChevronLeft : ChevronRight;
  return (
    <button
      type="button"
      aria-label={label}
      aria-disabled={disabled || undefined}
      onClick={disabled ? undefined : () => move(previous ? -1 : 1)}
      onKeyDown={(event) => {
        if (event.key === 'ArrowLeft') move(-1);
        else if (event.key === 'ArrowRight') move(1);
        else return;
        event.preventDefault();
      }}
      className="focus-ring grid size-11 shrink-0 place-items-center rounded-full border border-line-strong bg-white text-brand hover:border-brand hover:bg-brand hover:text-white aria-disabled:pointer-events-none aria-disabled:opacity-40 motion-safe:transition-colors"
    >
      <Icon aria-hidden className="size-5" />
    </button>
  );
}
