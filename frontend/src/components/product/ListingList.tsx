import type { Listing } from '../../api/types';
import { formatINR } from '../../lib/format';
import { SourceBadge } from '../ui';

/** Every listing for a product within the budget, cheapest first, each with its source and time. */
export function ListingList({ listings }: { listings: Listing[] }) {
  if (listings.length === 0) {
    return <p className="text-sm text-slate-600">No listings within this budget.</p>;
  }
  return (
    <ul className="divide-y divide-slate-100">
      {listings.map((listing) => (
        <li key={`${listing.source}-${listing.sourceProductId}`} className="flex flex-col gap-1 py-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="min-w-0">
            <p className="truncate text-sm text-slate-800">{listing.title}</p>
            <SourceBadge label={listing.sourceLabel} retrievedAt={listing.retrievedAt} />
          </div>
          <p className="shrink-0 text-base font-semibold tabular-nums">{formatINR(listing.price)}</p>
        </li>
      ))}
    </ul>
  );
}
