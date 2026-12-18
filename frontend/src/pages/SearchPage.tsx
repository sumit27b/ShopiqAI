import { useMemo, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { aiSearch } from '../api/shopiqApi';
import type { ScoredProduct, SearchResponse } from '../api/types';
import { AssistantPanel } from '../components/assistant';
import { ProductCard } from '../components/product';
import { AiSummary, InterpretedQuery, ReviewFlagNotice, SearchForm, SourceStatusBar } from '../components/search';
import { Alert, Badge, buttonClassName, Card, EmptyState, LoadingState } from '../components/ui';
import { useCategories } from '../hooks/CategoriesContext';
import { MAX_COMPARE, useCompareSelection } from '../hooks/CompareSelection';
import { type AsyncState, useAsync } from '../hooks/useAsync';
import { findCategory } from '../lib/categories';
import { formatINR } from '../lib/format';

type SortMode = 'score' | 'price-asc' | 'price-desc';

const QUICK_SEARCHES = [
  { label: 'ANC headphones under ₹5,000', query: 'ANC headphones', budget: 5000 },
  { label: 'Sony WH-1000XM5', query: 'Sony WH-1000XM5' },
  { label: 'Wireless earbuds under ₹3,000', query: 'wireless earbuds', budget: 3000 },
  { label: 'Mechanical keyboard', query: 'mechanical keyboard' },
  { label: '4K monitor', query: '4K monitor' },
];

/** A budget from the URL is used only if it is a positive number. */
function parseBudget(text: string): number | undefined {
  if (text.trim() === '') return undefined;
  const value = Number(text);
  return Number.isFinite(value) && value > 0 ? value : undefined;
}

/** The request as typed: free text, budget text and category. Carried in router state, not the URL. */
interface RequestState {
  q: string;
  budget: string;
  category: string | null;
}

function readRequest(state: unknown): RequestState {
  const s = (state ?? {}) as Record<string, unknown>;
  return {
    q: typeof s.q === 'string' ? s.q : '',
    budget: typeof s.budget === 'string' ? s.budget : '',
    category: typeof s.category === 'string' ? s.category : null,
  };
}

function namesById(results: ScoredProduct[]): Map<string, string> {
  return new Map(results.map((product) => [product.id, product.displayName]));
}

/**
 * Search: free text, a category and a budget, then results with value scores, the sources behind them
 * and any uncertain duplicates. The request lives in the router state, so the address bar stays `/` and a
 * reload of the same tab repeats the search.
 */
export function SearchPage() {
  const categories = useCategories();
  const navigate = useNavigate();
  const request = readRequest(useLocation().state);
  const q = request.q;
  const b = request.budget;
  const budget = parseBudget(b);
  // An unknown category is ignored, so the backend uses its default.
  const categoryKey = findCategory(categories, request.category)?.key;
  const hasRequest = q !== '' || b !== '';
  const { isSelected, toggle, limitReached, selectedIds } = useCompareSelection();
  const [sortMode, setSortMode] = useState<SortMode>('score');

  const aiState = useAsync(() => aiSearch({ text: q, budget, category: categoryKey }), [q, b, categoryKey], hasRequest);
  // The page works with the plain search results; the AI reading and summary are shown alongside them.
  const state = useMemo<AsyncState<SearchResponse>>(
    () => (aiState.status === 'ready' ? { status: 'ready', data: aiState.data.search } : aiState),
    [aiState],
  );

  // What the assistant should answer about: the request and the results on screen, best first.
  const assistantContext = useMemo(() => {
    if (state.status !== 'ready') return undefined;
    return {
      query: q,
      category: categoryKey,
      minBudget: state.data.interpreted.minBudget,
      budget: state.data.interpreted.budget,
      products: state.data.results.slice(0, 6).map((product) => ({
        id: product.id,
        name: product.displayName,
        price: product.bestListing.price,
        score: product.score.total,
      })),
    };
  }, [state, q, categoryKey]);

  const sortedResults = useMemo(() => {
    if (state.status !== 'ready') return [];
    const items = [...state.data.results];
    if (sortMode === 'price-asc') {
      items.sort((a, b) => a.bestListing.price - b.bestListing.price);
    } else if (sortMode === 'price-desc') {
      items.sort((a, b) => b.bestListing.price - a.bestListing.price);
    }
    return items;
  }, [state, sortMode]);

  const dashboardStats = useMemo(() => {
    if (state.status !== 'ready' || state.data.results.length === 0) return null;
    const prices = state.data.results.map((r) => r.bestListing.price);
    const scores = state.data.results.map((r) => r.score.total);
    const liveListings = state.data.sources
      .filter((s) => s.name !== 'sample' && s.status === 'OK')
      .reduce((sum, s) => sum + s.listingCount, 0);
    return {
      totalResults: state.data.results.length,
      liveListings,
      lowestPrice: Math.min(...prices),
      bestScore: Math.max(...scores),
    };
  }, [state]);

  function handleSubmit(nextQuery: string, nextBudget: number | undefined, nextCategory: string) {
    const next: RequestState = {
      q: nextQuery,
      budget: nextBudget === undefined ? '' : String(nextBudget),
      category: nextCategory,
    };
    navigate('/', { state: next });
  }

  return (
    <div className="space-y-6">
      <section className="relative overflow-hidden rounded-3xl border border-white/70 bg-white/65 px-6 py-7 shadow-[0_24px_50px_-32px_rgba(15,118,110,0.55)] sm:px-8">
        <div aria-hidden="true" className="pointer-events-none absolute -right-8 -top-16 size-48 rounded-full bg-teal-300/40 blur-3xl" />
        <div aria-hidden="true" className="pointer-events-none absolute -bottom-20 left-8 size-40 rounded-full bg-amber-200/70 blur-3xl" />
        <div className="relative max-w-2xl">
          <div className="flex flex-wrap items-center gap-2">
            <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-teal-800">Shop within budget</p>
            <Badge tone="info">Live Serper API</Badge>
          </div>
          <h1 className="mt-2 text-4xl font-semibold text-stone-900 sm:text-[2.75rem] sm:leading-none">
            Pick the product that fits.
          </h1>
          <p className="mt-3 text-sm leading-6 text-stone-600">
            Search live Google Shopping results, compare prices across stores, and see why each pick scored the way it did.
          </p>
        </div>
      </section>

      <Card className="space-y-4">
        <SearchForm
          categories={categories}
          initialQuery={q}
          initialBudget={b}
          initialCategory={categoryKey}
          loading={state.status === 'loading'}
          onSubmit={handleSubmit}
        />
        <div className="flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3">
          <span className="text-xs font-semibold uppercase tracking-wide text-stone-500">Try</span>
          {QUICK_SEARCHES.map((item) => (
            <button
              key={item.label}
              type="button"
              onClick={() => handleSubmit(item.query, item.budget, categoryKey ?? categories[0]?.key ?? 'headphones')}
              className="rounded-full border border-stone-200 bg-white px-3 py-1.5 text-xs font-medium text-stone-700 shadow-sm transition-colors hover:border-teal-300 hover:bg-teal-50 hover:text-teal-900"
            >
              {item.label}
            </button>
          ))}
        </div>
      </Card>

      {state.status === 'idle' && (
        <EmptyState title="Try a request">
          <p>Enter any product name or click a quick-search chip above to fetch live listings from Serper.</p>
        </EmptyState>
      )}

      {state.status === 'loading' && <LoadingState>Searching live stores via Serper API…</LoadingState>}

      {state.status === 'error' && (
        <Alert tone="error" title="Search failed">
          {state.error}
        </Alert>
      )}

      {state.status === 'ready' && (
        <div className="space-y-5">
          {aiState.status === 'ready' && (
            <AiSummary
              summary={aiState.data.summary}
              understoodBy={aiState.data.understoodBy}
              summarizedBy={aiState.data.summarizedBy}
              aiAvailable={aiState.data.aiAvailable}
            />
          )}
          {dashboardStats && (
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
              <Card className="border-t-4 border-t-teal-600 p-4">
                <p className="text-xs font-medium text-stone-500">Products found</p>
                <p className="mt-1 font-[family-name:var(--font-display)] text-3xl font-semibold tabular-nums text-stone-900">
                  {dashboardStats.totalResults}
                </p>
              </Card>
              <Card className="border-t-4 border-t-emerald-500 p-4">
                <p className="text-xs font-medium text-stone-500">Live Serper listings</p>
                <p className="mt-1 font-[family-name:var(--font-display)] text-3xl font-semibold tabular-nums text-teal-800">
                  {dashboardStats.liveListings}
                </p>
              </Card>
              <Card className="border-t-4 border-t-amber-400 p-4">
                <p className="text-xs font-medium text-stone-500">Lowest price</p>
                <p className="mt-1 font-[family-name:var(--font-display)] text-3xl font-semibold tabular-nums text-stone-900">
                  {formatINR(dashboardStats.lowestPrice)}
                </p>
              </Card>
              <Card className="border-t-4 border-t-stone-800 p-4">
                <p className="text-xs font-medium text-stone-500">Top value score</p>
                <p className="mt-1 font-[family-name:var(--font-display)] text-3xl font-semibold tabular-nums text-stone-900">
                  {dashboardStats.bestScore}
                  <span className="text-base font-normal text-stone-400"> / 100</span>
                </p>
              </Card>
            </div>
          )}

          <div className="flex flex-wrap items-center justify-between gap-3">
            <InterpretedQuery query={state.data.interpreted} categories={categories} />
            {state.data.results.length > 1 && (
              <div className="flex items-center gap-2">
                <label htmlFor="sort-results" className="text-xs font-medium text-stone-600">
                  Sort by
                </label>
                <select
                  id="sort-results"
                  value={sortMode}
                  onChange={(e) => setSortMode(e.target.value as SortMode)}
                  className="h-9 rounded-full border border-stone-200 bg-white px-3 text-xs font-medium text-stone-800 shadow-sm focus:border-teal-600 focus:outline-none"
                >
                  <option value="score">Value score</option>
                  <option value="price-asc">Price: Low to High</option>
                  <option value="price-desc">Price: High to Low</option>
                </select>
              </div>
            )}
          </div>

          <SourceStatusBar sources={state.data.sources} warnings={state.data.warnings} />
          <ReviewFlagNotice flags={state.data.reviewFlags} names={namesById(state.data.results)} />

          {sortedResults.length === 0 ? (
            <EmptyState title="No products match this request">
              <p>Try a higher budget or a broader product query.</p>
            </EmptyState>
          ) : (
            <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3" aria-label="Search results">
              {sortedResults.map((product) => (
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
            <div className="sticky bottom-4 z-20 flex items-center justify-between gap-3 rounded-full border border-white/80 bg-stone-900 px-5 py-3 text-white shadow-xl shadow-stone-900/20">
              <p className="text-sm font-medium">
                {selectedIds.length} of {MAX_COMPARE} selected for comparison
              </p>
              {selectedIds.length >= 2 ? (
                <Link to="/compare" className={buttonClassName({ size: 'sm', variant: 'secondary' })}>
                  Compare
                </Link>
              ) : (
                <span className="text-sm text-stone-300">Select one more to compare</span>
              )}
            </div>
          )}
        </div>
      )}

      <AssistantPanel
        category={categoryKey}
        selectedIds={selectedIds}
        context={assistantContext}
      />
    </div>
  );
}
