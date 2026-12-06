import { Check, LoaderCircle, Square } from 'lucide-react';
import type { LoadingPhase } from '../state/useConversation';
import { ICON_SM } from './icons';

const STEPS: { phase: LoadingPhase; label: string }[] = [
  { phase: 'searching', label: 'Recherche dans les sources' },
  { phase: 'generating', label: 'Rédaction de la réponse' },
];

interface LoadingViewProps {
  phase: LoadingPhase;
  onCancel: () => void;
}

/** Étapes (recherche puis génération), squelette à la place de la réponse, bouton Annuler. */
export function LoadingView({ phase, onCancel }: LoadingViewProps) {
  const current = STEPS.findIndex((step) => step.phase === phase);
  return (
    <div className="loading">
      <div className="loading__bar">
        <ol className="steps" aria-label="Progression">
          {STEPS.map((step, index) => {
            const state = index < current ? 'done' : index === current ? 'current' : 'todo';
            return (
              <li key={step.phase} className={`steps__item is-${state}`} aria-current={state === 'current' ? 'step' : undefined}>
                {state === 'done' ? <Check {...ICON_SM} /> : state === 'current' ? <LoaderCircle {...ICON_SM} className="spin" /> : <span className="steps__dot" aria-hidden="true" />}
                {step.label}
              </li>
            );
          })}
        </ol>
        <button type="button" className="btn btn--ghost btn--sm" onClick={onCancel}>
          <Square {...ICON_SM} />
          Annuler
        </button>
      </div>
      <p className="visually-hidden" aria-live="polite">
        {STEPS[current]?.label}…
      </p>
      <div className="skeleton" aria-hidden="true">
        <span className="skeleton__heading" />
        <span className="skeleton__line" />
        <span className="skeleton__line" />
        <span className="skeleton__line skeleton__line--short" />
        <span className="skeleton__heading" />
        <span className="skeleton__line" />
        <span className="skeleton__line skeleton__line--short" />
        <span className="skeleton__block" />
      </div>
    </div>
  );
}
