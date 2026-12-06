import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach, vi } from 'vitest';

// jsdom n'implémente ni matchMedia ni scrollIntoView : grand écran, mouvement réduit.
function matchMedia(query: string): MediaQueryList {
  const matches = /min-width: (768|1280)px|prefers-reduced-motion: reduce/.test(query);
  return {
    matches,
    media: query,
    onchange: null,
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
    addListener: () => undefined,
    removeListener: () => undefined,
    dispatchEvent: () => false,
  } as MediaQueryList;
}

Object.defineProperty(window, 'matchMedia', { writable: true, configurable: true, value: vi.fn(matchMedia) });
Element.prototype.scrollIntoView = vi.fn();

afterEach(() => {
  cleanup();
  window.localStorage.clear();
  window.history.replaceState(null, '', '/');
});
