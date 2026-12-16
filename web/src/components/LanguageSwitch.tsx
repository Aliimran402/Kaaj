import { Globe } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { LANGUAGES, setLanguage, type Language } from '../i18n';

/** বাংলা | English toggle. The choice is remembered in this browser. */
export function LanguageSwitch() {
  const { t, i18n } = useTranslation();
  const current: Language = i18n.resolvedLanguage === 'en' ? 'en' : 'bn';
  return (
    <div
      role="group"
      aria-label={t('language.label')}
      className="flex items-center gap-0.5"
    >
      <Globe aria-hidden className="mr-1 hidden size-[1.125rem] text-muted sm:block" />
      {LANGUAGES.map((language) => {
        const active = language === current;
        return (
          <button
            key={language}
            type="button"
            lang={language}
            aria-pressed={active}
            aria-label={t(`language.${language}`)}
            onClick={() => setLanguage(language)}
            className={`focus-ring min-h-touch min-w-touch rounded-lg text-sm motion-safe:transition-colors sm:px-1 ${
              active ? 'font-bold text-brand' : 'font-medium text-muted hover:text-ink'
            }`}
          >
            <span className={`block rounded-lg px-2 py-1.5 ${active ? 'bg-brand-soft' : 'hover:bg-brand-soft/60'}`}>
              <span className="sm:hidden">{t(`language.${language}Short`)}</span>
              <span className="hidden sm:inline">{t(`language.${language}`)}</span>
            </span>
          </button>
        );
      })}
    </div>
  );
}
