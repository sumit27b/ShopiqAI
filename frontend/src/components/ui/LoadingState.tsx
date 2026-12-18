import type { ReactNode } from 'react';
import { Spinner } from './Spinner';

/** Calm, centred loading line: a small spinner and one short sentence. */
export function LoadingState({ children }: { children: ReactNode }) {
  return (
    <div className="flex items-center justify-center gap-2.5 rounded-2xl border border-white/70 bg-white/70 py-10 text-sm text-stone-600 shadow-sm">
      <Spinner />
      <span>{children}</span>
    </div>
  );
}
