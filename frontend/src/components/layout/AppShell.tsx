import { NavLink, Outlet } from 'react-router';
import { useCompareSelection } from '../../hooks/CompareSelection';
import { Badge } from '../ui';

const navClass = ({ isActive }: { isActive: boolean }) =>
  [
    'inline-flex h-9 items-center gap-1.5 rounded-full px-3.5 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700',
    isActive ? 'bg-teal-800 text-white shadow-sm' : 'text-stone-600 hover:bg-white/80 hover:text-stone-900',
  ].join(' ');

/**
 * Page frame: header navigation and the routed page. The buying assistant lives inside the pages that need it
 * (search), so it reads as part of the page rather than a separate panel.
 */
export function AppShell() {
  const { selectedIds } = useCompareSelection();

  return (
    <div className="flex min-h-screen flex-col">
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:fixed focus:left-2 focus:top-2 focus:z-50 focus:rounded-lg focus:bg-white focus:px-3 focus:py-2 focus:text-sm focus:font-medium focus:text-teal-800 focus:shadow-md focus:ring-1 focus:ring-stone-200"
      >
        Skip to content
      </a>
      <header className="sticky top-0 z-30 border-b border-white/60 bg-white/70 backdrop-blur-xl">
        <div className="mx-auto flex w-full sm:w-[95%] flex-wrap items-center justify-between gap-x-6 gap-y-2 px-4 py-3 sm:px-6">
          <NavLink
            to="/"
            className="flex items-center gap-2.5 rounded-md text-lg font-semibold tracking-tight text-stone-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700"
          >
            <span
              aria-hidden="true"
              className="inline-flex size-9 items-center justify-center rounded-xl bg-gradient-to-br from-teal-800 to-emerald-500 text-xs font-bold tracking-tight text-white shadow-md shadow-teal-900/20"
            >
              IQ
            </span>
            <span className="leading-none">
              ShopIQ
              <span className="ml-1 text-teal-700">AI</span>
            </span>
          </NavLink>
          <nav aria-label="Main" className="flex flex-wrap items-center gap-1">
            <NavLink to="/" end className={navClass}>
              Search
            </NavLink>
            <NavLink to="/compare" className={navClass}>
              Compare
              {selectedIds.length > 0 && <Badge tone="info">{selectedIds.length}</Badge>}
            </NavLink>
            <NavLink to="/basket" className={navClass}>
              Basket
            </NavLink>
          </nav>
        </div>
      </header>

      <div className="mx-auto w-full sm:w-[95%] flex-1 px-4 py-8 sm:px-6">
        <main id="main" className="min-w-0">
          <Outlet />
        </main>
      </div>

      <footer className="border-t border-stone-200/80 bg-white/50">
        <div className="mx-auto w-full sm:w-[95%] px-4 py-6 text-xs leading-relaxed text-stone-500 sm:px-6">
          Sample catalogue data is for demonstration. Value scores are computed from fixed rules; the assistant only explains them.
        </div>
      </footer>
    </div>
  );
}
