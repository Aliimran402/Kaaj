import { useLayoutEffect, useRef } from 'react';
import { useLocation } from 'react-router';
import { Logo } from './Logo';

// Keep the short opening beat. Give the trip to the navbar more time on login and home.
const signupTiming = { duration: 780, grow: 0.25, depart: 0.38, fadeDuration: 740, fadeAt: 0.66 };
const entryTiming = { duration: 1100, grow: 0.18, depart: 0.27, fadeDuration: 1040, fadeAt: 0.59 };

/** Start with the actual navbar logo so it lands in the same place in both languages. */
export function IntroLogo({ loading }: { loading: boolean }) {
  const { pathname, hash } = useLocation();
  const home = pathname === '/';
  const signup = /^\/register\/?$/i.test(pathname);
  // An in-page section link should go straight to that section.
  const skip = useRef(home && !!hash && hash !== '#main');
  const start = useRef<(() => void) | null>(null);
  const logo = useRef<HTMLAnchorElement>(null);
  const cover = useRef<HTMLDivElement>(null);

  useLayoutEffect(() => {
    const link = logo.current;
    const background = cover.current;
    if (skip.current || !link?.animate || !background) return;
    const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)');
    if (reduced?.matches) return;

    // The home header is sticky. Other headers can still be scrolled offscreen
    // until the router restores the document position.
    const box = link.getBoundingClientRect();
    const x = (document.documentElement.clientWidth - box.width) / 2 - box.left;
    const y = (window.innerHeight - box.height) / 2 - box.top - (home ? 0 : window.scrollY);
    const center = `translate(${x}px, ${y}px)`;
    const timing = signup ? signupTiming : entryTiming;
    link.style.zIndex = '51';
    link.style.pointerEvents = 'none';
    background.style.visibility = 'visible';
    const move = link.animate([
      { transform: `${center} scale(1.65)`, easing: 'ease-out' },
      { transform: `${center} scale(1.9)`, offset: timing.grow },
      { transform: `${center} scale(1.9)`, offset: timing.depart, easing: 'cubic-bezier(0.46, 0, 0.12, 1)' },
      { transform: 'translate(0, 0) scale(1)' },
    ], timing.duration);
    const reveal = background.animate([
      { opacity: 1 },
      { opacity: 1, offset: timing.fadeAt, easing: 'ease-in-out' },
      { opacity: 0 },
    ], { duration: timing.fadeDuration, fill: 'forwards' });

    if (!signup) {
      move.pause();
      reveal.pause();
      start.current = () => {
        start.current = null;
        move.play();
        reveal.play();
      };
    }

    const listeners = new AbortController();
    const stop = () => {
      start.current = null;
      listeners.abort();
      background.style.visibility = 'hidden';
      link.style.zIndex = '';
      link.style.pointerEvents = '';
      move.cancel();
      reveal.cancel();
    };
    const options = { signal: listeners.signal };
    // Consume the dismissing tap before the browser synthesizes a click on
    // whichever form control was underneath the logo.
    background.addEventListener('touchstart', (event) => {
      event.preventDefault();
      stop();
    }, { ...options, passive: false });
    background.addEventListener('click', stop, options);
    window.addEventListener('keydown', stop, options);
    window.addEventListener('wheel', stop, { ...options, passive: true });
    reduced?.addEventListener?.('change', stop, options);
    move.onfinish = stop;
    return stop;
  }, [home, signup]);

  useLayoutEffect(() => {
    if (!start.current) return;
    // On a fresh load, paint the page behind the logo before starting its
    // clock. A slow session check should still reveal the loading indicator.
    if (loading) {
      const fallback = window.setTimeout(() => start.current?.(), 900);
      return () => window.clearTimeout(fallback);
    }
    let frame = requestAnimationFrame(() => {
      frame = requestAnimationFrame(() => start.current?.());
    });
    return () => cancelAnimationFrame(frame);
  }, [loading]);

  return (
    <>
      <div ref={cover} aria-hidden="true" style={{ visibility: 'hidden' }} className="fixed inset-0 z-50 bg-page" />
      <Logo ref={logo} />
    </>
  );
}
