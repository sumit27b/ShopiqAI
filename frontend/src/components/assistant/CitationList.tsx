import type { Citation } from '../../api/types';

/** Sources the answer drew on, as quiet chips. Numbers match the [n] markers in the text. */
export function CitationList({ citations }: { citations: Citation[] }) {
  if (citations.length === 0) return null;
  return (
    <div className="mt-3 border-t border-slate-200 pt-2.5">
      <p className="text-xs font-semibold text-slate-600">Sources</p>
      <ol className="mt-1.5 flex flex-wrap gap-1.5">
        {citations.map((c) => (
          <li
            key={c.number}
            className="max-w-full rounded-md bg-white px-2 py-1 text-xs leading-snug text-slate-700 ring-1 ring-inset ring-slate-200"
          >
            <span className="font-medium text-slate-900">
              [{c.number}] {c.docTitle}
            </span>
            <span className="block text-slate-600">
              {c.section} · {c.sourcePath}
            </span>
          </li>
        ))}
      </ol>
    </div>
  );
}
