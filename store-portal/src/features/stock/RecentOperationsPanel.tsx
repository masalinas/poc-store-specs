import type { StockOperationStatus } from '../../api/stockApi';
import { StatusBadge } from '../../components/StatusBadge';

export interface TrackedOperation {
  operationId: string;
  operationType: 'ADD' | 'REMOVE';
  status: 'PENDING' | 'COMPLETED' | 'FAILED';
  productId: number;
  quantity: number;
  lot?: string | null;
  expirationDate?: string | null;
  stockId?: number | null;
  errorCode?: StockOperationStatus['errorCode'];
  errorDetail?: string | null;
  timedOut?: boolean;
}

interface RecentOperationsPanelProps {
  operations: TrackedOperation[];
  onRefreshStatus: (operationId: string) => void;
}

export function RecentOperationsPanel({
  operations,
  onRefreshStatus,
}: RecentOperationsPanelProps) {
  if (operations.length === 0) {
    return null;
  }

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs">
      <h2 className="mb-3 text-sm font-semibold uppercase tracking-wider text-slate-600">
        Recent Operations
      </h2>
      <ul className="divide-y divide-slate-100 text-sm">
        {operations.map((op) => {
          const tone =
            op.status === 'COMPLETED'
              ? 'success'
              : op.status === 'FAILED'
                ? 'danger'
                : 'warning';

          return (
            <li
              key={op.operationId}
              className="flex flex-wrap items-center justify-between gap-2 py-2.5"
            >
              <div className="space-y-0.5">
                <div className="flex items-center gap-2">
                  <StatusBadge
                    label={op.timedOut ? 'PENDING (timed out)' : op.status}
                    tone={tone}
                  />
                  <span className="font-semibold text-slate-900">
                    {op.operationType} {op.quantity}
                  </span>
                  <span className="text-slate-600">Product #{op.productId}</span>
                  {op.lot && <span className="text-xs text-slate-500">Lot: {op.lot}</span>}
                  {op.expirationDate && (
                    <span className="text-xs text-slate-500">Exp: {op.expirationDate}</span>
                  )}
                </div>

                {op.status === 'COMPLETED' &&
                  op.operationType === 'REMOVE' &&
                  op.stockId === null && (
                    <p className="text-xs text-emerald-700">
                      Exact quantity removed — stock line was deleted.
                    </p>
                  )}

                {op.status === 'FAILED' && (
                  <p className="text-xs text-rose-700">
                    <strong>{op.errorCode ?? 'FAILED'}</strong>
                    {op.errorDetail ? `: ${op.errorDetail}` : ''}
                  </p>
                )}
              </div>

              <div className="flex items-center gap-2">
                <span className="font-mono text-xs text-slate-400">
                  {op.operationId.slice(0, 8)}
                </span>
                {op.status === 'PENDING' && (
                  <button
                    type="button"
                    onClick={() => onRefreshStatus(op.operationId)}
                    className="rounded-md border border-slate-300 bg-white px-2 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                  >
                    Refresh status
                  </button>
                )}
              </div>
            </li>
          );
        })}
      </ul>
    </div>
  );
}
