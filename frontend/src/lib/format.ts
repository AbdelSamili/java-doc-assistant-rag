import type { SourceType, SourceView } from '../api/types';

const integer = new Intl.NumberFormat('fr-FR');
const score2 = new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const seconds1 = new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
const clock = new Intl.DateTimeFormat('fr-FR', { hour: '2-digit', minute: '2-digit' });

export function formatInteger(value: number): string {
  return integer.format(value);
}

export function formatScore(value: number | null | undefined): string {
  return value === null || value === undefined || Number.isNaN(value) ? '—' : score2.format(value);
}

/** 840 ms, 2,1 s */
export function formatDuration(ms: number): string {
  return ms < 1000 ? `${integer.format(ms)} ms` : `${seconds1.format(ms / 1000)} s`;
}

export function formatClock(timestamp: number): string {
  return clock.format(timestamp);
}

export const SOURCE_TYPE_LABELS: Record<SourceType, string> = {
  book: 'Livre',
  'official-doc': 'Documentation officielle',
  'style-guide': 'Guide de style',
};

export function sourceTypeLabel(type: string): string {
  return SOURCE_TYPE_LABELS[type as SourceType] ?? type;
}

/** « p. 10-12 », « p. 601 », ou vide hors livre. */
export function formatPages(source: Pick<SourceView, 'pageStart' | 'pageEnd'>): string {
  if (!source.pageStart) {
    return '';
  }
  return source.pageEnd && source.pageEnd !== source.pageStart
    ? `p. ${source.pageStart}-${source.pageEnd}`
    : `p. ${source.pageStart}`;
}

/** « chapitre › section », sans répéter un chapitre égal à la section. */
export function formatLocation(source: Pick<SourceView, 'chapter' | 'section'>): string {
  const parts = [source.chapter, source.section].filter((part, index, all) => part && all.indexOf(part) === index);
  return parts.join(' › ');
}

/** Nom d'hôte lisible d'une URL (dev.java, google.github.io). */
export function hostOf(url: string): string {
  try {
    return new URL(url).hostname.replace(/^www\./, '');
  } catch {
    return url;
  }
}
