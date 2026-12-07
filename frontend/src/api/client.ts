import type { ProblemDetail } from './types';

/**
 * Adresse de l'API, sans barre finale : VITE_API_URL ; absente, le backend local de développement ;
 * vide, la même origine que l'interface (image Docker : nginx relaie /api au backend).
 */
export function resolveBaseUrl(configured: string | undefined): string {
  return (configured ?? 'http://localhost:8080').trim().replace(/\/+$/, '');
}

export const API_BASE_URL = resolveBaseUrl(import.meta.env.VITE_API_URL);

/** Délais maximaux : une réponse du LLM peut prendre plusieurs dizaines de secondes. */
export const TIMEOUTS = { ask: 90_000, default: 15_000 } as const;

export type ApiErrorKind =
  | 'validation' // 400
  | 'rate-limit' // 429, limite de requêtes par adresse IP
  | 'llm-quota' // 429, quota du fournisseur LLM épuisé
  | 'llm-error' // 502
  | 'timeout' // 504 de l'API, ou délai dépassé côté navigateur (status 0)
  | 'store' // 503, base vectorielle injoignable
  | 'index' // 503, index absent
  | 'internal' // 500
  | 'unreachable' // API non démarrée, réseau coupé, CORS
  | 'aborted' // requête annulée par l'utilisateur ou remplacée
  | 'http'; // autre statut

/** Erreur d'appel à l'API, déjà classée : l'interface choisit son message d'après {@link kind}. */
export class ApiError extends Error {
  readonly kind: ApiErrorKind;
  readonly status: number;
  readonly title?: string;
  readonly detail?: string;
  readonly fieldErrors: string[];
  readonly retryAfterSeconds?: number;

  constructor(
    kind: ApiErrorKind,
    init: { status?: number; title?: string; detail?: string; fieldErrors?: string[]; retryAfterSeconds?: number } = {},
  ) {
    super(init.detail ?? init.title ?? kind);
    this.name = 'ApiError';
    this.kind = kind;
    this.status = init.status ?? 0;
    this.title = init.title;
    this.detail = init.detail;
    this.fieldErrors = init.fieldErrors ?? [];
    this.retryAfterSeconds = init.retryAfterSeconds;
  }
}

export function isApiError(error: unknown): error is ApiError {
  return error instanceof ApiError;
}

const PROBLEM_TYPE_PREFIX = 'urn:javadocassistant:problem:';

const KIND_BY_PROBLEM_TYPE: Record<string, ApiErrorKind> = {
  validation: 'validation',
  'rate-limit': 'rate-limit',
  'llm-quota': 'llm-quota',
  'llm-error': 'llm-error',
  timeout: 'timeout',
  'vector-store-unavailable': 'store',
  'index-unavailable': 'index',
  internal: 'internal',
};

function kindFromStatus(status: number): ApiErrorKind {
  switch (status) {
    case 400:
      return 'validation';
    case 429:
      return 'rate-limit';
    case 502:
      return 'llm-error';
    case 503:
      return 'store';
    case 504:
      return 'timeout';
    case 500:
      return 'internal';
    default:
      return 'http';
  }
}

function parseRetryAfter(value: string | null): number | undefined {
  if (!value) {
    return undefined;
  }
  const seconds = Number.parseInt(value, 10);
  if (Number.isFinite(seconds) && seconds >= 0) {
    return seconds;
  }
  const date = Date.parse(value);
  return Number.isNaN(date) ? undefined : Math.max(0, Math.ceil((date - Date.now()) / 1000));
}

/** Traduit une réponse HTTP en erreur : ProblemDetail si le corps en est un, sinon d'après le statut. */
export async function toApiError(response: Response): Promise<ApiError> {
  let problem: ProblemDetail | undefined;
  try {
    const text = await response.text();
    const parsed: unknown = text ? JSON.parse(text) : undefined;
    if (parsed && typeof parsed === 'object') {
      problem = parsed as ProblemDetail;
    }
  } catch {
    problem = undefined; // corps illisible : on s'en tient au statut
  }
  const typeSuffix = problem?.type?.startsWith(PROBLEM_TYPE_PREFIX)
    ? problem.type.slice(PROBLEM_TYPE_PREFIX.length)
    : undefined;
  const kind = (typeSuffix && KIND_BY_PROBLEM_TYPE[typeSuffix]) || kindFromStatus(response.status);
  return new ApiError(kind, {
    status: response.status,
    title: problem?.title,
    detail: problem?.detail,
    fieldErrors: Array.isArray(problem?.errors) ? problem.errors : [],
    retryAfterSeconds: parseRetryAfter(response.headers.get('Retry-After')),
  });
}

export interface RequestOptions {
  method?: 'GET' | 'POST';
  body?: unknown;
  /** Signal de l'appelant (annulation par l'utilisateur, nouvelle question). */
  signal?: AbortSignal;
  timeoutMs?: number;
  /** Paramètres de la chaîne de requête. */
  query?: Record<string, string | number | undefined>;
}

export function buildUrl(path: string, query?: RequestOptions['query'], base: string = API_BASE_URL): string {
  const url = new URL((base || window.location.origin) + path);
  for (const [name, value] of Object.entries(query ?? {})) {
    if (value !== undefined) {
      url.searchParams.set(name, String(value));
    }
  }
  return url.toString();
}

/**
 * Appel JSON à l'API avec un délai maximal. L'annulation (signal de l'appelant) donne une erreur
 * {@code aborted}, le délai dépassé une erreur {@code timeout} de statut 0, l'API absente {@code unreachable}.
 */
export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, signal, timeoutMs = TIMEOUTS.default, query } = options;
  if (signal?.aborted) {
    throw new ApiError('aborted');
  }
  const controller = new AbortController();
  let timedOut = false;
  const timer = setTimeout(() => {
    timedOut = true;
    controller.abort();
  }, timeoutMs);
  const onCallerAbort = () => controller.abort();
  signal?.addEventListener('abort', onCallerAbort, { once: true });

  try {
    let response: Response;
    try {
      response = await fetch(buildUrl(path, query), {
        method,
        headers: body === undefined ? { Accept: 'application/json' } : { Accept: 'application/json', 'Content-Type': 'application/json' },
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: controller.signal,
      });
    } catch (error) {
      if (timedOut) {
        throw new ApiError('timeout', { status: 0 });
      }
      if (signal?.aborted || controller.signal.aborted) {
        throw new ApiError('aborted');
      }
      throw new ApiError('unreachable', { detail: error instanceof Error ? error.message : undefined });
    }
    if (!response.ok) {
      throw await toApiError(response);
    }
    return (await response.json()) as T;
  } catch (error) {
    if (isApiError(error)) {
      throw error;
    }
    if (timedOut) {
      throw new ApiError('timeout', { status: 0 });
    }
    if (signal?.aborted) {
      throw new ApiError('aborted');
    }
    throw new ApiError('http', { detail: 'Réponse illisible' });
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener('abort', onCallerAbort);
  }
}
