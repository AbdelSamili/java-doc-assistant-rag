import { Fragment } from 'react';
import type { SourceView } from '../api/types';
import { paragraphs, tokenizeInline } from '../lib/text';

interface RichTextProps {
  text: string;
  sources: SourceView[];
  onReference: (number: number) => void;
  activeNumber?: number | null;
  /** Une seule ligne (élément de liste) : pas de paragraphes. */
  inline?: boolean;
}

/** Texte de réponse : références [n] cliquables vers les sources, `code` en ligne. Jamais de HTML injecté. */
export function RichText({ text, sources, onReference, activeNumber, inline = false }: RichTextProps) {
  const renderLine = (line: string) =>
    tokenizeInline(line).map((token, index) => {
      if (token.kind === 'code') {
        return <code key={index}>{token.value}</code>;
      }
      if (token.kind === 'text') {
        return <Fragment key={index}>{token.value}</Fragment>;
      }
      const source = sources.find((candidate) => candidate.number === token.number);
      if (!source) {
        return <Fragment key={index}>[{token.number}]</Fragment>;
      }
      const active = activeNumber === token.number;
      return (
        <button
          key={index}
          type="button"
          className={`ref ${active ? 'is-active' : ''}`}
          onClick={() => onReference(token.number)}
          aria-label={`Source ${token.number} : ${source.title}`}
          aria-pressed={active}
          title={source.citation}
        >
          {token.number}
        </button>
      );
    });

  if (inline) {
    return <>{renderLine(text)}</>;
  }
  return (
    <>
      {paragraphs(text).map((paragraph, index) => (
        <p key={index}>{renderLine(paragraph)}</p>
      ))}
    </>
  );
}
