import { describe, expect, it } from 'vitest';
import { answered, partial } from '../test/fixtures';
import { formatDuration, formatLocation, formatPages, formatScore, hostOf, sourceTypeLabel } from './format';
import { answerToMarkdown } from './markdown';
import { paragraphs, referencedNumbers, stripCodeFence, tokenizeInline } from './text';

describe('text', () => {
  it('splits references, inline code and text', () => {
    expect(tokenizeInline('Use `build()` [1][3].')).toEqual([
      { kind: 'text', value: 'Use ' },
      { kind: 'code', value: 'build()' },
      { kind: 'text', value: ' ' },
      { kind: 'ref', number: 1 },
      { kind: 'ref', number: 3 },
      { kind: 'text', value: '.' },
    ]);
  });

  it('leaves array indexes in code untouched', () => {
    expect(tokenizeInline('`args[0]` is first')).toEqual([
      { kind: 'code', value: 'args[0]' },
      { kind: 'text', value: ' is first' },
    ]);
  });

  it('cuts paragraphs on blank lines', () => {
    expect(paragraphs('One.\n\n  Two\nlines.\n\n\n')).toEqual(['One.', 'Two\nlines.']);
  });

  it('removes a Markdown fence around the code', () => {
    expect(stripCodeFence('```java\nrecord A() {}\n```')).toBe('record A() {}');
    expect(stripCodeFence('record A() {}\n')).toBe('record A() {}');
  });

  it('lists the referenced numbers once', () => {
    expect(referencedNumbers('a [2] b [1] c [2]')).toEqual([2, 1]);
  });
});

describe('format', () => {
  it('formats in French', () => {
    expect(formatScore(0.7134)).toBe('0,71');
    expect(formatScore(null)).toBe('—');
    expect(formatDuration(840)).toBe('840 ms');
    expect(formatDuration(2100)).toBe('2,1 s');
  });

  it('labels the source types', () => {
    expect(sourceTypeLabel('book')).toBe('Livre');
    expect(sourceTypeLabel('official-doc')).toBe('Documentation officielle');
    expect(sourceTypeLabel('style-guide')).toBe('Guide de style');
  });

  it('formats pages, location and host', () => {
    expect(formatPages({ pageStart: '10', pageEnd: '12' })).toBe('p. 10-12');
    expect(formatPages({ pageStart: '601', pageEnd: '601' })).toBe('p. 601');
    expect(formatPages({ pageStart: null, pageEnd: null })).toBe('');
    expect(formatLocation({ chapter: 'Naming', section: 'Naming' })).toBe('Naming');
    expect(formatLocation({ chapter: '', section: 'Column limit' })).toBe('Column limit');
    expect(hostOf('https://www.example.org/a')).toBe('example.org');
  });
});

describe('answerToMarkdown', () => {
  it('writes the five parts and the numbered sources', () => {
    const markdown = answerToMarkdown(answered());
    expect(markdown).toContain('# How do I build widgets?');
    expect(markdown).toContain('## Explication');
    expect(markdown).toContain('## Bonne pratique');
    expect(markdown).toContain('```java\npublic final class Widget {');
    expect(markdown).toContain('## Erreurs à éviter\n\n- Do not use a builder for two fields [1].');
    expect(markdown).toContain('1. The Widget Book (Livre, 2 Widgets › Item 1: Build widgets, p. 10-12)');
    expect(markdown).toContain('2. [Gadgets](https://dev.java/learn/gadgets/#creating)');
    expect(markdown).not.toMatch(/\n{3,}/);
  });

  it('marks a partial answer and lists the remarks', () => {
    const markdown = answerToMarkdown(partial());
    expect(markdown).toContain('Réponse partielle');
    expect(markdown).toContain('## Remarques\n\n- The passages do not cover thread safety.');
  });
});
