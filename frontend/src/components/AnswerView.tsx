import { AlertTriangle, BookOpen, ExternalLink, FileText } from 'lucide-react';
import type { AskResponse, SourceView } from '../api/types';
import { formatLocation, formatPages, sourceTypeLabel } from '../lib/format';
import { answerToMarkdown } from '../lib/markdown';
import { stripCodeFence } from '../lib/text';
import { AnswerMeta } from './AnswerMeta';
import { CodeBlock } from './CodeBlock';
import { CopyButton } from './CopyButton';
import { ICON_SM } from './icons';
import { PartialBanner } from './PartialBanner';
import { RichText } from './RichText';

interface AnswerViewProps {
  turnId: string;
  response: AskResponse;
  activeNumber: number | null;
  onReference: (number: number) => void;
  /** Mobile : ouvre le panneau des sources. */
  onShowSources?: () => void;
}

function SourceLine({ source, active, onSelect }: { source: SourceView; active: boolean; onSelect: () => void }) {
  const details = [formatLocation(source), formatPages(source)].filter(Boolean).join(' · ');
  return (
    <li>
      <button type="button" className={`source-line ${active ? 'is-active' : ''}`} onClick={onSelect} aria-pressed={active}>
        <span className="source-line__num" aria-hidden="true">
          {source.number}
        </span>
        <span className="source-line__body">
          <span className="source-line__title">
            {source.sourceType === 'book' ? <BookOpen {...ICON_SM} /> : <FileText {...ICON_SM} />}
            {source.title}
            <span className="visually-hidden">, {sourceTypeLabel(source.sourceType)}</span>
          </span>
          {details && <span className="source-line__details">{details}</span>}
        </span>
        {source.url && <ExternalLink {...ICON_SM} className="source-line__ext" />}
      </button>
    </li>
  );
}

/** Réponse ANSWERED ou PARTIAL en cinq blocs titrés : explication, bonne pratique, code, erreurs, sources. */
export function AnswerView({ turnId, response, activeNumber, onReference, onShowSources }: AnswerViewProps) {
  const { answer, sources } = response;
  const code = stripCodeFence(answer.codeExample);
  const headingId = (part: string) => `${turnId}-${part}`;

  return (
    <div className="answer">
      {response.status === 'PARTIAL' && <PartialBanner caveats={answer.caveats} />}

      <section className="answer__block" aria-labelledby={headingId('explanation')}>
        <h3 id={headingId('explanation')}>Explication</h3>
        <RichText text={answer.explanation} sources={sources} onReference={onReference} activeNumber={activeNumber} />
      </section>

      <section className="answer__block" aria-labelledby={headingId('practice')}>
        <h3 id={headingId('practice')}>Bonne pratique</h3>
        {answer.bestPractice.trim() ? (
          <div className="answer__practice">
            <RichText text={answer.bestPractice} sources={sources} onReference={onReference} activeNumber={activeNumber} />
          </div>
        ) : (
          <p className="answer__empty">Aucune recommandation explicite dans les passages retrouvés.</p>
        )}
        {response.bestPracticeMissing && (
          <p className="answer__note">
            <AlertTriangle {...ICON_SM} />
            Un passage fourni contient une recommandation que le modèle n'a pas reprise : consultez les sources.
          </p>
        )}
      </section>

      <section className="answer__block" aria-labelledby={headingId('code')}>
        <h3 id={headingId('code')}>Exemple de code</h3>
        {code ? <CodeBlock code={code} /> : <p className="answer__empty">Pas d'exemple de code pour cette question.</p>}
      </section>

      <section className="answer__block" aria-labelledby={headingId('pitfalls')}>
        <h3 id={headingId('pitfalls')}>Erreurs à éviter</h3>
        {answer.pitfalls.length > 0 ? (
          <ul className="answer__list">
            {answer.pitfalls.map((pitfall, index) => (
              <li key={index}>
                <RichText text={pitfall} sources={sources} onReference={onReference} activeNumber={activeNumber} inline />
              </li>
            ))}
          </ul>
        ) : (
          <p className="answer__empty">Les sources ne signalent pas d'erreur particulière.</p>
        )}
        {response.status === 'ANSWERED' && answer.caveats.length > 0 && (
          <div className="answer__caveats">
            <h4>Remarques</h4>
            <ul className="answer__list">
              {answer.caveats.map((caveat, index) => (
                <li key={index}>
                  <RichText text={caveat} sources={sources} onReference={onReference} activeNumber={activeNumber} inline />
                </li>
              ))}
            </ul>
          </div>
        )}
      </section>

      <section className="answer__block" aria-labelledby={headingId('sources')}>
        <div className="answer__heading-row">
          <h3 id={headingId('sources')}>Sources</h3>
          {onShowSources && sources.length > 0 && (
            <button type="button" className="btn btn--ghost btn--sm answer__show-sources" onClick={onShowSources}>
              Détail des sources ({sources.length})
            </button>
          )}
        </div>
        {sources.length > 0 ? (
          <ol className="source-lines">
            {sources.map((source) => (
              <SourceLine
                key={source.number}
                source={source}
                active={activeNumber === source.number}
                onSelect={() => onReference(source.number)}
              />
            ))}
          </ol>
        ) : (
          <p className="answer__empty">Aucune source citée.</p>
        )}
        {response.removedCitations > 0 && (
          <p className="answer__note">
            <AlertTriangle {...ICON_SM} />
            {response.removedCitations === 1
              ? '1 référence invalide a été retirée de la réponse.'
              : `${response.removedCitations} références invalides ont été retirées de la réponse.`}
          </p>
        )}
      </section>

      <footer className="answer__footer">
        <AnswerMeta response={response} />
        <CopyButton text={answerToMarkdown(response)} label="Copier en Markdown" showLabel />
      </footer>
    </div>
  );
}
