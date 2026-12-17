import { Link } from 'react-router';
import type { Category, ScoredProduct } from '../../api/types';
import { highlightAttributes } from '../../lib/attributes';
import { formatINR } from '../../lib/format';
import { Badge, Card, ProgressBar, SourceBadge } from '../ui';

export interface ProductCardProps {
  product: ScoredProduct;
  /** The product's category. Its first attributes with values become the card's key specs. */
  category?: Category;
  selected?: boolean;
  /** Undefined hides the compare control entirely. */
  onToggleCompare?: (id: string) => void;
  compareDisabled?: boolean;
}

/**
 * One search result: best price with its source, the value score as a number and a restrained bar,
 * key specs and actions. The price is the focal point; everything else is quieter.
 */
export function ProductCard({
  product,
  category,
  selected = false,
  onToggleCompare,
  compareDisabled = false,
}: ProductCardProps) {
  const { bestListing } = product;
  const checkboxId = `compare-${product.id}`;
  const highlights = highlightAttributes(product, category);
  const compareLocked = compareDisabled && !selected;

  return (
    <Card as="article" className="flex h-full flex-col gap-4 transition-shadow hover:border-slate-300 hover:shadow-md">
      <header className="min-w-0">
        <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{product.brand}</p>
        <h3 className="mt-0.5 line-clamp-2 text-base font-semibold leading-snug text-slate-900">{product.displayName}</h3>
      </header>

      <div className="space-y-2">
        <p className="text-2xl font-semibold tabular-nums text-slate-900">{formatINR(bestListing.price)}</p>
        <SourceBadge label={bestListing.sourceLabel} retrievedAt={bestListing.retrievedAt} />
      </div>

      <div className="space-y-2">
        <div className="flex items-baseline justify-between text-sm">
          <span className="text-slate-600">Value score</span>
          <span className="font-semibold tabular-nums text-slate-900">
            {product.score.total}
            <span className="font-normal text-slate-500"> / 100</span>
          </span>
        </div>
        <ProgressBar value={product.score.total} label={`Value score for ${product.displayName}`} showValue={false} />
      </div>

      {highlights.length > 0 && (
        <ul className="flex flex-wrap gap-1.5" aria-label="Key specifications">
          {highlights.map((highlight) => (
            <li key={highlight.key}>
              <Badge>
                {highlight.label}: {highlight.value}
              </Badge>
            </li>
          ))}
        </ul>
      )}

      {product.score.warnings.length > 0 && (
        <p className="text-xs text-amber-800">{product.score.warnings.length} data gap(s) limit this score.</p>
      )}

      <footer className="mt-auto flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-4">
        <Link
          to={`/products/${encodeURIComponent(product.id)}`}
          className="text-sm font-medium text-indigo-600 underline-offset-4 hover:text-indigo-700 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-indigo-600"
        >
          View details<span className="sr-only"> for {product.displayName}</span>
        </Link>
        {onToggleCompare && (
          <div className="flex items-center gap-2">
            <input
              id={checkboxId}
              type="checkbox"
              className="size-4 rounded border-slate-300 accent-indigo-600 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-indigo-600 disabled:opacity-50"
              checked={selected}
              disabled={compareLocked}
              onChange={() => onToggleCompare(product.id)}
            />
            <label htmlFor={checkboxId} className={`text-sm ${compareLocked ? 'text-slate-400' : 'text-slate-700'}`}>
              Compare
            </label>
          </div>
        )}
      </footer>
    </Card>
  );
}
