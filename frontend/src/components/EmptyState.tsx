import { CornerDownRight } from 'lucide-react';
import { SUGGESTIONS } from '../lib/suggestions';
import { ICON_SM } from './icons';

/** Accueil : titre, une phrase, cinq questions d'exemple cliquables. */
export function EmptyState({ onAsk }: { onAsk: (question: string) => void }) {
  return (
    <section className="empty" aria-labelledby="empty-title">
      <h1 id="empty-title" className="empty__title">
        Posez une question sur Java
      </h1>
      <p className="empty__lead">
        Les réponses viennent de livres de référence, du Google Java Style Guide et de dev.java : le concept, la bonne
        pratique, un exemple de code, les erreurs à éviter et les sources citées.
      </p>
      <h2 className="empty__subtitle">Pour commencer</h2>
      <ul className="suggestion-list">
        {SUGGESTIONS.map((suggestion) => (
          <li key={suggestion.question}>
            <button type="button" className="suggestion" onClick={() => onAsk(suggestion.question)}>
              <CornerDownRight {...ICON_SM} className="suggestion__icon" />
              <span className="suggestion__text">{suggestion.question}</span>
              <span className="suggestion__tag">{suggestion.category}</span>
            </button>
          </li>
        ))}
      </ul>
    </section>
  );
}
