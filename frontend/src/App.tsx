import { Route, Routes } from 'react-router';
import { AppShell } from './components/layout/AppShell';
import { CategoriesLoader } from './components/layout/CategoriesLoader';
import { BasketPage } from './pages/BasketPage';
import { ComparePage } from './pages/ComparePage';
import { NotFoundPage } from './pages/NotFoundPage';
import { ProductPage } from './pages/ProductPage';
import { SearchPage } from './pages/SearchPage';

/**
 * Route table. The category list loads first; every page renders inside AppShell so navigation and
 * the assistant are always present.
 */
export function App() {
  return (
    <CategoriesLoader>
      <Routes>
        <Route element={<AppShell />}>
          <Route index element={<SearchPage />} />
          <Route path="products/:id" element={<ProductPage />} />
          <Route path="compare" element={<ComparePage />} />
          <Route path="basket" element={<BasketPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </CategoriesLoader>
  );
}
