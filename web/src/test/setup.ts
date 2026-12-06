import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterEach, beforeEach } from 'vitest';
import i18n from '../i18n';

// findBy… and waitFor wait up to 3 s (1 s by default): pages load lazily, and every test file runs at once.
configure({ asyncUtilTimeout: 3_000 });

// jsdom has no scrolling; React Router's ScrollRestoration calls these.
window.scrollTo = () => {};
Element.prototype.scrollIntoView = () => {};

beforeEach(async () => {
  await i18n.changeLanguage('en'); // tests read the English texts
});

afterEach(() => {
  cleanup();
  localStorage.clear();
  sessionStorage.clear();
  for (const cookie of document.cookie.split(';')) {
    const name = cookie.split('=')[0].trim();
    if (name) document.cookie = `${name}=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/`;
  }
});
