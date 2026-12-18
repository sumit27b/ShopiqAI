import type { ReactNode } from 'react';

/** Shown when a list or result is legitimately empty: one line of copy and, where possible, one next step. */
export function EmptyState({ title, children, action }: { title: string; children?: ReactNode; action?: ReactNode }) {
  return (
    <div className="rounded-3xl border border-dashed border-teal-200/80 bg-white/70 px-6 py-14 text-center shadow-[0_16px_40px_-28px_rgba(15,118,110,0.45)]">
      <p className="font-[family-name:var(--font-display)] text-2xl font-semibold tracking-tight text-stone-900">{title}</p>
      {children && <div className="mx-auto mt-2 max-w-md text-sm leading-6 text-stone-600">{children}</div>}
      {action && <div className="mt-5 flex justify-center">{action}</div>}
    </div>
  );
}
