import { useCallback, useEffect, useState } from 'react';
import { ApiProblemError } from '../../api/httpClient';
import { productsApi, type Product, type ProductPage } from '../../api/productsApi';
import { AlertBanner } from '../../components/AlertBanner';
import { Pagination } from '../../components/Pagination';
import { StatusBadge } from '../../components/StatusBadge';
import { ProductFormModal } from './ProductFormModal';

type ActiveFilter = 'all' | 'active' | 'inactive';

const PAGE_SIZE = 10;

export function ProductsPage() {
  const [filter, setFilter] = useState<ActiveFilter>('all');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<ProductPage | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<{ title?: string; message: string } | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [modalProduct, setModalProduct] = useState<Product | null | undefined>(undefined);

  const loadProducts = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const activeParam = filter === 'all' ? undefined : filter === 'active';
      const result = await productsApi.listProducts({
        page,
        size: PAGE_SIZE,
        active: activeParam,
      });
      setData(result);
    } catch (err) {
      if (err instanceof ApiProblemError) {
        setError({ title: `${err.status} ${err.title}`, message: err.detail });
      } else {
        setError({ title: 'Error', message: 'Failed to load products.' });
      }
    } finally {
      setLoading(false);
    }
  }, [filter, page]);

  useEffect(() => {
    void loadProducts();
  }, [loadProducts]);

  async function handleDeactivate(product: Product) {
    setError(null);
    try {
      await productsApi.deleteProduct(product.productId);
      setFeedback(`Product ${product.code} deactivated.`);
      await loadProducts();
    } catch (err) {
      if (err instanceof ApiProblemError) {
        setError({ title: `${err.status} ${err.title}`, message: err.detail });
      } else {
        setError({ title: 'Error', message: 'Failed to deactivate product.' });
      }
    }
  }

  async function handleReactivate(product: Product) {
    setError(null);
    try {
      await productsApi.updateProduct(product.productId, {
        code: product.code,
        description: product.description,
        active: true,
      });
      setFeedback(`Product ${product.code} reactivated.`);
      await loadProducts();
    } catch (err) {
      if (err instanceof ApiProblemError) {
        setError({ title: `${err.status} ${err.title}`, message: err.detail });
      } else {
        setError({ title: 'Error', message: 'Failed to reactivate product.' });
      }
    }
  }

  function handleFilterChange(nextFilter: ActiveFilter) {
    setFilter(nextFilter);
    setPage(0);
  }

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Products</h1>
          <p className="text-sm text-slate-500">Manage catalog products in store-product.</p>
        </div>

        <button
          type="button"
          onClick={() => setModalProduct(null)}
          className="rounded-md bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-500"
        >
          + New Product
        </button>
      </div>

      <div className="flex items-center gap-2" role="group" aria-label="Product status filter">
        {(['all', 'active', 'inactive'] as const).map((option) => (
          <button
            key={option}
            type="button"
            onClick={() => handleFilterChange(option)}
            aria-pressed={filter === option}
            className={`rounded-md px-3 py-1.5 text-sm font-medium capitalize ${
              filter === option
                ? 'bg-slate-900 text-white'
                : 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
            }`}
          >
            {option}
          </button>
        ))}
      </div>

      {feedback && (
        <AlertBanner
          variant="success"
          message={feedback}
          onDismiss={() => setFeedback(null)}
        />
      )}

      {error && (
        <AlertBanner
          variant="error"
          title={error.title}
          message={error.message}
          onRetry={() => void loadProducts()}
        />
      )}

      <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xs">
        <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
          <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
            <tr>
              <th className="px-4 py-3">ID</th>
              <th className="px-4 py-3">Code</th>
              <th className="px-4 py-3">Description</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-200 bg-white">
            {loading ? (
              <tr>
                <td colSpan={5} className="px-4 py-8 text-center text-slate-500">
                  Loading products...
                </td>
              </tr>
            ) : !data || data.items.length === 0 ? (
              <tr>
                <td colSpan={5} className="px-4 py-8 text-center text-slate-500">
                  No products found.
                </td>
              </tr>
            ) : (
              data.items.map((product) => (
                <tr key={product.productId} className="hover:bg-slate-50">
                  <td className="px-4 py-3 font-mono text-slate-500">{product.productId}</td>
                  <td className="px-4 py-3 font-semibold text-slate-900">{product.code}</td>
                  <td className="px-4 py-3 text-slate-700">{product.description}</td>
                  <td className="px-4 py-3">
                    <StatusBadge
                      label={product.active ? 'Active' : 'Inactive'}
                      tone={product.active ? 'success' : 'neutral'}
                    />
                  </td>
                  <td className="px-4 py-3 text-right">
                    <div className="inline-flex gap-2">
                      <button
                        type="button"
                        onClick={() => setModalProduct(product)}
                        className="rounded-md border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                      >
                        Edit
                      </button>
                      {product.active ? (
                        <button
                          type="button"
                          onClick={() => void handleDeactivate(product)}
                          className="rounded-md border border-rose-200 bg-rose-50 px-2.5 py-1 text-xs font-medium text-rose-700 hover:bg-rose-100"
                        >
                          Deactivate
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() => void handleReactivate(product)}
                          className="rounded-md border border-emerald-200 bg-emerald-50 px-2.5 py-1 text-xs font-medium text-emerald-700 hover:bg-emerald-100"
                        >
                          Reactivate
                        </button>
                      )}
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

      {modalProduct !== undefined && (
        <ProductFormModal
          product={modalProduct}
          onClose={() => setModalProduct(undefined)}
          onSaved={(saved, isEdit) => {
            setModalProduct(undefined);
            setFeedback(
              isEdit ? `Product ${saved.code} updated.` : `Product ${saved.code} created.`,
            );
            void loadProducts();
          }}
        />
      )}
    </section>
  );
}
