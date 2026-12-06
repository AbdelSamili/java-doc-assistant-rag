import { useEffect, useState } from 'react';

/** Secondes restantes jusqu'à zéro, décomptées chaque seconde (Retry-After d'un 429). */
export function useCountdown(seconds: number | undefined): number {
  const [deadline] = useState(() => Date.now() + (seconds ?? 0) * 1000);
  const [remaining, setRemaining] = useState(seconds ?? 0);

  useEffect(() => {
    if (!seconds) {
      return undefined;
    }
    const timer = window.setInterval(() => {
      const left = Math.max(0, Math.ceil((deadline - Date.now()) / 1000));
      setRemaining(left);
      if (left === 0) {
        window.clearInterval(timer);
      }
    }, 1000);
    return () => window.clearInterval(timer);
  }, [deadline, seconds]);

  return remaining;
}
