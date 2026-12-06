import { CircleSlash } from 'lucide-react';
import { forwardRef } from 'react';
import { formatClock } from '../lib/format';
import type { Turn } from '../state/useConversation';
import { AnswerView } from './AnswerView';
import { ErrorView } from './ErrorView';
import { ICON_SM } from './icons';
import { LoadingView } from './LoadingView';
import { RefusedView } from './RefusedView';

interface TurnViewProps {
  turn: Turn;
  active: boolean;
  activeNumber: number | null;
  onReference: (number: number) => void;
  onAsk: (question: string) => void;
  onRetry: () => void;
  onCancel: () => void;
  onShowSources?: () => void;
}

/** Une question et sa réponse (ou son chargement, son erreur, son annulation). */
export const TurnView = forwardRef<HTMLElement, TurnViewProps>(function TurnView(
  { turn, active, activeNumber, onReference, onAsk, onRetry, onCancel, onShowSources },
  ref,
) {
  const titleId = `${turn.id}-question`;
  return (
    <article ref={ref} className={`turn ${active ? 'is-active' : ''}`} aria-labelledby={titleId} tabIndex={-1}>
      <header className="turn__head">
        <h2 id={titleId} className="turn__question">
          {turn.question}
        </h2>
        <time className="turn__time" dateTime={new Date(turn.askedAt).toISOString()}>
          {formatClock(turn.askedAt)}
        </time>
      </header>
      <div aria-live="polite" aria-busy={turn.status === 'loading'}>
        {turn.status === 'loading' && <LoadingView phase={turn.phase} onCancel={onCancel} />}
        {turn.status === 'error' && <ErrorView error={turn.error} onRetry={onRetry} />}
        {turn.status === 'cancelled' && (
          <p className="turn__cancelled">
            <CircleSlash {...ICON_SM} />
            Question annulée.
            <button type="button" className="btn btn--link" onClick={onRetry}>
              La reposer
            </button>
          </p>
        )}
        {turn.status === 'done' &&
          (turn.response.status === 'REFUSED' ? (
            <RefusedView response={turn.response} onAsk={onAsk} />
          ) : (
            <AnswerView
              turnId={turn.id}
              response={turn.response}
              activeNumber={activeNumber}
              onReference={onReference}
              onShowSources={onShowSources}
            />
          ))}
      </div>
    </article>
  );
});
