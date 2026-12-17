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
              <h2 className="text-xl font-semibold text-slate-900">{item.displayName}</h2>
              <div className="mt-1"><SourceBadge label={item.sourceLabel} /></div>
            </div>
            <Badge tone="success">Value {item.score}</Badge>
          </div>
        )}
        <dl className="mt-5 grid grid-cols-3 gap-4 text-center">
          <div>
            <dt className="text-xs text-slate-500">Basket total</dt>
            <dd className="text-lg font-bold tabular-nums">{formatINR(result.total)}</dd>
          </div>
          <div>
            <dt className="text-xs text-slate-500">Budget</dt>
            <dd className="text-lg font-bold tabular-nums">{formatINR(result.budget)}</dd>
          </div>
          <div>
            <dt className="text-xs text-slate-500">Left over</dt>
            <dd className="text-lg font-bold tabular-nums">{formatINR(result.remaining)}</dd>
          </div>
        </dl>
      </Card>

      {result.tradeOffs.length > 0 && (
        <Card>
          <h3 className="text-sm font-semibold text-slate-900">Trade-offs</h3>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-slate-700">
            {result.tradeOffs.map((note) => (
              <li key={note}>{note}</li>
            ))}
          </ul>
        </Card>
      )}
    </div>
  );
}
