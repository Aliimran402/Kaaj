import { Volume2 } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '../../components/ui';
import type { Question } from './interview';

export function SpokenQuestion({ question, language, disabled }: {
  question: Question; language: 'en' | 'bn'; disabled: boolean;
}) {
  const { t } = useTranslation();
  const text = t(`guide.questions.${question}`, { lng: language });
  const title = useRef<HTMLHeadingElement>(null);
  useEffect(() => title.current?.focus(), [question]);
  const [failed, setFailed] = useState(false);
  const supported = Boolean(window.speechSynthesis && window.SpeechSynthesisUtterance);
  useEffect(() => () => window.speechSynthesis?.cancel(), [text, disabled]);

  function speak() {
    try {
      window.speechSynthesis.cancel();
      setFailed(false);
      const utterance = new SpeechSynthesisUtterance(text);
      utterance.lang = language === 'bn' ? 'bn-BD' : 'en-US';
      utterance.onerror = ({ error }) => {
        if (error !== 'canceled' && error !== 'interrupted') setFailed(true);
      };
      window.speechSynthesis.speak(utterance);
    } catch {
      setFailed(true);
    }
  }

  return (
    <div aria-live="polite">
      <h2 ref={title} tabIndex={-1} lang={language} className="text-xl font-bold text-ink outline-none">{text}</h2>
      {supported && (
        <Button variant="ghost" className="px-1" disabled={disabled} onClick={speak}>
          <Volume2 aria-hidden className="size-4" />{t('guide.listen')}
        </Button>
      )}
      {failed && <p className="text-sm text-muted">{t('guide.speechError')}</p>}
    </div>
  );
}
