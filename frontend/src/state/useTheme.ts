import { useCallback, useEffect, useState } from 'react';

export type ThemeChoice = 'light' | 'dark' | 'system';
export type ResolvedTheme = 'light' | 'dark';

const STORAGE_KEY = 'jda-theme';
const DARK_QUERY = '(prefers-color-scheme: dark)';

function readInitialChoice(): { choice: ThemeChoice; fromUrl: boolean } {
  const param = new URLSearchParams(window.location.search).get('theme');
  if (param === 'light' || param === 'dark') {
    return { choice: param, fromUrl: true }; // ?theme= : captures d'écran, non mémorisé
  }
  const saved = window.localStorage.getItem(STORAGE_KEY);
  return { choice: saved === 'light' || saved === 'dark' ? saved : 'system', fromUrl: false };
}

function systemTheme(): ResolvedTheme {
  return window.matchMedia(DARK_QUERY).matches ? 'dark' : 'light';
}

/** Thème clair, sombre ou celui du système ; posé sur <html data-theme>. */
export function useTheme() {
  const [{ choice, fromUrl }, setState] = useState(readInitialChoice);
  const [system, setSystem] = useState<ResolvedTheme>(systemTheme);

  useEffect(() => {
    const media = window.matchMedia(DARK_QUERY);
    const onChange = () => setSystem(media.matches ? 'dark' : 'light');
    media.addEventListener('change', onChange);
    return () => media.removeEventListener('change', onChange);
  }, []);

  const resolved: ResolvedTheme = choice === 'system' ? system : choice;

  useEffect(() => {
    document.documentElement.dataset.theme = resolved;
  }, [resolved]);

  const setChoice = useCallback((next: ThemeChoice) => {
    setState({ choice: next, fromUrl: false });
    window.localStorage.setItem(STORAGE_KEY, next);
  }, []);

  /** Clair → sombre → système → clair. */
  const cycle = useCallback(() => {
    setChoice(choice === 'light' ? 'dark' : choice === 'dark' ? 'system' : 'light');
  }, [choice, setChoice]);

  return { choice, resolved, fromUrl, setChoice, cycle };
}
