import type { ReactNode } from 'react';
import { getCategories } from '../../api/shopiqApi';
import { CategoriesProvider } from '../../hooks/CategoriesContext';
import { useAsync } from '../../hooks/useAsync';
import { Alert, Spinner } from '../ui';

/**
 * Loads GET /api/categories once for the app. Every page and form reads the categories from context,
 * so nothing renders with a guessed catalogue. Children render only after the list has loaded.
 */
export function CategoriesLoader({ children }: { children: ReactNode }) {
  const state = useAsync(getCategories, []);

  if (state.status === 'error') {
    return (
      <Alert tone="error" title="Could not load the product categories">
        <p>{state.error}</p>
        <p className="mt-1">Check that the backend is running, then reload the page.</p>
      </Alert>
    );
  }

  if (state.status !== 'ready') {
    return (
      <div className="flex items-center gap-3 text-sm text-slate-600">
        <Spinner /> Loading categories…
      </div>
    );
  }

  if (state.data.length === 0) {
    return (
      <Alert tone="error" title="No product categories are configured">
        <p>The backend returned an empty category list.</p>
      </Alert>
    );
  }

  return <CategoriesProvider categories={state.data}>{children}</CategoriesProvider>;
}
