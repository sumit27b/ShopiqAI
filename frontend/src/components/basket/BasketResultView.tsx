import type { BasketResult, Category } from '../../api/types';
import { constraintLabel } from '../../lib/categories';
import { formatINR } from '../../lib/format';
import { Alert, Badge, Card, SourceBadge } from '../ui';

/**
 * Basket outcome. A found item shows its price, what is left of the budget and the trade-offs. When
 * nothing fits, it names the constraint that blocked the choice (by its label in the category) and what
 * to change.
 */
export function BasketResultView({ result, category }: { result: BasketResult; category?: Category }) {
  if (result.status === 'NO_MATCH') {
    return (
      <Alert tone="warning" title={`Nothing fits: blocked by ${constraintLabel(category, result.blockingConstraint)}`}>
        <p>{result.suggestion}</p>
      </Alert>
    );
  }

  const item = result.items[0];
  return (
    <div className="space-y-4">
      <Card>
        {item && (
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div className="min-w-0">
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Your pick</p>
              <h2 className="mt-0.5 text-xl font-semibold tracking-tight text-slate-900">{item.displayName}</h2>
              <div className="mt-2">
                <SourceBadge label={item.sourceLabel} />
              </div>
            </div>
            <Badge>Value {item.score}</Badge>
          </div>
        )}
        <dl className="mt-6 grid grid-cols-3 divide-x divide-slate-200 overflow-hidden rounded-lg border border-slate-200 bg-slate-50 text-center">
          <div className="px-3 py-4">
            <dt className="text-xs text-slate-600">Basket total</dt>
            <dd className="mt-1 text-lg font-semibold tabular-nums text-slate-900">{formatINR(result.total)}</dd>
          </div>
          <div className="px-3 py-4">
            <dt className="text-xs text-slate-600">Budget</dt>
            <dd className="mt-1 text-lg font-semibold tabular-nums text-slate-900">{formatINR(result.budget)}</dd>
          </div>
          <div className="px-3 py-4">
            <dt className="text-xs text-slate-600">Left over</dt>
            <dd className="mt-1 text-lg font-semibold tabular-nums text-slate-900">{formatINR(result.remaining)}</dd>
          </div>
        </dl>
      </Card>

      {result.tradeOffs.length > 0 && (
        <Card>
          <h3 className="text-sm font-semibold text-slate-900">Trade-offs</h3>
          <ul className="mt-2 list-disc space-y-1.5 pl-5 text-sm leading-6 text-slate-700">
            {result.tradeOffs.map((note) => (
              <li key={note}>{note}</li>
            ))}
          </ul>
        </Card>
      )}
    </div>
  );
}
