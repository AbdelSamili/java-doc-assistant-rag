import type { AskResponse, HealthResponse, SearchResponse, SourceView } from '../api/types';

/** Données factices écrites pour les tests (aucun extrait des livres du corpus). */

export const bookSource: SourceView = {
  number: 1,
  sourceType: 'book',
  title: 'The Widget Book',
  chapter: '2 Widgets',
  section: 'Item 1: Build widgets',
  pageStart: '10',
  pageEnd: '12',
  url: null,
  citation: 'The Widget Book › 2 Widgets › Item 1: Build widgets, p. 10-12',
  score: 0.71,
  rerankScore: 3.2,
  excerpt: 'A widget builder collects optional settings, then creates an immutable widget.',
};

export const docSource: SourceView = {
  number: 2,
  sourceType: 'official-doc',
  title: 'Gadgets',
  chapter: 'Basics',
  section: 'Creating gadgets',
  pageStart: null,
  pageEnd: null,
  url: 'https://dev.java/learn/gadgets/#creating',
  citation: 'Gadgets › Basics › Creating gadgets (https://dev.java/learn/gadgets/#creating)',
  score: 0.64,
  rerankScore: 1.1,
  excerpt: null,
};

export function answered(overrides: Partial<AskResponse> = {}): AskResponse {
  return {
    question: 'How do I build widgets?',
    status: 'ANSWERED',
    answer: {
      explanation: 'A builder gathers optional settings [1] and `build()` returns the widget [2].',
      bestPractice: 'Prefer a builder when a constructor has many optional parameters [1].',
      codeExample: 'public final class Widget {\n    private final int size;\n}',
      pitfalls: ['Do not use a builder for two fields [1].'],
      caveats: [],
    },
    sources: [bookSource, docSource],
    removedCitations: 0,
    bestPracticeMissing: false,
    model: 'mock',
    fromCache: false,
    timings: { searchMs: 120, llmMs: 2100 },
    usage: { llmCalls: 1, inputTokens: 1200, outputTokens: 600, thoughtTokens: 30 },
    ...overrides,
  };
}

export function partial(): AskResponse {
  const response = answered({ status: 'PARTIAL' });
  return { ...response, answer: { ...response.answer, caveats: ['The passages do not cover thread safety.'] } };
}

export function refused(): AskResponse {
  return {
    ...answered(),
    question: 'How do I configure Hibernate?',
    status: 'REFUSED',
    answer: {
      explanation: 'Information non trouvée : les sources indexées ne couvrent pas cette question.',
      bestPractice: '',
      codeExample: '',
      pitfalls: [],
      caveats: [],
    },
    sources: [],
    model: 'none',
    timings: { searchMs: 40, llmMs: 0 },
    usage: { llmCalls: 0, inputTokens: 0, outputTokens: 0, thoughtTokens: 0 },
  };
}

export function health(provider = 'mock', model = 'mock'): HealthResponse {
  return {
    status: 'UP',
    store: 'pgvector',
    storeReachable: true,
    chunkCount: 4318,
    llm: { provider, model },
    rerankerActive: true,
  };
}

export function searchResult(): SearchResponse {
  return { query: 'How do I build widgets?', k: 5, passages: [bookSource, docSource], searchMs: 85 };
}
