import { Plus, X } from 'lucide-react';
import { useId, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, FieldMessage } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { MAX_SKILLS } from './types';

type Props = {
  value: string[];
  onChange: (skills: string[]) => void;
  /** Skills that go with the chosen category, in the current language. */
  suggestions: string[];
  error?: string;
};

const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

/** The skills a job needs, as removable chips: type one, or tap a suggestion for the category. */
export function JobSkillsField({ value, onChange, suggestions, error }: Props) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const inputId = useId();
  const [text, setText] = useState('');
  const full = value.length >= MAX_SKILLS;
  const open = suggestions.filter((skill) => !value.some((chosen) => same(chosen, skill))).slice(0, 8);

  function add(skill: string) {
    const cleaned = skill.trim().slice(0, 60);
    if (!cleaned || full || value.some((chosen) => same(chosen, cleaned))) return;
    onChange([...value, cleaned]);
  }

  function addTyped() {
    add(text);
    setText('');
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'Enter') {
      event.preventDefault(); // Enter adds the skill instead of submitting the form
      addTyped();
    }
  }

  return (
    <div>
      <label htmlFor={inputId} className="mb-1.5 block text-sm font-semibold text-ink">
        {t('employerJobs.form.skills')}
        <span className="ml-1.5 font-normal text-muted">({t('common.optional')})</span>
      </label>
      {value.length > 0 && (
        <ul className="mb-3 flex flex-wrap gap-2">
          {value.map((skill) => (
            <li
              key={skill}
              className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-line bg-page py-0.5 pr-1 pl-3 text-sm text-ink"
            >
              {skill}
              <button
                type="button"
                onClick={() => onChange(value.filter((chosen) => chosen !== skill))}
                aria-label={t('employerJobs.form.removeSkill', { name: skill })}
                className="focus-ring grid size-11 shrink-0 place-items-center rounded-md text-muted hover:bg-white hover:text-danger"
              >
                <X aria-hidden className="size-4" />
              </button>
            </li>
          ))}
        </ul>
      )}
      <div className="flex gap-2">
        <input
          id={inputId}
          value={text}
          maxLength={60}
          disabled={full}
          onChange={(event) => setText(event.target.value)}
          onKeyDown={onKeyDown}
          placeholder={t('employerJobs.form.skillPlaceholder')}
          aria-invalid={error ? true : undefined}
          className={`focus-ring block min-h-12 w-full min-w-0 rounded-lg border bg-white px-3.5 text-base text-ink placeholder:text-muted/70 ${error ? 'border-danger' : 'border-field'}`}
        />
        <Button variant="secondary" className="shrink-0" disabled={full || !text.trim()} onClick={addTyped}>
          <Plus aria-hidden className="size-4" />
          {t('employerJobs.form.addSkill')}
        </Button>
      </div>
      <p className="mt-1.5 text-sm text-muted">
        {t('employerJobs.form.skillsHint', { max: formatNumber(MAX_SKILLS, language) })}
      </p>
      {open.length > 0 && !full && (
        <div className="mt-3">
          <p className="text-xs font-semibold text-muted">{t('employerJobs.form.suggestions')}</p>
          <ul className="mt-1.5 flex flex-wrap gap-2">
            {open.map((skill) => (
              <li key={skill}>
                <button
                  type="button"
                  onClick={() => add(skill)}
                  className="focus-ring inline-flex min-h-touch items-center gap-1 rounded-control border border-dashed border-brand/40 px-3 text-sm font-medium text-brand hover:bg-brand-soft"
                >
                  <Plus aria-hidden className="size-3.5" />
                  {skill}
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}
      {error && <FieldMessage>{error}</FieldMessage>}
    </div>
  );
}
