import { Search } from 'lucide-react';
import { useId, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '../../components/ui';
import { MAX_SEARCH_TEXT } from './filters';

/** The landing page starts a new search. The results page keeps its filters and sort. */
export function JobSearchForm({ value = '', onSearch }: { value?: string; onSearch: (words: string) => void }) {
  const { t } = useTranslation();
  const id = useId();

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const words = new FormData(event.currentTarget).get('q');
    onSearch(typeof words === 'string' ? words.trim() : '');
  }

  return (
    <form
      role="search"
      onSubmit={submit}
      className="mt-5 flex max-w-3xl items-center gap-1 rounded-panel bg-white p-1.5 text-left shadow-search focus-within:ring-2 focus-within:ring-brand motion-safe:transition-shadow lg:mt-6 lg:p-2"
    >
      <label htmlFor={id} className="sr-only">{t('jobSearch.searchLabel')}</label>
      <Search aria-hidden className="ml-2 size-5 shrink-0 text-brand sm:ml-3 sm:size-[1.375rem]" />
      <input
        key={value}
        id={id}
        name="q"
        type="search"
        defaultValue={value}
        maxLength={MAX_SEARCH_TEXT}
        enterKeyHint="search"
        placeholder={t('jobSearch.searchPlaceholder')}
        className="min-h-touch min-w-0 flex-1 px-1.5 text-base text-ink outline-none placeholder:text-muted sm:px-2.5"
      />
      <Button type="submit" className="shrink-0 px-4 sm:px-6 lg:min-h-12 lg:px-8 lg:text-base">
        {t('jobSearch.searchButton')}
      </Button>
    </form>
  );
}
