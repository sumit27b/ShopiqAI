import type { ReviewFlag } from '../../api/types';
import { Alert } from '../ui';

/**
 * Pairs the matcher was unsure about. They were not merged, so the user can see both listings and
 * decide for themselves.
 */
export function ReviewFlagNotice({ flags, names }: { flags: ReviewFlag[]; names: Map<string, string> }) {
  if (flags.length === 0) return null;
  return (
    <Alert tone="info" title="Possible duplicates kept separate">
      <ul className="list-disc space-y-1 pl-5">
        {flags.map((flag) => (
          <li key={`${flag.productIdA}-${flag.productIdB}`}>
            {names.get(flag.productIdA) ?? 'A product'} and {names.get(flag.productIdB) ?? 'another listing'}: {flag.reason}.
          </li>
        ))}
      </ul>
    </Alert>
  );
}
