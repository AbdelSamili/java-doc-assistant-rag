import { Plus } from 'lucide-react';
import type { Turn } from '../state/useConversation';
import { ICON_SM } from './icons';

interface HistoryPanelProps {
  turns: Turn[];
  activeTurnId: string | null;
  onSelect: (id: string) => void;
  onNewQuestion: () => void;
}

function statusLabel(turn: Turn): { text: string; tone: string } {
  switch (turn.status) {
    case 'loading':
      return { text: 'En cours', tone: 'pending' };
    case 'error':
      return { text: 'Erreur', tone: 'danger' };
    case 'cancelled':
      return { text: 'Annulée', tone: 'muted' };
    case 'done':
      return turn.response.status === 'ANSWERED'
        ? { text: 'Répondue', tone: 'success' }
        : turn.response.status === 'PARTIAL'
          ? { text: 'Partielle', tone: 'warning' }
          : { text: 'Hors sources', tone: 'muted' };
  }
}

/** Questions de la session, la plus récente en haut. */
export function HistoryPanel({ turns, activeTurnId, onSelect, onNewQuestion }: HistoryPanelProps) {
  return (
    <nav className="history" aria-label="Historique de la session">
      <div className="panel-head">
        <h2 className="panel-head__title">Historique</h2>
      </div>
      {turns.length === 0 ? (
        <p className="history__empty">Aucune question pour l'instant</p>
      ) : (
        <>
          <button type="button" className="btn btn--secondary btn--block" onClick={onNewQuestion}>
            <Plus {...ICON_SM} />
            Nouvelle question
          </button>
          <ol className="history__list">
            {[...turns].reverse().map((turn) => {
              const status = statusLabel(turn);
              const active = turn.id === activeTurnId;
              return (
                <li key={turn.id}>
                  <button
                    type="button"
                    className={`history__item ${active ? 'is-active' : ''}`}
                    onClick={() => onSelect(turn.id)}
                    aria-current={active ? 'true' : undefined}
                  >
                    <span className="history__question">{turn.question}</span>
                    <span className={`history__status tone-${status.tone}`}>{status.text}</span>
                  </button>
                </li>
              );
            })}
          </ol>
        </>
      )}
    </nav>
  );
}
