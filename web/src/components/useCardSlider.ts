import { useLayoutEffect, useRef, useState } from 'react';

/** Use the browser's snap positions for the buttons, keyboard and touch scrolling alike. */
export function useCardSlider(count: number, resetKey?: string | null) {
  const track = useRef<HTMLUListElement>(null);
  const [range, setRange] = useState({ first: 0, end: 0 });

  useLayoutEffect(() => {
    const list = track.current;
    if (!list || !count) return;
    list.scrollTo?.({ left: 0, behavior: 'instant' });
    function measure() {
      if (!list?.clientWidth) return;
      const step = cardStep(list);
      const first = Math.round(list.scrollLeft / step);
      const end = Math.min(first + Math.round(list.clientWidth / step), count);
      setRange((previous) => previous.first === first && previous.end === end ? previous : { first, end });
    }
    measure();
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(measure);
    observer?.observe(list);
    list.addEventListener('scroll', measure);
    return () => {
      observer?.disconnect();
      list.removeEventListener('scroll', measure);
    };
  }, [count, resetKey]);

  function move(direction: -1 | 1) {
    const list = track.current;
    if (!list) return;
    list.scrollBy({ left: direction * cardStep(list) });
  }

  return {
    track,
    move,
    ...range,
    canScroll: range.end > 0 && range.end - range.first < count,
  };
}

function cardStep(list: HTMLUListElement) {
  const [first, second] = list.children;
  return second ? second.getBoundingClientRect().left - first.getBoundingClientRect().left : list.clientWidth;
}
