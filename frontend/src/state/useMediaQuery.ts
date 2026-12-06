import { useEffect, useState } from 'react';

/** Points de rupture du design system. */
export const BREAKPOINTS = {
  /** Sources dans la mise en page (sinon panneau en bas d'écran). */
  tablet: '(min-width: 768px)',
  /** Historique dans la mise en page (sinon tiroir). */
  wide: '(min-width: 1280px)',
} as const;

export function useMediaQuery(query: string): boolean {
  const [matches, setMatches] = useState(() => window.matchMedia(query).matches);
  useEffect(() => {
    const media = window.matchMedia(query);
    const onChange = () => setMatches(media.matches);
    onChange();
    media.addEventListener('change', onChange);
    return () => media.removeEventListener('change', onChange);
  }, [query]);
  return matches;
}
