/** Miroir des DTO de l'API REST /api/v1 (voir README, section API REST). */

export type AnswerStatus = 'ANSWERED' | 'PARTIAL' | 'REFUSED';

export type SourceType = 'book' | 'official-doc' | 'style-guide';

/** Source d'un passage : jamais le texte complet d'un livre, au plus un extrait ; une URL pour le web. */
export interface SourceView {
  number: number;
  sourceType: SourceType | string;
  title: string;
  chapter: string;
  section: string;
  pageStart: string | null;
  pageEnd: string | null;
  url: string | null;
  citation: string;
  score: number;
  rerankScore: number | null;
  excerpt: string | null;
}

export interface AnswerParts {
  explanation: string;
  bestPractice: string;
  codeExample: string;
  pitfalls: string[];
  caveats: string[];
}

export interface AskRequest {
  question: string;
  k?: number;
}

export interface AskResponse {
  question: string;
  status: AnswerStatus;
  answer: AnswerParts;
  sources: SourceView[];
  removedCitations: number;
  bestPracticeMissing: boolean;
  model: string;
  fromCache: boolean;
  timings: { searchMs: number; llmMs: number };
  usage: { llmCalls: number; inputTokens: number; outputTokens: number; thoughtTokens: number };
}

export interface SearchResponse {
  query: string;
  k: number;
  passages: SourceView[];
  searchMs: number;
}

export interface HealthResponse {
  status: 'UP' | 'DEGRADED' | string;
  store: 'pgvector' | 'memory' | string;
  storeReachable: boolean;
  chunkCount: number | null;
  llm: { provider: 'mock' | 'gemini' | 'groq' | string; model: string };
  rerankerActive: boolean;
}

export interface SourceSummary {
  sourceId: string;
  title: string;
  sourceType: SourceType | string;
  chunkCount: number;
}

/** Corps d'erreur RFC 9457 renvoyé par l'API. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  errors?: string[];
}
