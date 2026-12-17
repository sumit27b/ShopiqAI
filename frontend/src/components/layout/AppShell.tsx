import { useState } from 'react';
import { NavLink, Outlet } from 'react-router';
import { AssistantPanel } from '../assistant';
import { useCategories } from '../../hooks/CategoriesContext';
import { useCompareSelection } from '../../hooks/CompareSelection';
import { Badge, Button } from '../ui';

const navClass = ({ isActive }: { isActive: boolean }) =>
  [
    'inline-flex items-center gap-1.5 rounded-md px-3 py-2 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-indigo-500',
    isActive ? 'bg-indigo-50 text-indigo-700' : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
  ].join(' ');

/**
 * Page frame: header navigation, the routed page and the assistant. The assistant is a side panel
 * rather than a modal, so the user can keep browsing while they ask a question.
 */
export function AppShell() {
  const { selectedIds } = useCompareSelection();
  const categories = useCategories();
  const [assistantOpen, setAssistantOpen] = useState(false);

  return (
    <div className="min-h-screen">
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:fixed focus:left-2 focus:top-2 focus:z-50 focus:rounded focus:bg-white focus:p-2"
      >
        Skip to content
      </a>
      <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/90 backdrop-blur">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-4 py-3">
          <NavLink to="/" className="flex items-center gap-2 text-lg font-bold tracking-tight text-slate-900">
            <span className="inline-flex size-8 items-center justify-center rounded-lg bg-indigo-600 text-sm text-white">
              IQ
            </span>
            ShopIQ AI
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
            <Button
              variant="secondary"
              size="sm"
              className="ml-2"
              aria-expanded={assistantOpen}
              aria-controls="assistant-drawer"
              onClick={() => setAssistantOpen((open) => !open)}
            >
              {assistantOpen ? 'Hide assistant' : 'Assistant'}
            </Button>
          </nav>
        </div>
      </header>

      <div className={`mx-auto grid max-w-7xl gap-6 px-4 py-6 ${assistantOpen ? 'lg:grid-cols-[1fr_24rem]' : ''}`}>
        <main id="main" className="min-w-0">
          <Outlet />
        </main>
        {assistantOpen && (
          <aside
            id="assistant-drawer"
            aria-label="Buying assistant"
            className="lg:sticky lg:top-20 lg:h-[calc(100vh-6rem)]"
          >
            <AssistantPanel categories={categories} onClose={() => setAssistantOpen(false)} />
          </aside>
        )}
      </div>

      <footer className="mx-auto max-w-7xl px-4 pb-8 text-xs text-slate-500">
        Sample catalogue data is for demonstration. Value scores are computed from fixed rules; the assistant only explains them.
      </footer>
    </div>
  );
}
