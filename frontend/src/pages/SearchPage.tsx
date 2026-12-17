import { Link, useSearchParams } from 'react-router';
import { search } from '../api/shopiqApi';
import type { ScoredProduct } from '../api/types';
import { ProductCard } from '../components/product';
import { InterpretedQuery, ReviewFlagNotice, SearchForm, SourceStatusBar } from '../components/search';
import { Alert, Card, EmptyState, Spinner } from '../components/ui';
import { useCategories } from '../hooks/CategoriesContext';
import { MAX_COMPARE, useCompareSelection } from '../hooks/CompareSelection';
import { useAsync } from '../hooks/useAsync';
import { findCategory } from '../lib/categories';

/** A budget from the URL is used only if it is a positive number. */
function parseBudget(text: string): number | undefined {
  if (text.trim() === '') return undefined;
  const value = Number(text);
  return Number.isFinite(value) && value > 0 ? value : undefined;
}

function namesById(results: ScoredProduct[]): Map<string, string> {
  return new Map(results.map((product) => [product.id, product.displayName]));
}

/**
 * Search: free text, a category and a budget, then results with value scores, the sources behind them
 * and any uncertain duplicates. The request lives in the URL, so a search can be shared or reloaded.
 */
export function SearchPage() {
  const categories = useCategories();
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const b = params.get('budget') ?? '';
  const budget = parseBudget(b);
  // An unknown category in the URL is ignored, so the backend uses its default.
  const categoryKey = findCategory(categories, params.get('category'))?.key;
  const hasRequest = q !== '' || b !== '';
  const { isSelected, toggle, limitReached, selectedIds } = useCompareSelection();

  const state = useAsync(() => search({ text: q, budget, category: categoryKey }), [q, b, categoryKey], hasRequest);

  function handleSubmit(nextQuery: string, nextBudget: number | undefined, nextCategory: string) {
    const next = new URLSearchParams();
    if (nextQuery) next.set('q', nextQuery);
    if (nextBudget !== undefined) next.set('budget', String(nextBudget));
    if (next.toString() !== '') next.set('category', nextCategory);
    setParams(next);
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Find the right product within your budget</h1>
        <p className="mt-1 text-sm text-slate-600">
          Describe what you need. Results are ranked by a transparent value score, and every price shows where it came from.
        </p>
      </div>

      <Card>
        <SearchForm
          key={`${q}|${b}|${categoryKey ?? ''}`}
          categories={categories}
          initialQuery={q}
          initialBudget={b}
          initialCategory={categoryKey}
          loading={state.status === 'loading'}
          onSubmit={handleSubmit}
        />
      </Card>

      {state.status === 'idle' && (
        <EmptyState title="Try a request">
          <p>For example: "headphones under ₹5,000 for travel, long battery life and comfort".</p>
        </EmptyState>
      )}

      {state.status === 'loading' && (
        <div className="flex items-center gap-3 text-sm text-slate-600">
          <Spinner /> Searching the catalogue…
        </div>
      )}

      {state.status === 'error' && (
        <Alert tone="error" title="Search failed">
          {state.error}
        </Alert>
      )}

      {state.status === 'ready' && (
        <div className="space-y-5">
          <InterpretedQuery query={state.data.interpreted} categories={categories} />
          <SourceStatusBar sources={state.data.sources} warnings={state.data.warnings} />
          <ReviewFlagNotice flags={state.data.reviewFlags} names={namesById(state.data.results)} />

          {state.data.results.length === 0 ? (
            <EmptyState title="No products match this request">
              <p>Try a higher budget or fewer requirements.</p>
            </EmptyState>
          ) : (
            <ul className="grid gap-5 sm:grid-cols-2 xl:grid-cols-3" aria-label="Search results">
              {state.data.results.map((product) => (
                <li key={product.id}>
                  <ProductCard
                    product={product}
                    category={findCategory(categories, product.category)}
                    selected={isSelected(product.id)}
                    onToggleCompare={toggle}
                    compareDisabled={limitReached}
                  />
                </li>
              ))}
            </ul>
          )}

          {selectedIds.length > 0 && (
            <div className="sticky bottom-4 flex items-center justify-between gap-3 rounded-xl bg-slate-900 px-4 py-3 text-white shadow-lg">
              <p className="text-sm">
                {selectedIds.length} of {MAX_COMPARE} selected for comparison
              </p>
              {selectedIds.length >= 2 ? (
                <Link to="/compare" className="rounded-lg bg-white px-3 py-1.5 text-sm font-medium text-slate-900 hover:bg-slate-100">
                  Compare
                </Link>
              ) : (
                <span className="text-sm text-slate-300">Select one more to compare</span>
              )}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
