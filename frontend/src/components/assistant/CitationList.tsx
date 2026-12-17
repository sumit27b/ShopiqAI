import type { Citation } from '../../api/types';

/** Sources the answer drew on. Numbers match the [n] markers in the text. */
export function CitationList({ citations }: { citations: Citation[] }) {
  if (citations.length === 0) return null;
  return (
    <div className="mt-3 border-t border-slate-200 pt-2">
      <p className="text-xs font-semibold text-slate-600">Sources</p>
      <ol className="mt-1 space-y-1.5">
        {citations.map((c) => (
          <li key={c.number} className="text-xs text-slate-600">
            <span className="font-medium text-slate-800">
              [{c.number}] {c.docTitle}
            </span>{' '}
            <span className="text-slate-500">
              · {c.section} · {c.sourcePath}
            </span>
          </li>
        ))}
      </ol>
    </div>
  );
}
