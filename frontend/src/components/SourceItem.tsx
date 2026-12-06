import { ExternalLink } from 'lucide-react';
import { forwardRef } from 'react';
import type { SourceView } from '../api/types';
import { formatLocation, formatPages, formatScore, hostOf, sourceTypeLabel } from '../lib/format';
import { ICON_SM } from './icons';

interface SourceItemProps {
  source: SourceView;
  highlighted: boolean;
}

/** Une source : type, titre, chapitre › section, pages, extrait (livre) ou lien (web), scores. */
export const SourceItem = forwardRef<HTMLLIElement, SourceItemProps>(function SourceItem({ source, highlighted }, ref) {
  const location = formatLocation(source);
  const pages = formatPages(source);
  return (
    <li
      ref={ref}
      id={`source-${source.number}`}
      className={`source ${highlighted ? 'is-highlighted' : ''}`}
      tabIndex={-1}
      aria-current={highlighted ? 'true' : undefined}
      aria-label={`Source ${source.number} : ${source.title}`}
    >
      <div className="source__top">
        <span className="source__num" aria-hidden="true">
          {source.number}
        </span>
        <span className={`source__type type-${source.sourceType}`}>{sourceTypeLabel(source.sourceType)}</span>
        <span className="source__score" title="Similarité cosinus avec la question">
          score {formatScore(source.score)}
        </span>
      </div>
      <p className="source__title">{source.title}</p>
      {location && <p className="source__location">{location}</p>}
      {pages && <p className="source__pages">{pages}</p>}
      {source.excerpt && (
        <blockquote className="source__excerpt">
          <p>« {source.excerpt} »</p>
        </blockquote>
      )}
      {source.url && (
        <a className="source__link" href={source.url} target="_blank" rel="noopener noreferrer">
          {hostOf(source.url)}
          <ExternalLink {...ICON_SM} />
          <span className="visually-hidden"> (nouvel onglet)</span>
        </a>
      )}
      {source.rerankScore !== null && (
        <p className="source__rerank" title="Score du reranker cross-encoder (logit)">
          reranker {formatScore(source.rerankScore)}
        </p>
      )}
    </li>
  );
});
