import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiProblemError } from '../httpClient';
import { pollOperationStatus, stockApi, type StockOperationStatus } from '../stockApi';

const baseStatus: StockOperationStatus = {
  operationId: '550e8400-e29b-41d4-a716-446655440000',
  operationType: 'ADD',
  status: 'PENDING',
  productId: 1,
  quantity: 10,
  lot: 'LOT-01',
  expirationDate: null,
  stockId: null,
  errorCode: null,
  errorDetail: null,
  createdAt: '2026-12-12T22:30:00Z',
  updatedAt: '2026-12-12T22:30:00Z',
};

describe('pollOperationStatus', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('polls until COMPLETED and reports updates', async () => {
    const spy = vi
      .spyOn(stockApi, 'getOperationStatus')
      .mockResolvedValueOnce(baseStatus)
      .mockResolvedValueOnce({ ...baseStatus, status: 'COMPLETED', stockId: 12 });

    const updates: string[] = [];
    const result = await pollOperationStatus(baseStatus.operationId, {
      intervalMs: 1,
      maxAttempts: 5,
      onUpdate: (s) => updates.push(s.status),
    });

    expect(spy).toHaveBeenCalledTimes(2);
    expect(updates).toEqual(['PENDING', 'COMPLETED']);
    expect(result.timedOut).toBe(false);
    expect(result.status.stockId).toBe(12);
  });

  it('stops immediately on FAILED with business errorCode', async () => {
    vi.spyOn(stockApi, 'getOperationStatus').mockResolvedValueOnce({
      ...baseStatus,
      operationType: 'REMOVE',
      status: 'FAILED',
      errorCode: 'INSUFFICIENT_STOCK',
      errorDetail: 'Not enough stock',
    });

    const result = await pollOperationStatus(baseStatus.operationId, { intervalMs: 1, maxAttempts: 5 });

    expect(result.timedOut).toBe(false);
    expect(result.status.status).toBe('FAILED');
    expect(result.status.errorCode).toBe('INSUFFICIENT_STOCK');
  });

  it('propagates 404 ProblemDetail error', async () => {
    vi.spyOn(stockApi, 'getOperationStatus').mockRejectedValueOnce(
      new ApiProblemError({ status: 404, title: 'Not Found', detail: 'Operation not found' }),
    );

    await expect(
      pollOperationStatus('missing-id', { intervalMs: 1, maxAttempts: 3 }),
    ).rejects.toMatchObject({ status: 404, detail: 'Operation not found' });
  });

  it('returns timedOut=true when operation remains PENDING past maxAttempts', async () => {
    vi.spyOn(stockApi, 'getOperationStatus').mockResolvedValue(baseStatus);

    const result = await pollOperationStatus(baseStatus.operationId, { intervalMs: 1, maxAttempts: 2 });

    expect(result.timedOut).toBe(true);
    expect(result.status.status).toBe('PENDING');
  });
});
