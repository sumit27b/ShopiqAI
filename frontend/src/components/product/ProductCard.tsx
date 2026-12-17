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

/** One search result: best price with its source, the value score, key specs and actions. */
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

  return (
    <Card as="article" className="flex h-full flex-col gap-4">
      <header className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{product.brand}</p>
          <h3 className="truncate text-lg font-semibold text-slate-900">{product.displayName}</h3>
        </div>
        <Badge tone={product.score.total >= 70 ? 'success' : 'neutral'}>Value {product.score.total}</Badge>
      </header>

      <div className="space-y-1">
        <p className="text-2xl font-bold tabular-nums">{formatINR(bestListing.price)}</p>
        <SourceBadge label={bestListing.sourceLabel} retrievedAt={bestListing.retrievedAt} />
      </div>

      <ProgressBar value={product.score.total} label={`Value score for ${product.displayName}`} showValue={false} />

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

      <footer className="mt-auto flex flex-wrap items-center justify-between gap-3 pt-2">
        <Link
          to={`/products/${encodeURIComponent(product.id)}`}
          className="text-sm font-medium text-indigo-700 hover:text-indigo-500 focus-visible:outline-2 focus-visible:outline-indigo-500"
        >
          View details<span className="sr-only"> for {product.displayName}</span>
        </Link>
        {onToggleCompare && (
          <div className="flex items-center gap-2">
            <input
              id={checkboxId}
              type="checkbox"
              className="size-4 rounded border-slate-300 text-indigo-600 focus-visible:outline-2 focus-visible:outline-indigo-500 disabled:opacity-50"
              checked={selected}
              disabled={compareDisabled && !selected}
              onChange={() => onToggleCompare(product.id)}
            />
            <label htmlFor={checkboxId} className="text-sm text-slate-700">
              Compare
            </label>
          </div>
        )}
      </footer>
    </Card>
  );
}
