import type { ReactNode } from 'react';

export type AlertTone = 'info' | 'warning' | 'error';

const tones: Record<AlertTone, string> = {
  info: 'bg-sky-50 text-sky-900 ring-sky-200',
  warning: 'bg-amber-50 text-amber-900 ring-amber-200',
  error: 'bg-rose-50 text-rose-900 ring-rose-200',
};

/**
 * Message block. Errors use role="alert" so they are announced at once; other tones are polite.
 */
export function Alert({ tone = 'info', title, children }: { tone?: AlertTone; title?: string; children: ReactNode }) {
  return (
    <div role={tone === 'error' ? 'alert' : 'status'} className={`rounded-lg p-4 text-sm ring-1 ring-inset ${tones[tone]}`}>
      {title && <p className="mb-1 font-semibold">{title}</p>}
      <div>{children}</div>
    </div>
  );
}
