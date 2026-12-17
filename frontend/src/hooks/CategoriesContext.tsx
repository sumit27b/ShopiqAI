import { createContext, type ReactNode, useContext } from 'react';
import type { Category } from '../api/types';

const CategoriesContext = createContext<Category[] | null>(null);

/** Makes a loaded category list available to every component below it. */
export function CategoriesProvider({ categories, children }: { categories: Category[]; children: ReactNode }) {
  return <CategoriesContext.Provider value={categories}>{children}</CategoriesContext.Provider>;
}

/** The product categories. Only valid inside CategoriesLoader or CategoriesProvider, and never empty. */
export function useCategories(): Category[] {
  const value = useContext(CategoriesContext);
  if (!value) {
    throw new Error('useCategories must be used inside CategoriesLoader or CategoriesProvider');
  }
  return value;
}
