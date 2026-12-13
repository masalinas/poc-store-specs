import { useEffect, useState, type FormEvent } from 'react';
import { ApiProblemError } from '../../api/httpClient';
import { productsApi, type Product } from '../../api/productsApi';
import {
  stockApi,
  type StockMovementRequest,
  type StockOperationAccepted,
} from '../../api/stockApi';
import { AlertBanner } from '../../components/AlertBanner';

export interface StockMovementPreset {
  mode: 'ADD' | 'REMOVE';
  productId?: number;
  lot?: string | null;
  expirationDate?: string | null;
}

interface StockMovementModalProps {
  preset: StockMovementPreset;
  onClose: () => void;
  onAccepted: (
    accepted: StockOperationAccepted,
    mode: 'ADD' | 'REMOVE',
    request: StockMovementRequest,
  ) => void;
}

export function StockMovementModal({ preset, onClose, onAccepted }: StockMovementModalProps) {
  const [products, setProducts] = useState<Product[]>([]);
  const [productId, setProductId] = useState<string>(
    preset.productId !== undefined ? String(preset.productId) : '',
  );
  const [quantity, setQuantity] = useState<string>('');
  const [lot, setLot] = useState<string>(preset.lot ?? '');
  const [expirationDate, setExpirationDate] = useState<string>(preset.expirationDate ?? '');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<{ title?: string; message: string } | null>(null);

  useEffect(() => {
    let active = true;
    productsApi
      .listProducts({ active: true, page: 0, size: 100 })
      .then((res) => {
        if (active) {
          setProducts(res.items);
        }
      })
      .catch(() => {
        // Fallback: user can still type productId manually if product catalog list fails.
      });
    return () => {
      active = false;
    };
  }, []);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    const parsedProductId = Number(productId);
    const parsedQuantity = Number(quantity);

    if (!Number.isInteger(parsedProductId) || parsedProductId < 1) {
      setError({ title: 'Validation Error', message: 'Please select or enter a valid product.' });
      return;
    }
    if (!Number.isFinite(parsedQuantity) || parsedQuantity <= 0) {
      setError({ title: 'Validation Error', message: 'Quantity must be strictly greater than zero.' });
      return;
    }

    setSubmitting(true);
    setError(null);

    const payload: StockMovementRequest = {
      productId: parsedProductId,
      quantity: parsedQuantity,
      lot: lot.trim() ? lot.trim() : null,
      expirationDate: expirationDate.trim() ? expirationDate.trim() : null,
    };

    try {
      const accepted =
        preset.mode === 'ADD'
          ? await stockApi.addStock(payload)
          : await stockApi.removeStock(payload);
      onAccepted(accepted, preset.mode, payload);
    } catch (err) {
      if (err instanceof ApiProblemError) {
        setError({ title: `${err.status} ${err.title}`, message: err.detail });
      } else {
        setError({ title: 'Error', message: 'Failed to submit stock movement.' });
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="stock-modal-title"
    >
      <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
        <div className="mb-4 flex items-center justify-between">
          <h2 id="stock-modal-title" className="text-lg font-semibold text-slate-900">
            {preset.mode === 'ADD' ? 'Add Stock' : 'Remove Stock'}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="text-slate-400 hover:text-slate-600"
          >
            x
          </button>
        </div>

        {error && (
          <div className="mb-4">
            <AlertBanner variant="error" title={error.title} message={error.message} />
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label htmlFor="movement-product" className="block text-sm font-medium text-slate-700">
              Product
            </label>
            {products.length > 0 ? (
              <select
                id="movement-product"
                value={productId}
                onChange={(e) => setProductId(e.target.value)}
                className="mt-1 w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              >
                <option value="">Select an active product...</option>
                {products.map((p) => (
                  <option key={p.productId} value={p.productId}>
                    {p.code} — {p.description} (#{p.productId})
                  </option>
                ))}
              </select>
            ) : (
              <input
                id="movement-product"
                type="number"
                min={1}
                value={productId}
                onChange={(e) => setProductId(e.target.value)}
                placeholder="Product ID (e.g. 1)"
                className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              />
            )}
          </div>

          <div>
            <label htmlFor="movement-quantity" className="block text-sm font-medium text-slate-700">
              Quantity
            </label>
            <input
              id="movement-quantity"
              type="number"
              step="any"
              value={quantity}
              onChange={(e) => setQuantity(e.target.value)}
              placeholder="10.5"
              className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
            />
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label htmlFor="movement-lot" className="block text-sm font-medium text-slate-700">
                Lot (optional)
              </label>
              <input
                id="movement-lot"
                type="text"
                maxLength={50}
                value={lot}
                onChange={(e) => setLot(e.target.value)}
                placeholder="LOT-2026-01"
                className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              />
            </div>

            <div>
              <label
                htmlFor="movement-expiration"
                className="block text-sm font-medium text-slate-700"
              >
                Expiration Date
              </label>
              <input
                id="movement-expiration"
                type="date"
                value={expirationDate}
                onChange={(e) => setExpirationDate(e.target.value)}
                className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
              />
            </div>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-md border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className={`rounded-md px-4 py-2 text-sm font-semibold text-white disabled:opacity-50 ${
                preset.mode === 'ADD'
                  ? 'bg-emerald-600 hover:bg-emerald-500'
                  : 'bg-rose-600 hover:bg-rose-500'
              }`}
            >
              {submitting
                ? 'Submitting...'
                : preset.mode === 'ADD'
                  ? 'Submit Add'
                  : 'Submit Remove'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
