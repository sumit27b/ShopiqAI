import type { AiSearchResponse } from '../api/types';

export interface CachedRequestState {
  q: string;
  budget: string;
  category: string | null;
}

const MAX_CACHE_ENTRIES = 20;
const resultsCache = new Map<string, AiSearchResponse>();
let lastRequest: CachedRequestState | null = null;
let reloadHandled = false;

export function makeSearchCacheKey(q: string, budget: number | undefined, category: string | undefined): string {
  return `${q.trim().toLowerCase()}|${budget ?? ''}|${category ?? ''}`;
}

export function getCachedSearch(key: string): AiSearchResponse | undefined {
  return resultsCache.get(key);
}

export function setCachedSearch(key: string, response: AiSearchResponse): void {
  if (resultsCache.size >= MAX_CACHE_ENTRIES) {
    const oldest = resultsCache.keys().next().value;
    if (oldest !== undefined) resultsCache.delete(oldest);
  }
  resultsCache.set(key, response);
}

export function getLastSearchRequest(): CachedRequestState | null {
  return lastRequest;
}

export function setLastSearchRequest(request: CachedRequestState | null): void {
  lastRequest = request;
}

export function clearSearchCache(): void {
  resultsCache.clear();
  lastRequest = null;
}

/**
 * Returns true once per hard browser reload so SearchPage can clear persisted router history state
 * while still retaining state on normal SPA back/forward navigation.
 */
export function consumePageReload(): boolean {
  if (reloadHandled) return false;
  reloadHandled = true;
  if (typeof performance === 'undefined' || typeof performance.getEntriesByType !== 'function') {
    return false;
  }
  const nav = performance.getEntriesByType('navigation')[0] as PerformanceNavigationTiming | undefined;
  return nav?.type === 'reload';
}
