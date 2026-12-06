/** Découpage du texte des réponses : références [n], code en ligne, paragraphes. Aucun HTML injecté. */

export type InlineToken =
  | { kind: 'text'; value: string }
  | { kind: 'ref'; number: number }
  | { kind: 'code'; value: string };

const INLINE_PATTERN = /\[(\d{1,2})\]|`([^`\n]+)`/g;

/** Coupe une ligne en morceaux de texte, références [n] et `code`. */
export function tokenizeInline(text: string): InlineToken[] {
  const tokens: InlineToken[] = [];
  let last = 0;
  for (const match of text.matchAll(INLINE_PATTERN)) {
    const index = match.index ?? 0;
    if (index > last) {
      tokens.push({ kind: 'text', value: text.slice(last, index) });
    }
    if (match[1] !== undefined) {
      tokens.push({ kind: 'ref', number: Number(match[1]) });
    } else {
      tokens.push({ kind: 'code', value: match[2] });
    }
    last = index + match[0].length;
  }
  if (last < text.length) {
    tokens.push({ kind: 'text', value: text.slice(last) });
  }
  return tokens;
}

/** Paragraphes séparés par une ligne vide. */
export function paragraphs(text: string): string[] {
  return text
    .split(/\n\s*\n/)
    .map((paragraph) => paragraph.trim())
    .filter((paragraph) => paragraph.length > 0);
}

/** Retire une clôture Markdown (```java ... ```) si le modèle en a mis une autour du code. */
export function stripCodeFence(code: string): string {
  const trimmed = code.replace(/^\s*\n/, '').replace(/\s+$/, '');
  const fenced = /^```[\w-]*\n([\s\S]*?)\n?```$/.exec(trimmed);
  return fenced ? fenced[1] : trimmed;
}

/** Numéros de références présents dans un texte, dans l'ordre d'apparition, sans doublon. */
export function referencedNumbers(text: string): number[] {
  const numbers: number[] = [];
  for (const token of tokenizeInline(text)) {
    if (token.kind === 'ref' && !numbers.includes(token.number)) {
      numbers.push(token.number);
    }
  }
  return numbers;
}
