import { createContext, type ReactNode, useCallback, useContext, useMemo, useState } from 'react';

/** The PRD compares two or three products. */
export const MAX_COMPARE = 3;

interface CompareSelectionValue {
  selectedIds: string[];
  isSelected: (id: string) => boolean;
  toggle: (id: string) => void;
  clear: () => void;
  limitReached: boolean;
}

const CompareSelectionContext = createContext<CompareSelectionValue | null>(null);

/** Keeps the products chosen for comparison across pages, for the life of the tab. */
export function CompareSelectionProvider({ children }: { children: ReactNode }) {
  const [selectedIds, setSelectedIds] = useState<string[]>([]);

  const toggle = useCallback((id: string) => {
    setSelectedIds((current) => {
      if (current.includes(id)) return current.filter((item) => item !== id);
      if (current.length >= MAX_COMPARE) return current;
      return [...current, id];
    });
  }, []);

  const clear = useCallback(() => setSelectedIds([]), []);

  const value = useMemo<CompareSelectionValue>(
    () => ({
      selectedIds,
      isSelected: (id) => selectedIds.includes(id),
      toggle,
      clear,
      limitReached: selectedIds.length >= MAX_COMPARE,
    }),
    [selectedIds, toggle, clear],
  );

  return <CompareSelectionContext.Provider value={value}>{children}</CompareSelectionContext.Provider>;
}

export function useCompareSelection(): CompareSelectionValue {
  const value = useContext(CompareSelectionContext);
  if (!value) {
    throw new Error('useCompareSelection must be used inside CompareSelectionProvider');
  }
  return value;
}
