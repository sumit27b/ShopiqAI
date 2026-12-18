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
        <li key={`${listing.source}-${listing.sourceProductId}`} className="flex flex-col gap-1.5 py-3.5 sm:flex-row sm:items-center sm:justify-between sm:gap-4">
          <div className="min-w-0">
            <p className="truncate text-sm text-slate-800">{listing.title}</p>
            <div className="mt-1.5">
              <SourceBadge label={listing.sourceLabel} retrievedAt={listing.retrievedAt} />
            </div>
          </div>
          <div className="flex shrink-0 items-center gap-3">
            {listing.productUrl && /^https?:\/\//i.test(listing.productUrl) && (
              <a
                href={listing.productUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="text-xs font-semibold text-teal-800 underline-offset-4 hover:text-teal-950 hover:underline"
              >
                Open listing ↗
              </a>
            )}
            <p className="text-base font-semibold tabular-nums text-slate-900">{formatINR(listing.price)}</p>
          </div>
        </li>
      ))}
    </ul>
  );
}
