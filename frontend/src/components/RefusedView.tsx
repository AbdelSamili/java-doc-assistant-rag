import { CornerDownRight, SearchX } from 'lucide-react';
import type { AskResponse } from '../api/types';
import { REPHRASING_TIPS, SUGGESTIONS } from '../lib/suggestions';
import { ICON_MD, ICON_SM } from './icons';

interface RefusedViewProps {
  response: AskResponse;
  onAsk: (question: string) => void;
}

/** Question hors des sources : message clair, conseils de reformulation, suggestions. Aucun faux contenu. */
export function RefusedView({ response, onAsk }: RefusedViewProps) {
  return (
    <div className="refused">
      <div className="refused__head">
        <SearchX {...ICON_MD} className="refused__icon" />
        <div>
          <h3>Pas de réponse dans les sources</h3>
          <p className="refused__reason">{response.answer.explanation}</p>
        </div>
      </div>
      <h4>Pour reformuler</h4>
      <ul className="refused__tips">
        {REPHRASING_TIPS.map((tip) => (
          <li key={tip}>{tip}</li>
        ))}
      </ul>
      <h4>Questions couvertes par les sources</h4>
      <ul className="suggestion-list suggestion-list--compact">
        {SUGGESTIONS.slice(0, 3).map((suggestion) => (
          <li key={suggestion.question}>
            <button type="button" className="suggestion" onClick={() => onAsk(suggestion.question)}>
              <CornerDownRight {...ICON_SM} className="suggestion__icon" />
              <span className="suggestion__text">{suggestion.question}</span>
              <span className="suggestion__tag">{suggestion.category}</span>
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}
