import { useRef, useState } from 'react';
import { buildBasket } from '../api/shopiqApi';
import type { BasketRequest, BasketResult, Category } from '../api/types';
import { BasketForm, BasketResultView } from '../components/basket';
import { Alert, Card } from '../components/ui';
import { useCategories } from '../hooks/CategoriesContext';
import { type AsyncState, describeError } from '../hooks/useAsync';
import { findCategory } from '../lib/categories';

interface BasketOutcome {
  result: BasketResult;
  /** The category the basket was built for, so its labels can name any blocking constraint. */
  category: Category | undefined;
}

/**
 * Builds a one-item basket within a budget. Submissions are user actions rather than page loads, so
 * the request id guards against a slow earlier response replacing a newer result.
 */
export function BasketPage() {
  const categories = useCategories();
  const [state, setState] = useState<AsyncState<BasketOutcome>>({ status: 'idle' });
  const latestRequest = useRef(0);

  async function handleSubmit(request: BasketRequest) {
    const requestId = ++latestRequest.current;
    const category = findCategory(categories, request.category);
    setState({ status: 'loading' });
    try {
      const result = await buildBasket(request);
      if (requestId === latestRequest.current) setState({ status: 'ready', data: { result, category } });
    } catch (err) {
      if (requestId === latestRequest.current) setState({ status: 'error', error: describeError(err) });
    }
  }

  return (
    <div className="space-y-6">
      <div className="max-w-2xl">
        <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-teal-800">Stay in budget</p>
        <h1 className="mt-2 text-4xl font-semibold text-stone-900">Build a basket</h1>
        <p className="mt-2 text-sm leading-6 text-stone-600">
          Set a budget and what matters. The basket never goes over budget, and it tells you what it traded off.
        </p>
      </div>

      <Card>
        <BasketForm categories={categories} loading={state.status === 'loading'} onSubmit={handleSubmit} />
      </Card>

      <div aria-live="polite" className="space-y-4">
        {state.status === 'error' && (
          <Alert tone="error" title="Could not build a basket">
            {state.error}
          </Alert>
        )}
        {state.status === 'ready' && <BasketResultView result={state.data.result} category={state.data.category} />}
      </div>
    </div>
  );
}
