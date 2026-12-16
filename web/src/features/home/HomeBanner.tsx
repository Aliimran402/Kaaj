import { ArrowRight, Building, Pause, Play } from 'lucide-react';
import { useEffect, useRef, useState, type TouchEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import hiringSmall from '../../assets/kaaj-hiring-480.webp';
import hiring from '../../assets/kaaj-hiring-960.webp';
import profileSmall from '../../assets/kaaj-profile-480.webp';
import profile from '../../assets/kaaj-profile-960.webp';
import workersSmall from '../../assets/kaaj-workers-480.webp';
import workers from '../../assets/kaaj-workers-960.webp';
import { SlideArrow } from '../../components/SlideArrow';
import { Container } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { NO_FILTERS, toSearchParams } from '../jobs/filters';
import { JobSearchForm } from '../jobs/JobSearchForm';

const slides = [
  { image: workers, small: workersSmall, title: 'home.hero.title', emphasis: 'home.hero.nearby', subtitle: 'home.hero.subtitle' },
  { image: profile, small: profileSmall, title: 'home.slider.profile.title', emphasis: 'home.slider.profile.emphasis', subtitle: 'home.slider.profile.subtitle' },
  { image: hiring, small: hiringSmall, title: 'home.slider.hiring.title', emphasis: 'home.slider.hiring.emphasis', subtitle: 'home.slider.hiring.subtitle' },
] as const;

const reducedMotion = '(prefers-reduced-motion: reduce)';
const delay = 5000;

export function HomeBanner() {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const banner = useRef<HTMLElement>(null);
  const swipe = useRef<{ x: number; y: number } | null>(null);
  const [active, setActive] = useState(0);
  const [playing, setPlaying] = useState(() => !window.matchMedia?.(reducedMotion).matches);
  const [searchFocused, setSearchFocused] = useState(false);
  const [visible, setVisible] = useState(true);
  const rotating = playing && !searchFocused && visible;
  const number = (n: number) => formatNumber(n, i18n.resolvedLanguage ?? 'bn');

  useEffect(() => {
    const media = window.matchMedia?.(reducedMotion);
    const stop = () => { if (media?.matches) setPlaying(false); };
    let inView = true;
    const update = () => setVisible(inView && !document.hidden);
    const observer = typeof IntersectionObserver === 'undefined' ? null : new IntersectionObserver(([entry]) => {
      inView = entry.isIntersecting;
      update();
    });
    update();
    if (banner.current) observer?.observe(banner.current);
    media?.addEventListener('change', stop);
    document.addEventListener('visibilitychange', update);
    return () => {
      media?.removeEventListener('change', stop);
      document.removeEventListener('visibilitychange', update);
      observer?.disconnect();
    };
  }, []);

  useEffect(() => {
    if (!rotating) return;
    // Give a manually selected slide a full interval before advancing again.
    const timer = window.setTimeout(() => setActive((active + 1) % slides.length), delay);
    return () => window.clearTimeout(timer);
  }, [rotating, active]);

  function select(index: number) {
    setActive((index + slides.length) % slides.length);
  }

  function move(direction: -1 | 1) {
    select(active + direction);
  }

  function beginSwipe(event: TouchEvent) {
    const touch = event.touches[0];
    swipe.current = event.touches.length === 1 && !(event.target as Element).closest('button, input, a')
      ? { x: touch.clientX, y: touch.clientY } : null;
  }

  function endSwipe(event: TouchEvent) {
    const start = swipe.current;
    swipe.current = null;
    if (!start || event.touches.length) return;
    const touch = event.changedTouches[0];
    const dx = touch.clientX - start.x;
    if (Math.abs(dx) >= 48 && Math.abs(dx) > Math.abs(touch.clientY - start.y) * 1.5) {
      select(active + (dx < 0 ? 1 : -1));
    }
  }

  return (
    <section
      ref={banner}
      aria-label={t('home.slider.label')}
      aria-roledescription={t('home.slider.carousel')}
      className="touch-pan-y touch-pinch-zoom overflow-clip border-b border-line bg-brand-soft"
      onTouchStart={beginSwipe}
      onTouchEnd={endSwipe}
      onTouchCancel={() => { swipe.current = null; }}
    >
      <Container className="grid items-end md:grid-cols-[53%_47%]">
        <div className="mx-auto w-full max-w-xl pt-5 text-center md:mx-0 md:self-center md:py-6 md:pr-3 md:text-left lg:py-7 lg:pr-5">
          <div className="grid" aria-live={rotating ? 'off' : 'polite'} aria-atomic="true">
            {slides.map((slide, index) => (
              <div key={slide.title} className="banner-slide" aria-hidden={index !== active} data-next={index === (active + 1) % slides.length}>
                <h1 className="font-display text-2xl leading-[1.16] font-bold tracking-tight min-[22rem]:text-[1.625rem] min-[24rem]:text-[1.8125rem] min-[30rem]:text-4xl md:text-3xl min-[56rem]:text-4xl lg:text-[2.5rem] min-[72rem]:text-[2.875rem]">
                  {t(slide.title)}{' '}
                  <span className="block text-brand">{t(slide.emphasis)}</span>
                </h1>
                <p className="mt-3 max-w-lg text-balance text-muted max-md:mx-auto lg:mt-4 lg:text-lg">{t(slide.subtitle)}</p>
              </div>
            ))}
          </div>

          {/* Keep the query, caret and links mounted when the headline changes. */}
          <div onFocus={() => setSearchFocused(true)} onBlur={() => setSearchFocused(false)}>
            <JobSearchForm onSearch={(q) => void navigate({ pathname: '/jobs', search: toSearchParams({ ...NO_FILTERS, q }).toString() })} />
            <div className="mt-1 flex flex-wrap items-center justify-center gap-x-3 text-sm font-semibold underline-offset-4 md:justify-start lg:gap-x-5">
              <Link to="/jobs" aria-label={t('home.hero.browse')} className="focus-ring inline-flex min-h-touch items-center gap-1.5 rounded text-brand hover:underline">
                <span className="lg:hidden">{t('home.hero.browseShort')}</span>
                <span className="max-lg:hidden">{t('home.hero.browse')}</span>
                <ArrowRight aria-hidden className="size-4 max-[22rem]:hidden" />
              </Link>
              <span aria-hidden className="h-4 w-px bg-line-strong" />
              <Link to="/register?role=EMPLOYER" className="focus-ring inline-flex min-h-touch items-center gap-1.5 rounded text-ink hover:underline">
                <Building aria-hidden className="size-4" />
                <span className="lg:hidden">{t('employerJobs.list.post')}</span>
                <span className="max-lg:hidden">{t('home.hero.hiring')}</span>
              </Link>
            </div>
          </div>

          <div
            role="group"
            aria-label={t('home.slider.label')}
            className="mt-1 flex items-center justify-center md:justify-start lg:mt-3"
          >
            <SlideArrow previous label={t('home.slider.previous')} move={move} />
            {slides.map((slide, index) => (
              <button
                key={slide.title}
                type="button"
                aria-label={t('home.slider.goTo', { number: number(index + 1), total: number(slides.length) })}
                aria-current={index === active ? 'true' : undefined}
                className="focus-ring group grid size-11 place-items-center rounded-full"
                onClick={() => select(index)}
                onKeyDown={(event) => {
                  if (event.key === 'ArrowLeft') move(-1);
                  if (event.key === 'ArrowRight') move(1);
                }}
              >
                <span className={`h-2 rounded-full ${index === active ? 'w-7 bg-brand' : 'w-2 bg-muted/60 group-hover:bg-brand'}`} />
              </button>
            ))}
            <SlideArrow label={t('home.slider.next')} move={move} />
            <button
              type="button"
              className="focus-ring ml-1 grid size-11 place-items-center rounded-full text-brand hover:bg-white"
              aria-label={t(playing ? 'home.slider.pause' : 'home.slider.play')}
              onClick={() => setPlaying(!playing)}
            >
              {playing ? <Pause aria-hidden className="size-4 fill-current" /> : <Play aria-hidden className="size-4 fill-current" />}
            </button>
          </div>
        </div>
        <div aria-hidden className="mx-auto grid w-52 items-end md:w-full xl:w-[107%]">
          {slides.map((slide, index) => (
            <img
              key={slide.image}
              src={slide.small}
              srcSet={`${slide.small} 480w, ${slide.image} 960w`}
              sizes="(max-width: 767px) 208px, (max-width: 1152px) 48vw, 565px"
              fetchPriority={index === 0 ? 'high' : 'low'}
              width="960"
              height="640"
              alt=""
              draggable={false}
              className="banner-slide w-full rounded-[15px] select-none"
              aria-hidden={index !== active}
              data-next={index === (active + 1) % slides.length}
            />
          ))}
        </div>
      </Container>
    </section>
  );
}
