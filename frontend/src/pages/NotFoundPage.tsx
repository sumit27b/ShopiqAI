import { Link } from 'react-router';
import { EmptyState } from '../components/ui';

export function NotFoundPage() {
  return (
    <EmptyState
      title="Page not found"
      action={
        <Link to="/" className="text-sm font-medium text-indigo-700 hover:text-indigo-500">
          Back to search
        </Link>
      }
    >
      <p>The link may be out of date.</p>
    </EmptyState>
  );
}
