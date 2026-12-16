import { useLayoutEffect, useRef, useState } from 'react';
import { useLocation, useNavigationType } from 'react-router';
import { homeSections, type HomeSection } from './navLinks';

/** The header can take one or two rows depending on language, screen width and account. */
export function useHomeNavigation() {
  const { pathname, hash, key } = useLocation();
  const sectionJump = useNavigationType() === 'PUSH' ? homeSections.find((id) => hash === '#' + id) : undefined;
  const header = useRef<HTMLElement>(null);
  const [section, setSection] = useState<HomeSection>('main');
  const lastIndicator = useRef<HTMLElement | null>(null);

  // Each label sizes its own underline. Start at the previous line's live position,
  // even if a second section becomes active before the first move finishes.
  useLayoutEffect(() => {
    const next = header.current?.querySelector<HTMLElement>('.section-nav [aria-current] .nav-indicator') ?? null;
    const previous = lastIndicator.current;
    if (previous === next) return;
    lastIndicator.current = next;
    if (!previous || !next?.animate || window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return;

    const from = previous.getBoundingClientRect();
    previous.getAnimations().forEach((animation) => animation.cancel());
    const to = next.getBoundingClientRect();
    if (!from.width || !to.width) return;
    next.animate([
      { transform: `translate(${from.left - to.left}px, ${from.top - to.top}px) scaleX(${from.width / to.width})` },
      { transform: 'none' },
    ], { duration: 280, easing: 'cubic-bezier(0.2, 0.8, 0.2, 1)' });
  });

  useLayoutEffect(() => {
    const bar = header.current;
    if (pathname !== '/' || !bar) return;
    const root = document.documentElement;
    // ScrollRestoration reads the document's scroll behavior when it follows a hash.
    // Leave deep links and browser history restoration instant.
    if (sectionJump) root.classList.add('motion-safe:scroll-smooth');
    let destination = sectionJump;
    let settleTimer: number | undefined;

    function update() {
      if (!bar?.offsetHeight) return;
      bar.toggleAttribute('data-scrolled', window.scrollY > 8);
      // A long jump can cross several links. Keep the chosen one highlighted
      // until scrolling settles, including when the user interrupts the jump.
      if (destination) {
        setSection(destination);
        window.clearTimeout(settleTimer);
        settleTimer = window.setTimeout(() => {
          destination = undefined;
          update();
        }, 150);
        return;
      }
      const boundary = bar.offsetHeight + Math.min(110, window.innerHeight * 0.2);
      const atEnd = window.scrollY + window.innerHeight >= root.scrollHeight - 2;
      let current: HomeSection = 'main';
      for (const id of homeSections) {
        const target = document.getElementById(id);
        if (!target) continue;
        const top = target.getBoundingClientRect().top;
        // On tall screens the last two links can land at the same scroll position.
        if (atEnd && hash === '#' + id && top >= bar.offsetHeight && top < window.innerHeight) {
          current = id;
          break;
        }
        if (top <= boundary || atEnd) current = id;
      }
      setSection(current);
    }

    function measure() {
      root.style.setProperty('--home-header-height', `${bar?.offsetHeight ?? 0}px`);
      update();
    }
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(measure);
    observer?.observe(bar);
    const main = document.getElementById('main');
    if (main) observer?.observe(main);
    measure();
    window.addEventListener('scroll', update, { passive: true });
    window.addEventListener('resize', measure);
    return () => {
      window.clearTimeout(settleTimer);
      observer?.disconnect();
      window.removeEventListener('scroll', update);
      window.removeEventListener('resize', measure);
      bar.removeAttribute('data-scrolled');
      if (sectionJump) root.classList.remove('motion-safe:scroll-smooth');
      root.style.removeProperty('--home-header-height');
    };
  }, [pathname, hash, key, sectionJump]);

  return { header, active: pathname === '/' ? section : undefined };
}
