import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { ApiProblemError } from '../../api/httpClient';
import {
  pollOperationStatus,
  stockApi,
  type StockMovementRequest,
  type StockOperationAccepted,
  type StockOperationStatus,
  type StockPage as StockPageData,
} from '../../api/stockApi';
import { AlertBanner } from '../../components/AlertBanner';
import { Pagination } from '../../components/Pagination';
import {
  RecentOperationsPanel,
  type TrackedOperation,
} from './RecentOperationsPanel';
import {
  StockMovementModal,
  type StockMovementPreset,
} from './StockMovementModal';

const PAGE_SIZE = 10;

export function StockPage() {
  const [productIdInput, setProductIdInput] = useState('');
  const [lotInput, setLotInput] = useState('');
  const [expirationInput, setExpirationInput] = useState('');

  const [appliedFilters, setAppliedFilters] = useState<{
    productId?: number;
    lot?: string;
    expirationDate?: string;
  }>({});
  const [page, setPage] = useState(0);
  const [data, setData] = useState<StockPageData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<{ title?: string; message: string } | null>(null);
  const [banner, setBanner] = useState<{ variant: 'success' | 'info' | 'error'; message: string } | null>(null);
  const [modalPreset, setModalPreset] = useState<StockMovementPreset | null>(null);
  const [operations, setOperations] = useState<TrackedOperation[]>([]);

  const abortControllersRef = useRef<Set<AbortController>>(new Set());

  useEffect(() => {
    const controllers = abortControllersRef.current;
    return () => {
      for (const controller of controllers) {
        controller.abort();
      }
      controllers.clear();
    };
  }, []);

  const loadStock = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const result = await stockApi.listStock({
        productId: appliedFilters.productId,
        lot: appliedFilters.lot,
        expirationDate: appliedFilters.expirationDate,
        page,
        size: PAGE_SIZE,
      });
      setData(result);
    } catch (err) {
      if (err instanceof ApiProblemError) {
        setError({ title: `${err.status} ${err.title}`, message: err.detail });
      } else {
        setError({ title: 'Error', message: 'Failed to load stock inventory.' });
      }
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, page]);

  useEffect(() => {
    void loadStock();
  }, [loadStock]);

  function updateTrackedOperation(status: StockOperationStatus, timedOut = false) {
    setOperations((prev) =>
      prev.map((op) =>
        op.operationId === status.operationId
          ? {
              ...op,
              status: status.status,
              stockId: status.stockId,
              errorCode: status.errorCode,
              errorDetail: status.errorDetail,
              timedOut,
            }
          : op,
      ),
    );
  }

  async function trackOperation(operationId: string) {
    const controller = new AbortController();
    abortControllersRef.current.add(controller);
    try {
      const { status, timedOut } = await pollOperationStatus(operationId, {
        intervalMs: 500,
        maxAttempts: 30,
        signal: controller.signal,
        onUpdate: (current) => updateTrackedOperation(current, false),
      });

      if (timedOut) {
        updateTrackedOperation(status, true);
        return;
      }

      if (status.status === 'COMPLETED') {
        const deletedNote =
          status.operationType === 'REMOVE' && status.stockId === null
            ? ' Stock line was completely removed.'
            : '';
        setBanner({
          variant: 'success',
          message: `${status.operationType} operation completed for product #${status.productId}.${deletedNote}`,
        });
        await loadStock();
      } else if (status.status === 'FAILED') {
        setBanner({
          variant: 'error',
          message: `Operation failed (${status.errorCode ?? 'FAILED'}): ${status.errorDetail ?? 'See recent operations.'}`,
        });
      }
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') {
        return;
      }
      if (err instanceof ApiProblemError) {
        setBanner({
          variant: 'error',
          message: `${err.status} ${err.title}: ${err.detail}`,
        });
      }
    } finally {
      abortControllersRef.current.delete(controller);
    }
  }

  function handleOperationAccepted(
    accepted: StockOperationAccepted,
    mode: 'ADD' | 'REMOVE',
    request: StockMovementRequest,
  ) {
    setModalPreset(null);
    setOperations((prev) => [
      {
        operationId: accepted.operationId,
        operationType: mode,
        status: 'PENDING',
        productId: request.productId,
        quantity: request.quantity,
        lot: request.lot,
        expirationDate: request.expirationDate,
      },
      ...prev.slice(0, 9),
    ]);
    setBanner({
      variant: 'info',
      message: `${mode} command accepted (${accepted.operationId.slice(0, 8)}). Waiting for worker...`,
    });
    void trackOperation(accepted.operationId);
  }

  async function handleRefreshStatus(operationId: string) {
    try {
      const current = await stockApi.getOperationStatus(operationId);
      updateTrackedOperation(current, false);
      if (current.status === 'COMPLETED') {
        await loadStock();
      }
    } catch (err) {
      if (err instanceof ApiProblemError) {
        setBanner({ variant: 'error', message: `${err.status} ${err.title}: ${err.detail}` });
      }
    }
  }

  function handleApplyFilters(event: FormEvent) {
    event.preventDefault();
    const parsedProductId = productIdInput.trim() ? Number(productIdInput.trim()) : undefined;
    setAppliedFilters({
      productId: parsedProductId && Number.isInteger(parsedProductId) ? parsedProductId : undefined,
      lot: lotInput.trim() || undefined,
      expirationDate: expirationInput.trim() || undefined,
    });
    setPage(0);
  }

  function handleClearFilters() {
    setProductIdInput('');
    setLotInput('');
    setExpirationInput('');
    setAppliedFilters({});
    setPage(0);
  }

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Stock Inventory</h1>
          <p className="text-sm text-slate-500">
            Product-enriched stock lines and asynchronous Kafka movements in store-stock.
          </p>
        </div>

        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => setModalPreset({ mode: 'ADD' })}
            className="rounded-md bg-emerald-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-emerald-500"
          >
            + Add Stock
          </button>
          <button
            type="button"
            onClick={() => setModalPreset({ mode: 'REMOVE' })}
            className="rounded-md bg-rose-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-rose-500"
          >
            - Remove Stock
          </button>
        </div>
      </div>

      <form
        onSubmit={handleApplyFilters}
        className="flex flex-wrap items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-xs"
      >
        <div>
          <label htmlFor="filter-product-id" className="block text-xs font-semibold text-slate-600">
            Product ID
          </label>
          <input
            id="filter-product-id"
            type="number"
            min={1}
            value={productIdInput}
            onChange={(e) => setProductIdInput(e.target.value)}
            placeholder="Any"
            className="mt-1 w-28 rounded-md border border-slate-300 px-2.5 py-1.5 text-sm"
          />
        </div>

        <div>
          <label htmlFor="filter-lot" className="block text-xs font-semibold text-slate-600">
            Lot
          </label>
          <input
            id="filter-lot"
            type="text"
            value={lotInput}
            onChange={(e) => setLotInput(e.target.value)}
            placeholder="LOT-2026-01"
            className="mt-1 w-40 rounded-md border border-slate-300 px-2.5 py-1.5 text-sm"
          />
        </div>

        <div>
          <label htmlFor="filter-expiration" className="block text-xs font-semibold text-slate-600">
            Expiration Date
          </label>
          <input
            id="filter-expiration"
            type="date"
            value={expirationInput}
            onChange={(e) => setExpirationInput(e.target.value)}
            className="mt-1 rounded-md border border-slate-300 px-2.5 py-1.5 text-sm"
          />
        </div>

        <button
          type="submit"
          className="rounded-md bg-slate-900 px-3.5 py-1.5 text-sm font-semibold text-white hover:bg-slate-800"
        >
          Apply Filters
        </button>
        <button
          type="button"
          onClick={handleClearFilters}
          className="rounded-md border border-slate-300 bg-white px-3.5 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
        >
          Clear
        </button>
      </form>

      {banner && (
        <AlertBanner
          variant={banner.variant}
          message={banner.message}
          onDismiss={() => setBanner(null)}
        />
      )}

      {error && (
        <AlertBanner
          variant="error"
          title={error.title}
          message={error.message}
          onRetry={() => void loadStock()}
        />
      )}

      <RecentOperationsPanel
        operations={operations}
        onRefreshStatus={(id) => void handleRefreshStatus(id)}
      />

      <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xs">
        <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
          <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
            <tr>
              <th className="px-4 py-3">Stock ID</th>
              <th className="px-4 py-3">Product</th>
              <th className="px-4 py-3">Lot</th>
              <th className="px-4 py-3">Expiration</th>
              <th className="px-4 py-3 text-right">Quantity</th>
              <th className="px-4 py-3 text-right">Quick Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-200 bg-white">
            {loading ? (
              <tr>
                <td colSpan={6} className="px-4 py-8 text-center text-slate-500">
                  Loading stock lines...
                </td>
              </tr>
            ) : !data || data.items.length === 0 ? (
              <tr>
                <td colSpan={6} className="px-4 py-8 text-center text-slate-500">
                  No stock lines found.
                </td>
              </tr>
            ) : (
              data.items.map((item) => (
                <tr key={item.stockId} className="hover:bg-slate-50">
                  <td className="px-4 py-3 font-mono text-slate-500">{item.stockId}</td>
                  <td className="px-4 py-3">
                    <div className="font-semibold text-slate-900">{item.product.code}</div>
                    <div className="text-xs text-slate-500">
                      {item.product.description} (#{item.product.productId})
                    </div>
                  </td>
                  <td className="px-4 py-3 text-slate-700">{item.lot ?? '—'}</td>
                  <td className="px-4 py-3 text-slate-700">{item.expirationDate ?? '—'}</td>
                  <td className="px-4 py-3 text-right font-mono font-semibold text-slate-900">
                    {item.quantity}
                  </td>
                  <td className="px-4 py-3 text-right">
                    <div className="inline-flex gap-2">
                      <button
                        type="button"
                        onClick={() =>
                          setModalPreset({
                            mode: 'ADD',
                            productId: item.product.productId,
                            lot: item.lot,
                            expirationDate: item.expirationDate,
                          })
                        }
                        className="rounded-md border border-emerald-200 bg-emerald-50 px-2.5 py-1 text-xs font-medium text-emerald-700 hover:bg-emerald-100"
                      >
                        + Add
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          setModalPreset({
                            mode: 'REMOVE',
                            productId: item.product.productId,
                            lot: item.lot,
                            expirationDate: item.expirationDate,
                          })
                        }
                        className="rounded-md border border-rose-200 bg-rose-50 px-2.5 py-1 text-xs font-medium text-rose-700 hover:bg-rose-100"
                      >
                        - Remove
                      </button>
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>

        {data && (
          <Pagination
            page={data.page}
            totalPages={data.totalPages}
            totalElements={data.totalElements}
            onPageChange={setPage}
          />
        )}
      </div>

      {modalPreset && (
        <StockMovementModal
          preset={modalPreset}
          onClose={() => setModalPreset(null)}
          onAccepted={handleOperationAccepted}
        />
      )}
    </section>
  );
}
