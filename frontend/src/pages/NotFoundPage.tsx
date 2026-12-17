import { Link } from 'react-router';
import { buttonClassName, EmptyState } from '../components/ui';

export function NotFoundPage() {
  return (
    <EmptyState
      title="Page not found"
      action={
        <Link to="/" className={buttonClassName({ variant: 'primary' })}>
          Back to search
        </Link>
      }
    >
      <p>The link may be out of date.</p>
    </EmptyState>
  );
}
