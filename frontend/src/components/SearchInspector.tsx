import { ChevronRight } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { ApiError, isApiError } from '../api/client';
import { describeError } from '../api/errors';
import { search } from '../api/endpoints';
import type { SearchResponse } from '../api/types';
import { formatDuration, formatLocation, formatScore } from '../lib/format';
import { ICON_SM } from './icons';

interface SearchInspectorProps {
  question: string;
  k: number;
}

type InspectorState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'done'; result: SearchResponse }
  | { status: 'error'; error: ApiError };

/**
 * « Inspecter la recherche » (démo, débogage) : les passages trouvés par /search pour la même question,
 * avec les scores cosinus et reranker. Chargé à la première ouverture, sans appel au LLM.
 */
export function SearchInspector({ question, k }: SearchInspectorProps) {
  const [open, setOpen] = useState(false);
  const [state, setState] = useState<InspectorState>({ status: 'idle' });
  const loaded = useRef(false);

  // Chargé à la première ouverture (le composant est recréé pour chaque question : key = tour).
  // L'effet ne dépend pas de l'état de chargement : sinon son nettoyage annulerait la requête en cours.
  useEffect(() => {
    if (!open || loaded.current) {
      return undefined;
    }
    let active = true;
    const controller = new AbortController();
    setState({ status: 'loading' });
    search(question, k, controller.signal)
      .then((result) => {
        if (active) {
          loaded.current = true;
          setState({ status: 'done', result });
        }
      })
      .catch((error: unknown) => {
        if (!active || (isApiError(error) && error.kind === 'aborted')) {
          return;
        }
        setState({ status: 'error', error: isApiError(error) ? error : new ApiError('http') });
      });
    return () => {
      active = false;
      controller.abort();
    };
  }, [open, question, k]);

  return (
    <details className="inspector" open={open} onToggle={(event) => setOpen(event.currentTarget.open)}>
      <summary className="inspector__summary">
        <ChevronRight {...ICON_SM} className="inspector__chevron" />
        Inspecter la recherche
      </summary>
      <div className="inspector__body">
        <p className="inspector__intro">Passages trouvés par la recherche seule (sans LLM), dans l'ordre de la chaîne.</p>
        {state.status === 'loading' && <p className="inspector__status">Recherche…</p>}
        {state.status === 'error' && <p className="inspector__status tone-danger">{describeError(state.error).message}</p>}
        {state.status === 'done' &&
          (state.result.passages.length === 0 ? (
            <p className="inspector__status">Aucun passage au-dessus du seuil : la question serait refusée.</p>
          ) : (
            <>
              <table className="inspector__table">
                <caption className="visually-hidden">Passages et scores de la recherche</caption>
                <thead>
                  <tr>
                    <th scope="col">Rang</th>
                    <th scope="col">Passage</th>
                    <th scope="col" className="num">
                      Cosinus
                    </th>
                    <th scope="col" className="num">
                      Reranker
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {state.result.passages.map((passage) => (
                    <tr key={passage.number}>
                      <td className="num">{passage.number}</td>
                      <td>
                        <span className="inspector__title">{passage.title}</span>
                        <span className="inspector__location">{formatLocation(passage)}</span>
                      </td>
                      <td className="num">{formatScore(passage.score)}</td>
                      <td className="num">{formatScore(passage.rerankScore)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              <p className="inspector__status">
                k = {state.result.k} · {formatDuration(state.result.searchMs)}
              </p>
            </>
          ))}
      </div>
    </details>
  );
}
