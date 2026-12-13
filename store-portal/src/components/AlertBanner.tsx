interface AlertBannerProps {
  variant: 'error' | 'success' | 'info';
  title?: string;
  message: string;
  onRetry?: () => void;
  onDismiss?: () => void;
}

const VARIANT_CLASSES = {
  error: 'border-rose-200 bg-rose-50 text-rose-900',
  success: 'border-emerald-200 bg-emerald-50 text-emerald-900',
  info: 'border-sky-200 bg-sky-50 text-sky-900',
};

export function AlertBanner({ variant, title, message, onRetry, onDismiss }: AlertBannerProps) {
  return (
    <div
      role="alert"
      className={`flex items-start justify-between gap-4 rounded-lg border px-4 py-3 text-sm ${VARIANT_CLASSES[variant]}`}
    >
      <div>
        {title && <p className="font-semibold">{title}</p>}
        <p>{message}</p>
      </div>
      <div className="flex shrink-0 items-center gap-2">
        {onRetry && (
          <button
            type="button"
            onClick={onRetry}
            className="rounded-md bg-white/80 px-2.5 py-1 text-xs font-semibold text-slate-900 ring-1 ring-slate-300 hover:bg-white"
          >
            Retry
          </button>
        )}
        {onDismiss && (
          <button
            type="button"
            onClick={onDismiss}
            aria-label="Dismiss"
            className="rounded px-1.5 py-0.5 text-xs font-semibold opacity-75 hover:opacity-100"
          >
            x
          </button>
        )}
      </div>
    </div>
  );
}
