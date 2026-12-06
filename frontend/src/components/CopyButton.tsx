import { Check, Copy } from 'lucide-react';
import { useEffect, useState } from 'react';
import { ICON_SM } from './icons';

interface CopyButtonProps {
  text: string;
  label: string;
  /** Libellé visible (sinon icône seule, avec le libellé pour les lecteurs d'écran). */
  showLabel?: boolean;
  className?: string;
}

async function writeClipboard(text: string): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    return false;
  }
}

/** Copie dans le presse-papiers et annonce « Copié » (aria-live). */
export function CopyButton({ text, label, showLabel = false, className = '' }: CopyButtonProps) {
  const [state, setState] = useState<'idle' | 'copied' | 'failed'>('idle');

  useEffect(() => {
    if (state === 'idle') {
      return undefined;
    }
    const timer = window.setTimeout(() => setState('idle'), 2000);
    return () => window.clearTimeout(timer);
  }, [state]);

  const feedback = state === 'copied' ? 'Copié' : state === 'failed' ? 'Copie impossible' : '';

  return (
    <button
      type="button"
      className={`btn btn--ghost btn--sm ${state === 'copied' ? 'is-success' : ''} ${className}`}
      onClick={async () => setState((await writeClipboard(text)) ? 'copied' : 'failed')}
      aria-label={showLabel ? undefined : label}
      title={showLabel ? undefined : label}
    >
      {state === 'copied' ? <Check {...ICON_SM} /> : <Copy {...ICON_SM} />}
      {showLabel && <span>{feedback || label}</span>}
      <span className="visually-hidden" aria-live="polite">
        {feedback}
      </span>
    </button>
  );
}
