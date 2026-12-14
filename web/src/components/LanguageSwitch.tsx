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
      className="flex items-center rounded-control bg-brand-soft/60 px-0.5"
    >
      <Globe aria-hidden className="mx-1.5 hidden size-4 text-muted sm:block" />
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
            className={`focus-ring min-h-touch min-w-touch rounded-lg px-1 sm:px-3 text-sm transition-colors ${
              active ? 'bg-brand font-bold text-white' : 'text-ink hover:bg-brand-soft'
            }`}
          >
            <span className="sm:hidden">{t(`language.${language}Short`)}</span>
            <span className="hidden sm:inline">{t(`language.${language}`)}</span>
          </button>
        );
      })}
    </div>
  );
}
