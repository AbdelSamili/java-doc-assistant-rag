import { X } from 'lucide-react';
import { useEffect, useRef } from 'react';
import type { Highlight, Turn } from '../state/useConversation';
import { ICON_MD } from './icons';
import { SearchInspector } from './SearchInspector';
import { SourceItem } from './SourceItem';

interface SourcesPanelProps {
  turn: Turn | null;
  highlight: Highlight | null;
  /** Mobile : bouton de fermeture du panneau. */
  onClose?: () => void;
}

/** Sources citées par la réponse active ; la source d'une référence cliquée est mise en évidence. */
export function SourcesPanel({ turn, highlight, onClose }: SourcesPanelProps) {
  const itemRefs = useRef(new Map<number, HTMLLIElement>());
  const sources = turn?.status === 'done' ? turn.response.sources : [];
  const highlightedNumber = highlight && turn && highlight.turnId === turn.id ? highlight.number : null;

  useEffect(() => {
    if (highlightedNumber === null) {
      return;
    }
    const element = itemRefs.current.get(highlightedNumber);
    if (element) {
      const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
      element.scrollIntoView?.({ block: 'nearest', behavior: reduced ? 'auto' : 'smooth' });
      element.focus({ preventScroll: true });
    }
  }, [highlightedNumber, highlight?.nonce]);

  return (
    <div className="sources-panel">
      <div className="panel-head">
        <h2 className="panel-head__title" id="sources-title">
          Sources{sources.length > 0 ? ` (${sources.length})` : ''}
        </h2>
        {onClose && (
          <button type="button" className="btn btn--ghost btn--icon" onClick={onClose} aria-label="Fermer les sources">
            <X {...ICON_MD} />
          </button>
        )}
      </div>
      {!turn && <p className="panel-empty">Les sources de la réponse s'afficheront ici.</p>}
      {turn?.status === 'loading' && <p className="panel-empty">Recherche des passages…</p>}
      {turn?.status === 'done' && turn.response.status === 'REFUSED' && (
        <p className="panel-empty">Aucun passage assez proche de la question : rien à citer.</p>
      )}
      {(turn?.status === 'error' || turn?.status === 'cancelled') && <p className="panel-empty">Pas de sources pour cette question.</p>}
      {sources.length > 0 && (
        <ol className="sources-list" aria-labelledby="sources-title">
          {sources.map((source) => (
            <SourceItem
              key={source.number}
              ref={(element) => {
                if (element) {
                  itemRefs.current.set(source.number, element);
                } else {
                  itemRefs.current.delete(source.number);
                }
              }}
              source={source}
              highlighted={highlightedNumber === source.number}
            />
          ))}
        </ol>
      )}
      {turn && <SearchInspector key={turn.id} question={turn.question} k={turn.k} />}
    </div>
  );
}
