import { useState } from 'react';
import { ProductsPage } from './features/products/ProductsPage';
import { StockPage } from './features/stock/StockPage';

type Tab = 'products' | 'stock';

export function App() {
  const [activeTab, setActiveTab] = useState<Tab>('products');

  return (
    <div className="min-h-screen bg-slate-50">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-4 sm:px-6">
          <div className="flex items-center gap-3">
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600 text-sm font-bold text-white">
              S
            </span>
            <span className="text-lg font-bold tracking-tight text-slate-900">Store Portal</span>
          </div>

          <nav className="flex gap-1" aria-label="Main navigation">
            <button
              type="button"
              onClick={() => setActiveTab('products')}
              aria-current={activeTab === 'products' ? 'page' : undefined}
              className={`rounded-md px-3.5 py-2 text-sm font-semibold ${
                activeTab === 'products'
                  ? 'bg-indigo-50 text-indigo-700'
                  : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
              }`}
            >
              Products
            </button>
            <button
              type="button"
              onClick={() => setActiveTab('stock')}
              aria-current={activeTab === 'stock' ? 'page' : undefined}
              className={`rounded-md px-3.5 py-2 text-sm font-semibold ${
                activeTab === 'stock'
                  ? 'bg-indigo-50 text-indigo-700'
                  : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
              }`}
            >
              Stock
            </button>
          </nav>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 py-6 sm:px-6">
        {activeTab === 'products' ? <ProductsPage /> : <StockPage />}
      </main>
    </div>
  );
}

export default App;
