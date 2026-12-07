import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError, API_BASE_URL, buildUrl, request, resolveBaseUrl, TIMEOUTS } from './client';
import { ask, getHealth, search } from './endpoints';

function problem(status: number, type: string, extra: Record<string, unknown> = {}, headers: Record<string, string> = {}) {
  return new Response(JSON.stringify({ type: `urn:javadocassistant:problem:${type}`, title: 'Titre', status, detail: 'Détail', ...extra }), {
    status,
    headers: { 'Content-Type': 'application/problem+json', ...headers },
  });
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

async function errorOf(promise: Promise<unknown>): Promise<ApiError> {
  try {
    await promise;
  } catch (error) {
    expect(error).toBeInstanceOf(ApiError);
    return error as ApiError;
  }
  throw new Error('une erreur était attendue');
}

const fetchMock = vi.fn<typeof fetch>();

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
  fetchMock.mockReset();
});

describe('base URL', () => {
  it('defaults to the local backend and drops trailing slashes', () => {
    expect(resolveBaseUrl(undefined)).toBe('http://localhost:8080');
    expect(resolveBaseUrl('https://api.example.org/')).toBe('https://api.example.org');
  });

  it('uses the page origin when the configured base is empty (nginx relays /api)', () => {
    expect(resolveBaseUrl('')).toBe('');
    expect(buildUrl('/api/v1/search', { q: 'builder', k: 3 }, '')).toBe(
      `${window.location.origin}/api/v1/search?q=builder&k=3`,
    );
  });
});

describe('endpoints', () => {
  it('posts the question as JSON to /api/v1/ask', async () => {
    fetchMock.mockResolvedValue(json({ status: 'ANSWERED' }));

    await ask({ question: 'How do I build widgets?', k: 3 });

    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe(`${API_BASE_URL}/api/v1/ask`);
    expect(init?.method).toBe('POST');
    expect(init?.body).toBe(JSON.stringify({ question: 'How do I build widgets?', k: 3 }));
    expect((init?.headers as Record<string, string>)['Content-Type']).toBe('application/json');
  });

  it('encodes the search query and omits an absent k', async () => {
    fetchMock.mockResolvedValue(json({ passages: [] }));

    await search('builder & co', undefined);

    expect(fetchMock.mock.calls[0][0]).toBe(`${API_BASE_URL}/api/v1/search?q=builder+%26+co`);
  });

  it('reads /health', async () => {
    fetchMock.mockResolvedValue(json({ status: 'UP' }));

    await expect(getHealth()).resolves.toEqual({ status: 'UP' });
    expect(fetchMock.mock.calls[0][0]).toBe(`${API_BASE_URL}/api/v1/health`);
  });
});

describe('ProblemDetail errors', () => {
  it('400 keeps the field errors', async () => {
    fetchMock.mockResolvedValue(problem(400, 'validation', { errors: ['question : la question doit faire de 3 à 500 caractères'] }));

    const error = await errorOf(request('/x'));

    expect(error.kind).toBe('validation');
    expect(error.status).toBe(400);
    expect(error.fieldErrors).toEqual(['question : la question doit faire de 3 à 500 caractères']);
  });

  it('429 rate limit reads Retry-After', async () => {
    fetchMock.mockResolvedValue(problem(429, 'rate-limit', {}, { 'Retry-After': '42' }));

    const error = await errorOf(request('/x'));

    expect(error.kind).toBe('rate-limit');
    expect(error.retryAfterSeconds).toBe(42);
  });

  it('429 quota is told apart from the rate limit by its type', async () => {
    fetchMock.mockResolvedValue(problem(429, 'llm-quota'));

    expect((await errorOf(request('/x'))).kind).toBe('llm-quota');
  });

  it.each([
    [502, 'llm-error', 'llm-error'],
    [503, 'vector-store-unavailable', 'store'],
    [503, 'index-unavailable', 'index'],
    [504, 'timeout', 'timeout'],
    [500, 'internal', 'internal'],
  ])('%i %s → %s', async (status, type, kind) => {
    fetchMock.mockResolvedValue(problem(status, type));

    const error = await errorOf(request('/x'));

    expect(error.kind).toBe(kind);
    expect(error.status).toBe(status);
  });

  it('falls back on the status when the body is not a ProblemDetail', async () => {
    fetchMock.mockResolvedValue(new Response('<html>Bad gateway</html>', { status: 502 }));

    const error = await errorOf(request('/x'));

    expect(error.kind).toBe('llm-error');
  });

  it('an unknown status is a generic http error', async () => {
    fetchMock.mockResolvedValue(new Response('', { status: 418 }));

    expect((await errorOf(request('/x'))).kind).toBe('http');
  });
});

describe('network, timeout and cancellation', () => {
  it('a network failure means the API is unreachable', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    expect((await errorOf(request('/x'))).kind).toBe('unreachable');
  });

  it('a request still pending after the delay is a timeout with status 0', async () => {
    vi.useFakeTimers();
    fetchMock.mockImplementation(
      (_url, init) =>
        new Promise((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));
        }),
    );

    const pending = errorOf(request('/x', { timeoutMs: 1000 }));
    await vi.advanceTimersByTimeAsync(1000);
    const error = await pending;

    expect(error.kind).toBe('timeout');
    expect(error.status).toBe(0);
  });

  it('ask allows the long LLM delay', () => {
    expect(TIMEOUTS.ask).toBeGreaterThanOrEqual(60_000);
  });

  it('cancelling through the caller signal gives an aborted error', async () => {
    fetchMock.mockImplementation(
      (_url, init) =>
        new Promise((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));
        }),
    );
    const controller = new AbortController();

    const pending = errorOf(request('/x', { signal: controller.signal }));
    controller.abort();

    expect((await pending).kind).toBe('aborted');
  });

  it('an already aborted signal does not call fetch', async () => {
    const controller = new AbortController();
    controller.abort();

    expect((await errorOf(request('/x', { signal: controller.signal }))).kind).toBe('aborted');
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
