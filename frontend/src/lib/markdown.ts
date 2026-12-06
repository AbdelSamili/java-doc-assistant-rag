import type { AskResponse } from '../api/types';
import { formatLocation, formatPages, sourceTypeLabel } from './format';
import { stripCodeFence } from './text';

/** Réponse complète en Markdown, pour la copier dans une note ou un ticket. */
export function answerToMarkdown(response: AskResponse): string {
  const { answer } = response;
  const lines: string[] = [`# ${response.question}`, ''];
  if (response.status === 'PARTIAL') {
    lines.push('> Réponse partielle : les sources ne couvrent qu’une partie de la question.', '');
  }
  lines.push('## Explication', '', answer.explanation.trim(), '');
  if (answer.bestPractice.trim()) {
    lines.push('## Bonne pratique', '', answer.bestPractice.trim(), '');
  }
  const code = stripCodeFence(answer.codeExample);
  if (code) {
    lines.push('## Exemple de code', '', '```java', code, '```', '');
  }
  if (answer.pitfalls.length > 0) {
    lines.push('## Erreurs à éviter', '', ...answer.pitfalls.map((pitfall) => `- ${pitfall}`), '');
  }
  if (answer.caveats.length > 0) {
    lines.push('## Remarques', '', ...answer.caveats.map((caveat) => `- ${caveat}`), '');
  }
  if (response.sources.length > 0) {
    lines.push('## Sources', '');
    for (const source of response.sources) {
      const details = [sourceTypeLabel(source.sourceType), formatLocation(source), formatPages(source)]
        .filter(Boolean)
        .join(', ');
      const title = source.url ? `[${source.title}](${source.url})` : source.title;
      lines.push(`${source.number}. ${title} (${details})`);
    }
    lines.push('');
  }
  return lines.join('\n').replace(/\n{3,}/g, '\n\n').trimEnd() + '\n';
}
