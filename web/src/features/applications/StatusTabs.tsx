import { useId, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { formatNumber } from '../../lib/format';

/** Both sides of an application share a status switcher. Wrap rather than hiding later statuses offscreen. */
export function StatusTabs<T extends string>({
  label, options, selected, title, count, onSelect, children,
}: {
  label: string;
  options: readonly T[];
  selected: T;
  title: (value: T) => string;
  count: (value: T) => number | null;
  onSelect: (value: T) => void;
  children: ReactNode;
}) {
  const { i18n } = useTranslation();
  const id = useId();
  return (
    <>
      <div role="tablist" aria-label={label} className="status-options">
        {options.map((value, index) => {
          const total = count(value);
          return (
            <button
              key={value}
              id={id + value}
              type="button"
              role="tab"
              aria-controls={id}
              aria-selected={value === selected}
              tabIndex={value === selected ? 0 : -1}
              className="focus-ring"
              onClick={() => onSelect(value)}
              onKeyDown={(event) => {
                const last = options.length - 1;
                let next: number;
                switch (event.key) {
                  case 'Home': next = 0; break;
                  case 'End': next = last; break;
                  case 'ArrowRight': next = index === last ? 0 : index + 1; break;
                  case 'ArrowLeft': next = index === 0 ? last : index - 1; break;
                  default: return;
                }
                event.preventDefault();
                document.getElementById(id + options[next])?.focus();
                onSelect(options[next]);
              }}
            >
              {total == null ? title(value) : `${title(value)} (${formatNumber(total, i18n.language)})`}
            </button>
          );
        })}
      </div>
      <div id={id} role="tabpanel" tabIndex={0} aria-labelledby={id + selected} className="focus-ring space-y-4 rounded-panel">
        {children}
      </div>
    </>
  );
}
