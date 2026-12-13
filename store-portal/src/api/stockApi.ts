import type { components } from '../generated/stock-api';
import { buildQueryString, requestJson } from './httpClient';

export type StockItem = components['schemas']['StockItem'];
export type StockPage = components['schemas']['StockPage'];
export type StockMovementRequest = components['schemas']['StockMovementRequest'];
export type StockOperationAccepted = components['schemas']['StockOperationAccepted'];
export type StockOperationStatus = components['schemas']['StockOperationStatus'];
export type ProductSummary = components['schemas']['ProductSummary'];

export interface ListStockParams {
  productId?: number;
  lot?: string;
  expirationDate?: string;
  page?: number;
  size?: number;
}

export interface PollOperationOptions {
  intervalMs?: number;
  maxAttempts?: number;
  signal?: AbortSignal;
  onUpdate?: (status: StockOperationStatus) => void;
}

export interface PollOperationResult {
  status: StockOperationStatus;
  timedOut: boolean;
}

export const stockApi = {
  listStock(params: ListStockParams = {}): Promise<StockPage> {
    const qs = buildQueryString({
      productId: params.productId,
      lot: params.lot,
      expirationDate: params.expirationDate,
      page: params.page ?? 0,
      size: params.size ?? 20,
    });
    return requestJson<StockPage>(`/api/v1/stock${qs}`);
  },

  addStock(payload: StockMovementRequest): Promise<StockOperationAccepted> {
    return requestJson<StockOperationAccepted>('/api/v1/stock/add', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  removeStock(payload: StockMovementRequest): Promise<StockOperationAccepted> {
    return requestJson<StockOperationAccepted>('/api/v1/stock/remove', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  getOperationStatus(operationId: string, signal?: AbortSignal): Promise<StockOperationStatus> {
    return requestJson<StockOperationStatus>(`/api/v1/stock/operations/${operationId}`, {
      signal,
    });
  },
};

export async function pollOperationStatus(
  operationId: string,
  options: PollOperationOptions = {},
): Promise<PollOperationResult> {
  const intervalMs = options.intervalMs ?? 500;
  const maxAttempts = options.maxAttempts ?? 30;

  let lastStatus: StockOperationStatus | null = null;

  for (let attempt = 0; attempt < maxAttempts; attempt++) {
    if (options.signal?.aborted) {
      throw new DOMException('Operation polling aborted', 'AbortError');
    }

    const current = await stockApi.getOperationStatus(operationId, options.signal);
    lastStatus = current;
    options.onUpdate?.(current);

    if (current.status === 'COMPLETED' || current.status === 'FAILED') {
      return { status: current, timedOut: false };
    }

    if (attempt < maxAttempts - 1) {
      await delay(intervalMs, options.signal);
    }
  }

  return { status: lastStatus!, timedOut: true };
}

function delay(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(new DOMException('Operation polling aborted', 'AbortError'));
      return;
    }
    const timer = setTimeout(() => {
      signal?.removeEventListener('abort', onAbort);
      resolve();
    }, ms);
    const onAbort = () => {
      clearTimeout(timer);
      reject(new DOMException('Operation polling aborted', 'AbortError'));
    };
    signal?.addEventListener('abort', onAbort, { once: true });
  });
}
