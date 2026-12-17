import { formatRetrieved } from '../../lib/format';
import { Badge } from './Badge';

/**
 * Where a price came from. Sample data is always labelled as such, never presented as live pricing.
 * Both the label and the time are small and muted so the price stays the focus.
 */
export function SourceBadge({ label, retrievedAt }: { label: string; retrievedAt?: string }) {
  const isSample = label === 'Sample data';
  return (
    <span className="inline-flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-slate-600">
      <Badge tone={isSample ? 'warning' : 'neutral'}>{label}</Badge>
      {retrievedAt && <span>as of {formatRetrieved(retrievedAt)}</span>}
    </span>
  );
}
