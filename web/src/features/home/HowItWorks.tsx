import { ArrowRight, Building2, Pause, Play, UserRound } from 'lucide-react';
import { useEffect, useRef, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { ButtonLink, Container } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import type { Role } from '../auth/api';
import { GuideIllustration } from './GuideIllustration';
import './how-it-works.css';

const guides = [
  { key: 'seekers', role: 'SEEKER', icon: UserRound, steps: ['profile', 'search', 'apply'] },
  { key: 'employers', role: 'EMPLOYER', icon: Building2, steps: ['verify', 'post', 'hire'] },
] as const;
const stepKeys = ['step1', 'step2', 'step3'] as const;

export function HowItWorks({ accountRole }: { accountRole?: Role }) {
  const { t, i18n } = useTranslation();
  const [selected, setSelected] = useState(accountRole === 'EMPLOYER' ? 1 : 0);
  const [visible, setVisible] = useState(false);
  const [paused, setPaused] = useState(false);
  const panels = useRef<HTMLDivElement>(null);
  const playbackLabel = t(paused ? 'home.how.resume' : 'home.how.pause');

  useEffect(() => {
    const threshold = 0.25;
    let inView = typeof IntersectionObserver === 'undefined';
    const update = () => setVisible(inView && !document.hidden);
    const observer = typeof IntersectionObserver === 'undefined' ? null : new IntersectionObserver(([entry]) => {
      inView = entry.intersectionRatio >= threshold;
      update();
    }, { threshold });
    if (panels.current) observer?.observe(panels.current);
    document.addEventListener('visibilitychange', update);
    update();
    return () => {
      observer?.disconnect();
      document.removeEventListener('visibilitychange', update);
    };
  }, []);

  function changeTab(event: KeyboardEvent<HTMLButtonElement>) {
    let next: number;
    switch (event.key) {
      case 'ArrowRight':
      case 'ArrowLeft': next = 1 - selected; break;
      case 'Home': next = 0; break;
      case 'End': next = 1; break;
      default: return;
    }
    event.preventDefault();
    setSelected(next);
    event.currentTarget.parentElement?.querySelectorAll('button')[next]?.focus();
  }

  return (
    <section id="how-it-works" tabIndex={-1} aria-labelledby="how-it-works-title"
      className="scroll-mt-4 border-t border-line bg-white">
      <Container className="py-8 sm:py-10 lg:py-12">
        <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
          <div className="flex items-center justify-between gap-2 md:justify-start">
            <h2 id="how-it-works-title" className="font-display text-xl font-bold sm:text-2xl lg:text-[1.75rem]">
              {t('home.how.title')}
            </h2>
            <button type="button" aria-label={playbackLabel} title={playbackLabel}
              onClick={() => setPaused((value) => !value)}
              className="focus-ring grid size-11 shrink-0 place-items-center rounded-full text-brand hover:bg-brand-soft max-md:-my-2 motion-safe:transition-colors motion-reduce:hidden">
              {paused ? <Play aria-hidden className="size-4 fill-current" /> : <Pause aria-hidden className="size-4 fill-current" />}
            </button>
          </div>
          <div className="guide-tabs relative grid grid-cols-2 rounded-panel bg-brand-soft p-1"
            role="tablist" aria-labelledby="how-it-works-title" data-selected={selected}>
            {guides.map(({ key, icon: Icon }, index) => (
              <button type="button" role="tab" key={key} id={`guide-${key}`} aria-controls={`steps-${key}`}
                aria-selected={selected === index} tabIndex={selected === index ? 0 : -1}
                onClick={() => setSelected(index)} onKeyDown={changeTab}
                className="focus-ring relative flex min-h-touch items-center justify-center gap-1.5 rounded-control px-1 font-display text-[0.875rem] font-bold text-muted hover:text-brand aria-selected:text-brand motion-safe:transition-colors min-[23rem]:text-sm sm:gap-2 sm:px-5">
                <Icon aria-hidden className="hidden size-[1.125rem] min-[22rem]:block" />
                {t(`home.how.${key}.title`)}
              </button>
            ))}
          </div>
        </div>

        {/* Both guides share one grid cell so switching roles keeps the footer and CTA in place. */}
        <div ref={panels} className="mt-7 grid sm:mt-9">
          {guides.map(({ key, role: audience, steps }, index) => (
            <div key={key} id={`steps-${key}`} role="tabpanel" aria-labelledby={`guide-${key}`}
              tabIndex={0} aria-hidden={index !== selected} inert={index !== selected}
              data-motion={paused ? 'paused' : visible ? 'playing' : 'offscreen'}
              className="guide-panel col-start-1 row-start-1 flex flex-col items-center rounded-panel aria-hidden:invisible">
              <ol className="grid w-full flex-1 gap-y-6 md:grid-cols-3">
                {stepKeys.map((step, i) => (
                  <li key={step} className="guide-step relative flex items-start gap-3 min-[24rem]:gap-4 md:flex-col md:items-center md:px-3 md:text-center lg:px-6">
                    <div className="guide-art relative shrink-0" aria-hidden>
                      <GuideIllustration art={steps[i]} />
                      <span className="absolute bottom-0 left-0 grid size-6 place-items-center rounded-full bg-brand font-display text-xs font-bold text-white ring-[3px] ring-white md:size-8 md:text-sm">
                        {formatNumber(i + 1, i18n.resolvedLanguage ?? 'bn')}
                      </span>
                    </div>
                    {i < steps.length - 1 && (
                      <svg className="guide-arrow" viewBox="0 0 200 48" fill="none" preserveAspectRatio="none" aria-hidden>
                        <path d="M3 36 Q95 -14 193 31" strokeDasharray="4 7" />
                        <path d="m185 20 10 12-15 3" />
                      </svg>
                    )}
                    <div>
                      <h3 className="font-display text-base font-bold md:text-lg lg:text-xl">
                        {t(`home.how.${key}.${step}.title`)}
                      </h3>
                      <p className="mt-1 text-sm text-muted md:mx-auto md:max-w-[33ch] md:text-balance lg:mt-2 lg:text-base">
                        {t(`home.how.${key}.${step}.text`)}
                      </p>
                    </div>
                  </li>
                ))}
              </ol>
              {!accountRole && (
                <ButtonLink to={`/register?role=${audience}`} size="lg" className="group mt-7 max-sm:w-full sm:mt-9">
                  {t(`home.how.${key}.cta`)}
                  <ArrowRight aria-hidden className="size-[1.125rem] motion-safe:transition-transform motion-safe:group-hover:translate-x-1" />
                </ButtonLink>
              )}
            </div>
          ))}
        </div>
      </Container>
    </section>
  );
}
