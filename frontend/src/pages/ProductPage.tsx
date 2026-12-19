import { useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { productDetails } from '../api/shopiqApi';
import {
  ListingList,
  ReviewInsightsPanel,
  ScoreBreakdown,
} from '../components/product';
import { Alert, Button, buttonClassName, Card, LoadingState, SourceBadge } from '../components/ui';
import { useCategories } from '../hooks/CategoriesContext';
import { MAX_COMPARE, useCompareSelection } from '../hooks/CompareSelection';
import { useAsync } from '../hooks/useAsync';
import { attributeRows, hasRelevantCategorySpecs } from '../lib/attributes';
import { findCategory } from '../lib/categories';
import { formatINR } from '../lib/format';
import { getLastSearchRequest } from '../lib/searchCache';

function parsePriorities(text: string | null): string[] {
  return (text ?? '')
    .split(',')
    .map((item) => item.trim())
    .filter((item) => item !== '');
}

/** Text link for back-navigation: quiet at rest, clearly underlined on hover and focus. */
const textLinkClass =
  'inline-flex items-center gap-1.5 text-sm font-semibold text-teal-800 underline-offset-4 hover:text-teal-950 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700';

/** One product in full: price and sources, the explainable score, every listing and review themes. */
export function ProductPage() {
  const { id = '' } = useParams();
  const [params] = useSearchParams();
  const categories = useCategories();
  const priorities = parsePriorities(params.get('priorities'));
  const priorityKey = priorities.join(',');
  const state = useAsync(() => productDetails(id, priorities), [id, priorityKey], id !== '');
  const { isSelected, toggle, limitReached } = useCompareSelection();
  const [imageFailed, setImageFailed] = useState(false);

  if (state.status === 'idle' || state.status === 'loading') {
    return <LoadingState>Loading product…</LoadingState>;
  }

  if (state.status === 'error') {
    return (
      <div className="space-y-4">
        <Alert tone="error" title="Product unavailable">
          {state.error}
        </Alert>
        <Link to="/" state={getLastSearchRequest() ?? undefined} className={textLinkClass}>
          Back to search
        </Link>
      </div>
    );
  }

  const { product, insights } = state.data;
  const { bestListing, listings, score } = product;
  const selected = isSelected(product.id);
  const productCategory = findCategory(categories, product.category);
  const showCategorySpecs = hasRelevantCategorySpecs(product, productCategory);
  const specRows = showCategorySpecs ? attributeRows([product], categories) : [];

  return (
    <div className="space-y-6">
      <nav aria-label="Breadcrumb">
        <Link to="/" state={getLastSearchRequest() ?? undefined} className={textLinkClass}>
          <span aria-hidden="true">←</span> Back to search
        </Link>
      </nav>

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_18rem]">
        <div className="min-w-0 space-y-6">
          <Card>
            <header className="flex flex-wrap items-start justify-between gap-4">
              <div className="flex min-w-0 flex-1 flex-wrap items-start gap-4">
                {bestListing.imageUrl && !imageFailed && (
                  <div className="flex size-28 shrink-0 items-center justify-center overflow-hidden rounded-xl border border-stone-200/80 bg-stone-50 p-2">
                    <img
                      src={bestListing.imageUrl}
                      alt={product.displayName}
                      onError={() => setImageFailed(true)}
                      className="max-h-full max-w-full object-contain"
                    />
                  </div>
                )}
                <div className="min-w-0 flex-1">
                  <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-teal-800">{product.brand}</p>
                  <h1 className="mt-1 text-3xl font-semibold text-stone-900">{product.displayName}</h1>
                  <p className="mt-3 text-4xl font-semibold tabular-nums tracking-tight text-stone-900">{formatINR(bestListing.price)}</p>
                  <div className="mt-2 flex flex-wrap items-center gap-2">
                    <SourceBadge label={bestListing.sourceLabel} retrievedAt={bestListing.retrievedAt} />
                    {bestListing.productUrl && /^https?:\/\//i.test(bestListing.productUrl) && (
                      <a
                        href={bestListing.productUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        className={buttonClassName({ size: 'sm', variant: 'secondary' })}
                      >
                        Visit store ↗
                      </a>
                    )}
                  </div>
                </div>
              </div>
              <Button
                variant={selected ? 'secondary' : 'primary'}
                disabled={!selected && limitReached}
                onClick={() => toggle(product.id)}
              >
                {selected ? 'Remove from comparison' : 'Add to comparison'}
              </Button>
            </header>
            {!selected && limitReached && (
              <p className="mt-3 text-xs text-slate-600">
                You can compare up to {MAX_COMPARE} products. Remove one to add this.
              </p>
            )}
          </Card>

          <Card>
            <ScoreBreakdown score={score} />
          </Card>

          <ReviewInsightsPanel insights={insights} />

          <Card>
            <h2 className="text-base font-semibold text-slate-900">Listings within your budget</h2>
            <div className="mt-3">
              <ListingList listings={listings} />
            </div>
          </Card>
        </div>

        <aside aria-label="Specifications" className="self-start lg:sticky lg:top-20">
          <Card>
            <h2 className="text-base font-semibold text-slate-900">Specifications</h2>
            {showCategorySpecs ? (
              <dl className="mt-3 divide-y divide-slate-100 text-sm">
                {specRows.map((row) => (
                  <div key={row.key} className="flex justify-between gap-4 py-2.5">
                    <dt className="text-slate-600">{row.label}</dt>
                    <dd className="text-right font-medium text-slate-900">{row.values[0]}</dd>
                  </div>
                ))}
              </dl>
            ) : (
              <div className="mt-3 space-y-3 text-sm">
                <dl className="divide-y divide-slate-100">
                  <div className="flex justify-between gap-4 py-2.5">
                    <dt className="text-slate-600">Brand</dt>
                    <dd className="text-right font-medium text-slate-900">{product.brand}</dd>
                  </div>
                  <div className="flex justify-between gap-4 py-2.5">
                    <dt className="text-slate-600">Source</dt>
                    <dd className="text-right font-medium text-slate-900">{bestListing.sourceLabel}</dd>
                  </div>
                </dl>
                <p className="text-xs leading-relaxed text-slate-500">
                  Category-specific specifications are not available for this live listing. Check the seller&apos;s store page for full details.
                </p>
              </div>
            )}
          </Card>
        </aside>
      </div>
    </div>
  );
}
