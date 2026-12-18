import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { aiSearch } from '../api/shopiqApi';
import type { ScoredProduct, SearchResponse } from '../api/types';
import { AssistantPanel } from '../components/assistant';
import { ProductCard } from '../components/product';
import { AiSummary, InterpretedQuery, ReviewFlagNotice, SearchForm, SourceStatusBar } from '../components/search';
import { Alert, Badge, buttonClassName, EmptyState, LoadingState } from '../components/ui';
import { useCategories } from '../hooks/CategoriesContext';
import { MAX_COMPARE, useCompareSelection } from '../hooks/CompareSelection';
import { type AsyncState, useAsync } from '../hooks/useAsync';
import { findCategory } from '../lib/categories';
import { formatINR } from '../lib/format';
import {
  clearSearchCache,
  consumePageReload,
  getCachedSearch,
  getLastSearchRequest,
  makeSearchCacheKey,
  setCachedSearch,
  setLastSearchRequest,
} from '../lib/searchCache';

type SortMode = 'score' | 'price-asc' | 'price-desc';
const PAGE_SIZES = [9, 12, 18, 24] as const;

function storeNameOf(product: ScoredProduct): string {
  const match = /\(([^()]+)\)\s*$/.exec(product.bestListing.title);
  if (match?.[1]) return match[1].trim();
  return product.bestListing.sourceLabel;
}

