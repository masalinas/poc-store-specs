import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiProblemError, requestJson } from '../httpClient';

describe('httpClient', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('parses JSON response on 200 OK', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ productId: 1, code: 'P-1' }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    );

    const data = await requestJson<{ productId: number; code: string }>('/api/v1/products/1');
    expect(data).toEqual({ productId: 1, code: 'P-1' });
  });

  it('handles 204 No Content without parsing JSON', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response(null, { status: 204 }));

    const result = await requestJson<void>('/api/v1/products/1', { method: 'DELETE' });
    expect(result).toBeUndefined();
  });

  it('parses RFC 9457 ProblemDetail on 400, 404, 409, and 503', async () => {
    for (const [status, title, detail] of [
      [400, 'Bad Request', 'Quantity must be positive'],
      [404, 'Not Found', 'Operation not found'],
      [409, 'Conflict', 'Duplicate product code'],
      [503, 'Service Unavailable', 'store-product is unavailable'],
    ] as const) {
      vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            type: 'about:blank',
            title,
            status,
            detail,
            instance: '/api/v1/test',
          }),
          {
            status,
            headers: { 'Content-Type': 'application/problem+json' },
          },
        ),
      );

      await expect(requestJson('/api/v1/test')).rejects.toMatchObject({
        name: 'ApiProblemError',
        status,
        title,
        detail,
        instance: '/api/v1/test',
      });
    }
  });

  it('wraps network errors into ApiProblemError', async () => {
    vi.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('Failed to fetch'));

    await expect(requestJson('/api/v1/products')).rejects.toBeInstanceOf(ApiProblemError);
  });
});
