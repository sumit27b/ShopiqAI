import type { Category, ScoredProduct } from '../../api/types';
import { comparisonAttributeRows } from '../../lib/attributes';
import { formatINR } from '../../lib/format';
import { SourceBadge } from '../ui';

/**
 * Side-by-side view of two or three products: price with source, the score and each factor, then the
 * specification rows defined by the products' categories. Each row is a real table row so screen
 * readers can navigate it. The label column stays in place while the table scrolls sideways on narrow screens.
 */
export function ComparisonTable({ products, categories }: { products: ScoredProduct[]; categories: Category[] }) {
  const factorNames = [...new Set(products.flatMap((product) => product.score.factors.map((factor) => factor.name)))];
  const specs = comparisonAttributeRows(products, categories);

  return (
    <div className="overflow-x-auto rounded-2xl border border-white/80 bg-white/90 shadow-[0_16px_40px_-28px_rgba(28,25,23,0.55)]">
      <table className="w-full min-w-[32rem] border-collapse text-left text-sm">
        <caption className="sr-only">Comparison of {products.length} products</caption>
        <thead>
          <tr className="border-b border-slate-200 bg-slate-50">
            <th scope="col" className="sticky left-0 z-10 w-40 border-r border-slate-200 bg-slate-50 px-4 py-3 font-semibold text-slate-700">
              Product
            </th>
            {products.map((p) => (
              <th scope="col" key={p.id} className="px-4 py-3 align-bottom font-semibold text-slate-900">
                {p.displayName}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          <tr>
            <th scope="row" className="sticky left-0 z-10 border-r border-slate-200 bg-white px-4 py-3 text-left font-medium text-slate-700">
              Best price
            </th>
            {products.map((p) => (
              <td key={p.id} className="px-4 py-3 align-top">
                <p className="font-semibold tabular-nums text-slate-900">{formatINR(p.bestListing.price)}</p>
                <div className="mt-1.5">
                  <SourceBadge label={p.bestListing.sourceLabel} retrievedAt={p.bestListing.retrievedAt} />
                </div>
              </td>
            ))}
          </tr>
          <tr>
            <th scope="row" className="sticky left-0 z-10 border-r border-slate-200 bg-white px-4 py-3 text-left font-medium text-slate-700">
              Value score
            </th>
            {products.map((p) => (
              <td key={p.id} className="px-4 py-3 font-semibold tabular-nums text-slate-900">
                {p.score.total} / 100
              </td>
            ))}
          </tr>
          {factorNames.map((name) => (
            <tr key={name}>
              <th scope="row" className="sticky left-0 z-10 border-r border-slate-200 bg-white px-4 py-3 text-left font-medium text-slate-700">
                {name}
              </th>
              {products.map((p) => {
                const factor = p.score.factors.find((item) => item.name === name);
                return (
                  <td key={p.id} className="px-4 py-3 tabular-nums text-slate-800">
                    {factor?.score ?? '—'}
                    <span className="mt-0.5 block text-xs leading-relaxed text-slate-600">{factor?.explanation}</span>
                  </td>
                );
              })}
            </tr>
          ))}
          {specs.map((row) => (
            <tr key={row.key}>
              <th scope="row" className="sticky left-0 z-10 border-r border-slate-200 bg-white px-4 py-3 text-left font-medium text-slate-700">
                {row.label}
              </th>
              {row.values.map((value, index) => (
                <td key={products[index]?.id ?? index} className="px-4 py-3 text-slate-900">
                  {value}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