function pageRange(current: number, total: number): Array<number | 'ellipsis'> {
  if (total <= 7) {
    return Array.from({ length: total }, (_, i) => i + 1);
  }
  const pages: Array<number | 'ellipsis'> = [1];
  const start = Math.max(2, current - 1);
  const end = Math.min(total - 1, current + 1);
  if (start > 2) pages.push('ellipsis');
  for (let p = start; p <= end; p++) pages.push(p);
  if (end < total - 1) pages.push('ellipsis');
  pages.push(total);
  return pages;
}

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
  const [clearingReload, setClearingReload] = useState(() => consumePageReload());
  const locationState = readRequest(useLocation().state);
  const effectiveRequest = clearingReload ? { q: '', budget: '', category: null } : (locationState.q || locationState.budget ? locationState : getLastSearchRequest() ?? locationState);
  const q = effectiveRequest.q;
  const b = effectiveRequest.budget;
  const budget = parseBudget(b);
  // An unknown category is ignored, so the backend uses its default.
  const categoryKey = findCategory(categories, effectiveRequest.category)?.key;
  const hasRequest = q !== '' || b !== '';
  const { isSelected, toggle, limitReached, selectedIds } = useCompareSelection();
  const [sortMode, setSortMode] = useState<SortMode>('score');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState<number>(9);
  const [maxPriceFilter, setMaxPriceFilter] = useState<number | null>(null);
  const [minScoreFilter, setMinScoreFilter] = useState<number>(0);
  const [selectedStores, setSelectedStores] = useState<string[]>([]);
  const [selectedBrands, setSelectedBrands] = useState<string[]>([]);
  const [onlyWithImages, setOnlyWithImages] = useState(false);
  const resultsTopRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!clearingReload) return;
    clearSearchCache();
    setClearingReload(false);
    navigate('/', { replace: true, state: null });
  }, [clearingReload, navigate]);

  const cacheKey = makeSearchCacheKey(q, budget, categoryKey);
  useEffect(() => {
    setPage(1);
    setMaxPriceFilter(null);
    setMinScoreFilter(0);
    setSelectedStores([]);
    setSelectedBrands([]);
    setOnlyWithImages(false);
  }, [cacheKey]);

  useEffect(() => {
    setPage(1);
  }, [sortMode, pageSize, maxPriceFilter, minScoreFilter, selectedStores, selectedBrands, onlyWithImages]);
  const aiState = useAsync(
    async () => {
      const cached = getCachedSearch(cacheKey);
      if (cached) return cached;
      const fresh = await aiSearch({ text: q, budget, category: categoryKey });
      setCachedSearch(cacheKey, fresh);
      return fresh;
    },
    [q, b, categoryKey, cacheKey],
    hasRequest,
  );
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

  const filterMeta = useMemo(() => {
    if (state.status !== 'ready' || state.data.results.length === 0) {
      return { minPrice: 0, maxPrice: 0, stores: [] as Array<[string, number]>, brands: [] as Array<[string, number]> };
    }
    let minPrice = Infinity;
    let maxPrice = 0;
    const storeCounts = new Map<string, number>();
    const brandCounts = new Map<string, number>();
    for (const p of state.data.results) {
      minPrice = Math.min(minPrice, p.bestListing.price);
      maxPrice = Math.max(maxPrice, p.bestListing.price);
      const store = storeNameOf(p);
      storeCounts.set(store, (storeCounts.get(store) ?? 0) + 1);
      if (p.brand) {
        brandCounts.set(p.brand, (brandCounts.get(p.brand) ?? 0) + 1);
      }
    }
    return {
      minPrice: Number.isFinite(minPrice) ? Math.floor(minPrice) : 0,
      maxPrice: Math.ceil(maxPrice),
      stores: [...storeCounts.entries()].sort((a, b) => b[1] - a[1]).slice(0, 8),
      brands: [...brandCounts.entries()].sort((a, b) => b[1] - a[1]).slice(0, 8),
    };
  }, [state]);

  const sortedResults = useMemo(() => {
    if (state.status !== 'ready') return [];
    const items = state.data.results.filter((p) => {
      if (maxPriceFilter !== null && p.bestListing.price > maxPriceFilter) return false;
      if (minScoreFilter > 0 && p.score.total < minScoreFilter) return false;
      if (selectedStores.length > 0 && !selectedStores.includes(storeNameOf(p))) return false;
      if (selectedBrands.length > 0 && !selectedBrands.includes(p.brand)) return false;
      if (onlyWithImages && !p.bestListing.imageUrl) return false;
      return true;
    });
    if (sortMode === 'price-asc') {
      items.sort((a, b) => a.bestListing.price - b.bestListing.price);
    } else if (sortMode === 'price-desc') {
      items.sort((a, b) => b.bestListing.price - a.bestListing.price);
    }
    return items;
  }, [state, sortMode, maxPriceFilter, minScoreFilter, selectedStores, selectedBrands, onlyWithImages]);

  const activeFilterCount =
    (maxPriceFilter !== null ? 1 : 0) +
    (minScoreFilter > 0 ? 1 : 0) +
    selectedStores.length +
    selectedBrands.length +
    (onlyWithImages ? 1 : 0);

  function resetFilters() {
    setMaxPriceFilter(null);
    setMinScoreFilter(0);
    setSelectedStores([]);
    setSelectedBrands([]);
    setOnlyWithImages(false);
  }

  function toggleValue(list: string[], value: string): string[] {
    return list.includes(value) ? list.filter((item) => item !== value) : [...list, value];
  }

  const totalResults = sortedResults.length;
  const totalPages = Math.max(1, Math.ceil(totalResults / pageSize));
  const safePage = Math.min(page, totalPages);
  const startIndex = (safePage - 1) * pageSize;
  const endIndex = Math.min(startIndex + pageSize, totalResults);
  const pagedResults = useMemo(
    () => sortedResults.slice(startIndex, endIndex),
    [sortedResults, startIndex, endIndex],
  );

  function goToPage(nextPage: number) {
    const clamped = Math.max(1, Math.min(totalPages, nextPage));
    setPage(clamped);
    resultsTopRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
  }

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
    setLastSearchRequest(next);
    navigate('/', { state: next });
  }

  return (
    <div className="space-y-5">
      <section className="relative overflow-hidden rounded-3xl border border-white/80 bg-gradient-to-br from-white/90 via-white/80 to-teal-50/50 p-5 shadow-[0_20px_50px_-30px_rgba(15,118,110,0.45)] backdrop-blur-md sm:p-6">
        <div aria-hidden="true" className="pointer-events-none absolute -right-10 -top-16 size-48 rounded-full bg-teal-300/30 blur-3xl" />
        <div aria-hidden="true" className="pointer-events-none absolute -bottom-20 left-10 size-40 rounded-full bg-amber-200/50 blur-3xl" />

        <div className="relative space-y-4">
          <div className="flex flex-wrap items-end justify-between gap-3 border-b border-stone-200/60 pb-4">
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <p className="text-[10px] font-semibold uppercase tracking-[0.2em] text-teal-800">Shop within budget</p>
                <Badge tone="info">Live Serper API</Badge>
              </div>
              <h1 className="mt-1 text-2xl font-semibold text-stone-900 sm:text-3xl sm:leading-tight">
                Pick the product that fits.
              </h1>
            </div>
            <p className="max-w-sm text-xs leading-5 text-stone-600">
              Live store results, transparent value scores, and an advisor to spot trade-offs before you buy.
            </p>
          </div>

          <SearchForm
            categories={categories}
            initialQuery={q}
            initialBudget={b}
            initialCategory={categoryKey}
            loading={state.status === 'loading'}
            onSubmit={handleSubmit}
          />

          <div className="flex flex-wrap items-center gap-1.5 pt-1">
            <span className="text-[11px] font-semibold uppercase tracking-wide text-stone-400">Try</span>
            {QUICK_SEARCHES.map((item) => (
              <button
                key={item.label}
                type="button"
                onClick={() => handleSubmit(item.query, item.budget, categoryKey ?? categories[0]?.key ?? 'headphones')}
                className="rounded-full border border-stone-200/80 bg-white/80 px-2.5 py-1 text-[11px] font-medium text-stone-700 transition-all hover:border-teal-300 hover:bg-teal-50/80 hover:text-teal-900"
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>
      </section>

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
            <div className="grid grid-cols-2 divide-y divide-stone-200/60 overflow-hidden rounded-2xl border border-white/80 bg-white/75 shadow-sm backdrop-blur-sm sm:grid-cols-4 sm:divide-x sm:divide-y-0">
              <div className="flex items-center justify-between gap-2 bg-gradient-to-r from-teal-50/50 to-transparent px-4 py-2.5">
                <div>
                  <p className="text-[10px] font-semibold uppercase tracking-wider text-teal-800">Products</p>
                  <p className="font-[family-name:var(--font-display)] text-xl font-semibold tabular-nums text-stone-900">
                    {dashboardStats.totalResults}
                  </p>
                </div>
                <span aria-hidden="true" className="size-2 rounded-full bg-teal-500" />
              </div>
              <div className="flex items-center justify-between gap-2 bg-gradient-to-r from-emerald-50/50 to-transparent px-4 py-2.5">
                <div>
                  <p className="text-[10px] font-semibold uppercase tracking-wider text-emerald-800">Live listings</p>
                  <p className="font-[family-name:var(--font-display)] text-xl font-semibold tabular-nums text-emerald-800">
                    {dashboardStats.liveListings}
                  </p>
                </div>
                <span aria-hidden="true" className="size-2 rounded-full bg-emerald-500" />
              </div>
              <div className="flex items-center justify-between gap-2 bg-gradient-to-r from-amber-50/50 to-transparent px-4 py-2.5">
                <div>
                  <p className="text-[10px] font-semibold uppercase tracking-wider text-amber-800">Lowest price</p>
                  <p className="font-[family-name:var(--font-display)] text-xl font-semibold tabular-nums text-stone-900">
                    {formatINR(dashboardStats.lowestPrice)}
                  </p>
                </div>
                <span aria-hidden="true" className="size-2 rounded-full bg-amber-400" />
              </div>
              <div className="flex items-center justify-between gap-2 bg-gradient-to-r from-sky-50/50 to-transparent px-4 py-2.5">
                <div>
                  <p className="text-[10px] font-semibold uppercase tracking-wider text-sky-800">Top score</p>
                  <p className="font-[family-name:var(--font-display)] text-xl font-semibold tabular-nums text-stone-900">
                    {dashboardStats.bestScore}
                    <span className="text-xs font-normal text-stone-400">/100</span>
                  </p>
                </div>
                <span aria-hidden="true" className="size-2 rounded-full bg-sky-500" />
              </div>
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

          <div className="grid gap-5 lg:grid-cols-[15.5rem_minmax(0,1fr)] lg:items-start">
            <aside
              aria-label="Filter results"
              className="space-y-4 rounded-2xl border border-white/80 bg-white/80 p-4 shadow-sm backdrop-blur-sm lg:sticky lg:top-20"
            >
              <div className="flex items-center justify-between border-b border-stone-100 pb-2.5">
                <div className="flex items-center gap-2">
                  <h2 className="text-sm font-semibold text-stone-900">Filters</h2>
                  {activeFilterCount > 0 && <Badge tone="info">{activeFilterCount}</Badge>}
                </div>
                {activeFilterCount > 0 && (
                  <button
                    type="button"
                    onClick={resetFilters}
                    className="text-xs font-medium text-teal-800 underline-offset-2 hover:underline"
                  >
                    Reset
                  </button>
                )}
              </div>

              {filterMeta.maxPrice > filterMeta.minPrice && (
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between text-xs">
                    <label htmlFor="filter-max-price" className="font-medium text-stone-700">
                      Max price
                    </label>
                    <span className="font-semibold tabular-nums text-teal-800">
                      {formatINR(maxPriceFilter ?? filterMeta.maxPrice)}
                    </span>
                  </div>
                  <input
                    id="filter-max-price"
                    type="range"
                    min={filterMeta.minPrice}
                    max={filterMeta.maxPrice}
                    value={maxPriceFilter ?? filterMeta.maxPrice}
                    onChange={(e) => {
                      const val = Number(e.target.value);
                      setMaxPriceFilter(val >= filterMeta.maxPrice ? null : val);
                    }}
                    className="w-full accent-teal-700"
                  />
                  <div className="flex justify-between text-[10px] tabular-nums text-stone-400">
                    <span>{formatINR(filterMeta.minPrice)}</span>
                    <span>{formatINR(filterMeta.maxPrice)}</span>
                  </div>
                </div>
              )}

              <div className="space-y-1.5">
                <p className="text-xs font-medium text-stone-700">Min value score</p>
                <div className="flex flex-wrap gap-1.5">
                  {[0, 40, 60, 75].map((score) => (
                    <button
                      key={score}
                      type="button"
                      onClick={() => setMinScoreFilter(score)}
                      className={`rounded-full px-2.5 py-1 text-[11px] font-semibold transition-colors ${
                        minScoreFilter === score
                          ? 'bg-teal-800 text-white shadow-sm'
                          : 'border border-stone-200 bg-white text-stone-600 hover:border-teal-300 hover:text-teal-800'
                      }`}
                    >
                      {score === 0 ? 'Any' : `${score}+`}
                    </button>
                  ))}
                </div>
              </div>

              {filterMeta.stores.length > 1 && (
                <div className="space-y-1.5">
                  <p className="text-xs font-medium text-stone-700">Store</p>
                  <div className="max-h-36 space-y-1 overflow-y-auto pr-1">
                    {filterMeta.stores.map(([store, count]) => (
                      <label key={store} className="flex cursor-pointer items-center justify-between gap-2 text-xs text-stone-700">
                        <span className="flex min-w-0 items-center gap-2">
                          <input
                            type="checkbox"
                            checked={selectedStores.includes(store)}
                            onChange={() => setSelectedStores((cur) => toggleValue(cur, store))}
                            className="size-3.5 rounded border-stone-300 accent-teal-700"
                          />
                          <span className="truncate">{store}</span>
                        </span>
                        <span className="shrink-0 text-[10px] tabular-nums text-stone-400">{count}</span>
                      </label>
                    ))}
                  </div>
                </div>
              )}

              {filterMeta.brands.length > 1 && (
                <div className="space-y-1.5">
                  <p className="text-xs font-medium text-stone-700">Brand</p>
                  <div className="max-h-36 space-y-1 overflow-y-auto pr-1">
                    {filterMeta.brands.map(([brand, count]) => (
                      <label key={brand} className="flex cursor-pointer items-center justify-between gap-2 text-xs text-stone-700">
                        <span className="flex min-w-0 items-center gap-2">
                          <input
                            type="checkbox"
                            checked={selectedBrands.includes(brand)}
                            onChange={() => setSelectedBrands((cur) => toggleValue(cur, brand))}
                            className="size-3.5 rounded border-stone-300 accent-teal-700"
                          />
                          <span className="truncate">{brand}</span>
                        </span>
                        <span className="shrink-0 text-[10px] tabular-nums text-stone-400">{count}</span>
                      </label>
                    ))}
                  </div>
                </div>
              )}

              <label className="flex cursor-pointer items-center gap-2 border-t border-stone-100 pt-2.5 text-xs font-medium text-stone-700">
                <input
                  type="checkbox"
                  checked={onlyWithImages}
                  onChange={(e) => setOnlyWithImages(e.target.checked)}
                  className="size-3.5 rounded border-stone-300 accent-teal-700"
                />
                Only with product images
              </label>
            </aside>

            <div className="min-w-0">
              {sortedResults.length === 0 ? (
                <EmptyState title="No products match these filters">
                  <p>Try clearing some filters or broadening your search.</p>
                </EmptyState>
              ) : (
                <div ref={resultsTopRef} className="scroll-mt-24 space-y-4">
                  <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-white/80 bg-white/75 px-4 py-2 text-xs text-stone-600 shadow-sm backdrop-blur-sm">
                    <p aria-live="polite" className="font-medium text-stone-700">
                      Showing{' '}
                      <span className="font-semibold tabular-nums text-stone-900">
                        {startIndex + 1}–{endIndex}
                      </span>{' '}
                      of <span className="font-semibold tabular-nums text-stone-900">{totalResults}</span> results
                    </p>
                    <div className="flex items-center gap-2">
                      <label htmlFor="page-size" className="font-medium text-stone-600">
                        Per page
                      </label>
                      <select
                        id="page-size"
                        value={pageSize}
                        onChange={(e) => setPageSize(Number(e.target.value))}
                        className="h-7 rounded-full border border-stone-200 bg-white px-2.5 text-xs font-medium text-stone-800 shadow-sm focus:border-teal-600 focus:outline-none"
                      >
                        {PAGE_SIZES.map((size) => (
                          <option key={size} value={size}>
                            {size}
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>

                  <ul className="grid gap-3.5 sm:grid-cols-2 xl:grid-cols-3" aria-label="Search results">
                    {pagedResults.map((product, index) => (
                      <li
                        key={`${product.id}-${safePage}`}
                        className="animate-card-in"
                        style={{ animationDelay: `${Math.min(index * 40, 320)}ms` }}
                      >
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

                  {totalPages > 1 && (
                    <nav
                      aria-label="Search results pagination"
                      className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-white/80 bg-white/80 px-4 py-2.5 shadow-sm backdrop-blur-sm"
                    >
                      <p className="text-xs font-medium text-stone-600">
                        Page <span className="font-semibold tabular-nums text-stone-900">{safePage}</span> of{' '}
                        <span className="font-semibold tabular-nums text-stone-900">{totalPages}</span>
                      </p>
                      <div className="flex flex-wrap items-center gap-1.5">
                        <button
                          type="button"
                          disabled={safePage <= 1}
                          onClick={() => goToPage(safePage - 1)}
                          className="inline-flex h-8 items-center rounded-full border border-stone-200 bg-white px-3 text-xs font-medium text-stone-700 transition-colors hover:border-teal-400 hover:text-teal-800 disabled:cursor-not-allowed disabled:opacity-40"
                        >
                          Previous
                        </button>
                        {pageRange(safePage, totalPages).map((entry, idx) =>
                          entry === 'ellipsis' ? (
                            <span key={`e-${idx}`} className="px-1.5 text-xs text-stone-400">
                              …
                            </span>
                          ) : (
                            <button
                              key={entry}
                              type="button"
                              aria-current={entry === safePage ? 'page' : undefined}
                              onClick={() => goToPage(entry)}
                              className={`inline-flex size-8 items-center justify-center rounded-full text-xs font-semibold tabular-nums transition-all ${
                                entry === safePage
                                  ? 'bg-teal-800 text-white shadow-sm'
                                  : 'border border-stone-200 bg-white text-stone-700 hover:border-teal-400 hover:text-teal-800'
                              }`}
                            >
                              {entry}
                            </button>
                          ),
                        )}
                        <button
                          type="button"
                          disabled={safePage >= totalPages}
                          onClick={() => goToPage(safePage + 1)}
                          className="inline-flex h-8 items-center rounded-full border border-stone-200 bg-white px-3 text-xs font-medium text-stone-700 transition-colors hover:border-teal-400 hover:text-teal-800 disabled:cursor-not-allowed disabled:opacity-40"
                        >
                          Next
                        </button>
                      </div>
                    </nav>
                  )}
                </div>
              )}
            </div>
          </div>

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
