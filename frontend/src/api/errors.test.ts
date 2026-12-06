import { describe, expect, it } from 'vitest';
import { ApiError } from './client';
import { describeError } from './errors';

describe('describeError', () => {
  it('validation shows the server field errors', () => {
    const message = describeError(new ApiError('validation', { status: 400, fieldErrors: ['question : trop courte'] }));
    expect(message.message).toBe('question : trop courte');
    expect(message.retryable).toBe(false);
  });

  it('503 store tells to start docker compose', () => {
    expect(describeError(new ApiError('store', { status: 503 })).action).toBe('docker compose up -d');
  });

  it('503 index tells to run the ingestion', () => {
    expect(describeError(new ApiError('index', { status: 503 })).action).toContain('profiles=ingest');
  });

  it('unreachable tells to start the backend', () => {
    const message = describeError(new ApiError('unreachable'));
    expect(message.title).toBe('API injoignable');
    expect(message.action).toBe('mvn spring-boot:run');
  });

  it('client timeout and gateway timeout have distinct messages', () => {
    expect(describeError(new ApiError('timeout', { status: 0 })).message).toContain("L'API");
    expect(describeError(new ApiError('timeout', { status: 504 })).message).toContain('fournisseur');
  });

  it.each(['rate-limit', 'llm-quota', 'llm-error', 'internal', 'http'] as const)('%s has a French title and is retryable', (kind) => {
    const message = describeError(new ApiError(kind, { status: 500 }));
    expect(message.title.length).toBeGreaterThan(0);
    expect(message.retryable).toBe(true);
  });
});
