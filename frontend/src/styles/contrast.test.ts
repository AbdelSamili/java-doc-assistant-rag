// Contrastes WCAG AA des jetons du design system, dans les deux thèmes (lecture de tokens.css).
import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';

// Chemin relatif au dossier frontend (répertoire de lancement de Vitest).
const css = readFileSync('src/styles/tokens.css', 'utf-8');

function tokens(selector: string): Record<string, string> {
  const start = css.indexOf(selector);
  const block = css.slice(css.indexOf('{', start) + 1, css.indexOf('}', start));
  const values: Record<string, string> = {};
  for (const match of block.matchAll(/--([\w-]+):\s*(#[0-9a-fA-F]{6})\s*;/g)) {
    values[match[1]] = match[2];
  }
  return values;
}

function luminance(hex: string): number {
  const channels = [1, 3, 5].map((index) => Number.parseInt(hex.slice(index, index + 2), 16) / 255);
  const [r, g, b] = channels.map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

function contrast(a: string, b: string): number {
  const [light, dark] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (light + 0.05) / (dark + 0.05);
}

/** [texte, fond, ratio minimal] : 4,5 pour le texte, 3 pour les éléments graphiques (icônes, filets d'état). */
const PAIRS: [string, string, number][] = [
  ['text', 'bg', 4.5],
  ['text', 'bg-subtle', 4.5],
  ['text', 'bg-muted', 4.5],
  ['text', 'accent-subtle', 4.5],
  ['text', 'warning-subtle', 4.5],
  ['text', 'danger-subtle', 4.5],
  ['text-muted', 'bg', 4.5],
  ['text-muted', 'bg-subtle', 4.5],
  ['text-muted', 'bg-muted', 4.5],
  ['accent', 'bg', 4.5],
  ['accent', 'bg-subtle', 4.5],
  ['accent', 'accent-subtle', 4.5],
  ['accent-fg', 'accent', 4.5],
  ['warning', 'warning-subtle', 4.5],
  ['danger', 'danger-subtle', 3],
  ['success', 'bg-subtle', 3],
  ['focus-ring', 'bg', 3],
  ['syn-keyword', 'code-bg', 4.5],
  ['syn-type', 'code-bg', 4.5],
  ['syn-function', 'code-bg', 4.5],
  ['syn-string', 'code-bg', 4.5],
  ['syn-number', 'code-bg', 4.5],
  ['syn-meta', 'code-bg', 4.5],
  ['syn-comment', 'code-bg', 4.5],
  ['code-gutter', 'code-bg', 4.5],
];

describe.each([
  ['clair', ":root,\n[data-theme='light']"],
  ['sombre', "[data-theme='dark']"],
])('thème %s', (_name, selector) => {
  const theme = tokens(selector);

  it.each(PAIRS)('%s sur %s ≥ %d:1', (foreground, background, minimum) => {
    expect(theme[foreground], foreground).toBeDefined();
    expect(theme[background], background).toBeDefined();
    expect(contrast(theme[foreground], theme[background])).toBeGreaterThanOrEqual(minimum);
  });
});
