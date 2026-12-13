import { useState, type FormEvent } from 'react';
import { ApiProblemError } from '../../api/httpClient';
import {
  productsApi,
  type CreateProductRequest,
  type Product,
  type UpdateProductRequest,
} from '../../api/productsApi';
import { AlertBanner } from '../../components/AlertBanner';

interface ProductFormModalProps {
  product: Product | null;
  onClose: () => void;
  onSaved: (saved: Product, isEdit: boolean) => void;
}

export function ProductFormModal({ product, onClose, onSaved }: ProductFormModalProps) {
  const isEdit = product !== null;
  const [code, setCode] = useState(product?.code ?? '');
  const [description, setDescription] = useState(product?.description ?? '');
  const [active, setActive] = useState(product?.active ?? true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<{ title?: string; message: string } | null>(null);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    const trimmedCode = code.trim();
    const trimmedDescription = description.trim();

    if (!trimmedCode || !trimmedDescription) {
      setError({ title: 'Validation Error', message: 'Code and description are required.' });
      return;
    }

    setSubmitting(true);
    setError(null);

    try {
      if (isEdit && product) {
        const payload: UpdateProductRequest = {
          code: trimmedCode,
          description: trimmedDescription,
          active,
        };
        const updated = await productsApi.updateProduct(product.productId, payload);
        onSaved(updated, true);
      } else {
        const payload: CreateProductRequest = {
          code: trimmedCode,
          description: trimmedDescription,
          active,
        };
        const created = await productsApi.createProduct(payload);
        onSaved(created, false);
      }
    } catch (err) {
      if (err instanceof ApiProblemError) {
        setError({ title: `${err.status} ${err.title}`, message: err.detail });
      } else {
        setError({ title: 'Error', message: 'Unexpected error saving product.' });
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
      aria-labelledby="product-modal-title"
    >
      <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
        <div className="mb-4 flex items-center justify-between">
          <h2 id="product-modal-title" className="text-lg font-semibold text-slate-900">
            {isEdit ? `Edit Product #${product.productId}` : 'New Product'}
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
            <label htmlFor="product-code" className="block text-sm font-medium text-slate-700">
              Code
            </label>
            <input
              id="product-code"
              type="text"
              maxLength={50}
              value={code}
              onChange={(e) => setCode(e.target.value)}
              placeholder="PROD-001"
              className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
            />
          </div>

          <div>
            <label htmlFor="product-description" className="block text-sm font-medium text-slate-700">
              Description
            </label>
            <input
              id="product-description"
              type="text"
              maxLength={255}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Organic Whole Milk 1L"
              className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500"
            />
          </div>

          <div className="flex items-center gap-2">
            <input
              id="product-active"
              type="checkbox"
              checked={active}
              onChange={(e) => setActive(e.target.checked)}
              className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
            />
            <label htmlFor="product-active" className="text-sm font-medium text-slate-700">
              Active
            </label>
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
              className="rounded-md bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-500 disabled:opacity-50"
            >
              {submitting ? 'Saving...' : isEdit ? 'Save Changes' : 'Create Product'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
