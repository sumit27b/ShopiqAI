import { Link, useParams, useSearchParams } from 'react-router';
import { productDetails } from '../api/shopiqApi';
import {
  ListingList,
  ReviewInsightsPanel,
  ScoreBreakdown,
} from '../components/product';
import { Alert, Button, Card, SourceBadge, Spinner } from '../components/ui';
import { useCategories } from '../hooks/CategoriesContext';
import { MAX_COMPARE, useCompareSelection } from '../hooks/CompareSelection';
import { useAsync } from '../hooks/useAsync';
import { attributeRows } from '../lib/attributes';
import { findCategory } from '../lib/categories';
import { formatINR } from '../lib/format';

function parsePriorities(text: string | null): string[] {
  return (text ?? '')
    .split(',')
    .map((item) => item.trim())
    .filter((item) => item !== '');
}

/** One product in full: price and sources, the explainable score, every listing and review themes. */
export function ProductPage() {
  const { id = '' } = useParams();
  const [params] = useSearchParams();
  const categories = useCategories();
  const priorities = parsePriorities(params.get('priorities'));
  const priorityKey = priorities.join(',');
  const state = useAsync(() => productDetails(id, priorities), [id, priorityKey], id !== '');
  const { isSelected, toggle, limitReached } = useCompareSelection();

  if (state.status === 'idle' || state.status === 'loading') {
    return (
      <div className="flex items-center gap-3 text-sm text-slate-600">
        <Spinner /> Loading product…
      </div>
    );
  }

  if (state.status === 'error') {
    return (
      <div className="space-y-4">
        <Alert tone="error" title="Product unavailable">
          {state.error}
        </Alert>
        <Link to="/" className="text-sm font-medium text-indigo-700 hover:text-indigo-500">
          Back to search
        </Link>
      </div>
    );
  }

  const { product, insights } = state.data;
  const { bestListing, listings, score } = product;
  const selected = isSelected(product.id);
  const hasCategory = findCategory(categories, product.category) !== undefined;
  const specRows = attributeRows([product], categories);

  return (
    <div className="space-y-6">
      <nav aria-label="Breadcrumb">
        <Link to="/" className="text-sm font-medium text-indigo-700 hover:text-indigo-500">
          ← Back to search
        </Link>
      </nav>

      <div className="grid gap-6 lg:grid-cols-[1fr_18rem]">
        <div className="min-w-0 space-y-6">
          <Card>
            <header className="flex flex-wrap items-start justify-between gap-4">
              <div className="min-w-0">
                <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{product.brand}</p>
                <h1 className="text-2xl font-bold tracking-tight text-slate-900">{product.displayName}</h1>
                <p className="mt-2 text-3xl font-bold tabular-nums">{formatINR(bestListing.price)}</p>
                <div className="mt-1">
                  <SourceBadge label={bestListing.sourceLabel} retrievedAt={bestListing.retrievedAt} />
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
              <p className="mt-3 text-xs text-slate-500">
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
            <div className="mt-2">
              <ListingList listings={listings} />
            </div>
          </Card>
        </div>

        <aside aria-label="Specifications">
          <Card>
            <h2 className="text-base font-semibold text-slate-900">Specifications</h2>
            {hasCategory ? (
              <dl className="mt-3 divide-y divide-slate-100 text-sm">
                {specRows.map((row) => (
                  <div key={row.key} className="flex justify-between gap-4 py-2">
                    <dt className="text-slate-600">{row.label}</dt>
                    <dd className="text-right font-medium text-slate-900">{row.values[0]}</dd>
                  </div>
                ))}
              </dl>
            ) : (
              <p className="mt-3 text-sm text-slate-600">Specifications are not available for this category.</p>
            )}
          </Card>
        </aside>
      </div>
    </div>
  );
}
