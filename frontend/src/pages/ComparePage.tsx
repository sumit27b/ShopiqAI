import { Link } from 'react-router';
import { compareProducts } from '../api/shopiqApi';
import { ComparisonTable } from '../components/product';
import { Alert, Button, buttonClassName, EmptyState, LoadingState } from '../components/ui';
import { useCategories } from '../hooks/CategoriesContext';
import { useCompareSelection } from '../hooks/CompareSelection';
import { useAsync } from '../hooks/useAsync';

/** Side-by-side view of the products selected on the search page. */
export function ComparePage() {
  const categories = useCategories();
  const { selectedIds, clear } = useCompareSelection();
  const ready = selectedIds.length >= 2;
  const idKey = selectedIds.join(',');
  const state = useAsync(() => compareProducts(selectedIds), [idKey], ready);

  if (!ready) {
    return (
      <EmptyState
        title="Select two or three products to compare"
        action={
          <Link to="/" className={buttonClassName({ variant: 'primary' })}>
            Go to search
          </Link>
        }
      >
        <p>Tick "Compare" on the search results, then come back here.</p>
      </EmptyState>
    );
  }

  return (
    <div className="space-y-6">
      <header className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-teal-800">Side by side</p>
          <h1 className="mt-2 text-4xl font-semibold text-stone-900">Compare</h1>
          <p className="mt-2 text-sm text-stone-600">Prices, value score and specifications side by side.</p>
        </div>
        <Button variant="secondary" size="sm" onClick={clear}>
          Clear selection
        </Button>
      </header>

      {(state.status === 'idle' || state.status === 'loading') && <LoadingState>Comparing…</LoadingState>}

      {state.status === 'error' && (
        <Alert tone="error" title="Comparison failed">
          {state.error}
        </Alert>
      )}

      {state.status === 'ready' && (
        <div className="space-y-4">
          {state.data.missingIds.length > 0 && (
            <Alert tone="warning">No longer available: {state.data.missingIds.join(', ')}.</Alert>
          )}
          <ComparisonTable products={state.data.products} categories={categories} />
        </div>
      )}
    </div>
  );
}
