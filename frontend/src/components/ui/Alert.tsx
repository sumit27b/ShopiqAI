import type { ReactNode } from 'react';

export type AlertTone = 'info' | 'warning' | 'error';

/** Soft tint with a strong left edge. The title carries the meaning, so colour is never the only cue. */
const tones: Record<AlertTone, string> = {
  info: 'border-indigo-200 border-l-indigo-500 bg-indigo-50 text-indigo-950',
  warning: 'border-amber-200 border-l-amber-500 bg-amber-50 text-amber-950',
  error: 'border-rose-200 border-l-rose-500 bg-rose-50 text-rose-950',
};

/**
 * Message block. Errors use role="alert" so they are announced at once; other tones are polite.
 */
export function Alert({ tone = 'info', title, children }: { tone?: AlertTone; title?: string; children: ReactNode }) {
  return (
    <div role={tone === 'error' ? 'alert' : 'status'} className={`rounded-lg border border-l-4 px-4 py-3 text-sm ${tones[tone]}`}>
      {title && <p className="mb-1 font-semibold">{title}</p>}
      <div>{children}</div>
    </div>
  );
}
