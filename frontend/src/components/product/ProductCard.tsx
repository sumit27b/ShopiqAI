import { useState } from 'react';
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
  const [imageFailed, setImageFailed] = useState(false);
  const imageUrl = !imageFailed ? bestListing.imageUrl : null;

  return (
    <Card
      as="article"
      className={`group flex h-full flex-col gap-2.5 p-4 transition-all duration-300 hover:-translate-y-1 hover:border-teal-300/80 hover:shadow-[0_20px_40px_-20px_rgba(15,118,110,0.38)] ${selected ? 'ring-2 ring-teal-600' : ''}`}
    >
      {imageUrl && (
        <div className="relative flex h-32 w-full items-center justify-center overflow-hidden rounded-xl border border-stone-100 bg-gradient-to-b from-stone-50 to-white p-2.5">
          <img
            src={imageUrl}
            alt={product.displayName}
            loading="lazy"
            onError={() => setImageFailed(true)}
            className="max-h-full max-w-full object-contain transition-transform duration-300 ease-out group-hover:scale-105"
          />
          <span className="absolute right-2 top-2 rounded-full border border-white/80 bg-white/90 px-2 py-0.5 text-[11px] font-semibold tabular-nums text-teal-800 shadow-sm backdrop-blur-sm">
            {product.score.total}/100
          </span>
        </div>
      )}
      <header className="min-w-0">
        <p className="text-[10px] font-semibold uppercase tracking-[0.16em] text-teal-800">{product.brand}</p>
        <h3 className="mt-0.5 line-clamp-2 font-[family-name:var(--font-display)] text-base font-semibold leading-snug text-stone-900">
          {product.displayName}
        </h3>
      </header>

      <div className="space-y-1.5">
        <p className="text-2xl font-semibold tabular-nums tracking-tight text-stone-900">{formatINR(bestListing.price)}</p>
        <SourceBadge label={bestListing.sourceLabel} retrievedAt={bestListing.retrievedAt} />
      </div>

      <div className="space-y-1.5">
        <div className="flex items-baseline justify-between text-xs">
          <span className="text-stone-500">Value score</span>
          <span className="font-semibold tabular-nums text-stone-900">
            {product.score.total}
            <span className="font-normal text-stone-400"> / 100</span>
          </span>
        </div>
        <ProgressBar value={product.score.total} label={`Value score for ${product.displayName}`} showValue={false} />
      </div>

      {highlights.length > 0 && (
        <ul className="flex flex-wrap gap-1" aria-label="Key specifications">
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
        <p className="text-[11px] text-amber-800">{product.score.warnings.length} data gap(s) limit this score.</p>
      )}

      <footer className="mt-auto flex flex-wrap items-center justify-between gap-2 border-t border-stone-100 pt-2.5">
        <div className="flex items-center gap-3">
          <Link
            to={`/products/${encodeURIComponent(product.id)}`}
            className="group/link inline-flex items-center gap-1 text-sm font-semibold text-teal-800 underline-offset-4 hover:text-teal-950 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700"
          >
            View details
            <span aria-hidden="true" className="transition-transform duration-200 group-hover/link:translate-x-0.5">
              →
            </span>
            <span className="sr-only"> for {product.displayName}</span>
          </Link>
          {bestListing.productUrl && /^https?:\/\//i.test(bestListing.productUrl) && (
            <a
              href={bestListing.productUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="text-xs font-medium text-stone-500 underline-offset-4 hover:text-teal-800 hover:underline"
            >
              Store ↗
            </a>
          )}
        </div>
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
