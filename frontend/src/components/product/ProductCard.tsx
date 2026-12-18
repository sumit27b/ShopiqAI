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
    <Card
      as="article"
      className={`flex h-full flex-col gap-4 transition duration-200 hover:-translate-y-0.5 hover:shadow-[0_22px_40px_-24px_rgba(15,118,110,0.45)] ${selected ? 'ring-2 ring-teal-600' : ''}`}
    >
      <header className="min-w-0">
        <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-teal-800">{product.brand}</p>
        <h3 className="mt-1 line-clamp-2 font-[family-name:var(--font-display)] text-lg font-semibold leading-snug text-stone-900">
          {product.displayName}
        </h3>
      </header>

      <div className="space-y-2">
        <p className="text-3xl font-semibold tabular-nums tracking-tight text-stone-900">{formatINR(bestListing.price)}</p>
        <SourceBadge label={bestListing.sourceLabel} retrievedAt={bestListing.retrievedAt} />
      </div>

      <div className="space-y-2">
        <div className="flex items-baseline justify-between text-sm">
          <span className="text-stone-500">Value score</span>
          <span className="font-semibold tabular-nums text-stone-900">
            {product.score.total}
            <span className="font-normal text-stone-400"> / 100</span>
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

      <footer className="mt-auto flex flex-wrap items-center justify-between gap-3 border-t border-stone-100 pt-4">
        <Link
          to={`/products/${encodeURIComponent(product.id)}`}
          className="text-sm font-semibold text-teal-800 underline-offset-4 hover:text-teal-950 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700"
        >
          View details<span className="sr-only"> for {product.displayName}</span>
        </Link>
        {onToggleCompare && (
          <div className="flex items-center gap-2">
            <input
              id={checkboxId}
              type="checkbox"
              className="size-4 rounded border-stone-300 accent-teal-700 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 disabled:opacity-50"
              checked={selected}
              disabled={compareLocked}
              onChange={() => onToggleCompare(product.id)}
            />
            <label htmlFor={checkboxId} className={`text-sm ${compareLocked ? 'text-stone-400' : 'text-stone-700'}`}>
              Compare
            </label>
          </div>
        )}
      </footer>
    </Card>
  );
}
