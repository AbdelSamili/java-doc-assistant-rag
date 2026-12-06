import hljs from 'highlight.js/lib/core';
import java from 'highlight.js/lib/languages/java';
import { useMemo } from 'react';
import { stripCodeFence } from '../lib/text';
import { CopyButton } from './CopyButton';

hljs.registerLanguage('java', java);

interface CodeBlockProps {
  code: string;
  language?: string;
}

/**
 * Bloc de code Java : coloration (highlight.js, thème par jetons CSS), numéros de ligne dans une gouttière
 * ignorée par les lecteurs d'écran, bouton Copier. highlight.js échappe le texte : le HTML produit est sûr.
 */
export function CodeBlock({ code, language = 'java' }: CodeBlockProps) {
  const source = useMemo(() => stripCodeFence(code), [code]);
  const html = useMemo(() => hljs.highlight(source, { language, ignoreIllegals: true }).value, [source, language]);
  const lineCount = source.split('\n').length;

  return (
    <figure className="code">
      <figcaption className="code__bar">
        <span className="code__lang">{language === 'java' ? 'Java' : language}</span>
        <CopyButton text={source} label="Copier le code" showLabel />
      </figcaption>
      <div className="code__body">
        <pre className="code__gutter" aria-hidden="true">
          {Array.from({ length: lineCount }, (_, index) => index + 1).join('\n')}
        </pre>
        <pre className="code__pre" tabIndex={0} aria-label={`Exemple de code ${language}, ${lineCount} lignes`}>
          <code className={`hljs language-${language}`} dangerouslySetInnerHTML={{ __html: html }} />
        </pre>
      </div>
    </figure>
  );
}
