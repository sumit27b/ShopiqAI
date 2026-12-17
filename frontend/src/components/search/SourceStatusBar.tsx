import type { SourceStatus } from '../../api/types';
import { formatRetrieved } from '../../lib/format';
import { Alert, Badge } from '../ui';

/**
 * Per-source status for the request: which sources answered, when, and what failed. A failed live
 * source produces a warning here, while the sample results still show.
 */
export function SourceStatusBar({ sources, warnings }: { sources: SourceStatus[]; warnings: string[] }) {
  return (
    <div className="space-y-3">
      <ul className="flex flex-wrap gap-2" aria-label="Data sources for these results">
        {sources.map((source) => (
          <li key={source.name} className="flex items-center gap-2 text-sm text-slate-700">
            <Badge tone={source.status === 'OK' ? 'success' : 'danger'}>
              {source.label}: {source.status === 'OK' ? `${source.listingCount} listings` : 'unavailable'}
            </Badge>
            <span className="text-xs text-slate-600">{formatRetrieved(source.retrievedAt)}</span>
          </li>
        ))}
      </ul>
      {warnings.map((warning) => (
        <Alert key={warning} tone="warning">{warning}</Alert>
      ))}
    </div>
  );
}
