import { request, TIMEOUTS } from './client';
import type { AskRequest, AskResponse, HealthResponse, SearchResponse, SourceSummary } from './types';

/** Endpoints de l'API /api/v1. Chaque fonction accepte un signal d'annulation. */

export function getHealth(signal?: AbortSignal): Promise<HealthResponse> {
  return request<HealthResponse>('/api/v1/health', { signal });
}

export function getSources(signal?: AbortSignal): Promise<SourceSummary[]> {
  return request<SourceSummary[]>('/api/v1/sources', { signal });
}

export function ask(body: AskRequest, signal?: AbortSignal): Promise<AskResponse> {
  return request<AskResponse>('/api/v1/ask', { method: 'POST', body, signal, timeoutMs: TIMEOUTS.ask });
}

export function search(q: string, k: number | undefined, signal?: AbortSignal): Promise<SearchResponse> {
  return request<SearchResponse>('/api/v1/search', { query: { q, k }, signal });
}
