import { render, screen } from '@testing-library/react';
import { type ReactNode, useEffect } from 'react';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { compareProducts } from '../api/shopiqApi';
import type { Comparison } from '../api/types';
import { CategoriesProvider } from '../hooks/CategoriesContext';
import { CompareSelectionProvider, useCompareSelection } from '../hooks/CompareSelection';
import { headphonesCategory, sampleProduct } from '../test/fixtures';
import { ComparePage } from './ComparePage';

vi.mock('../api/shopiqApi', () => ({ compareProducts: vi.fn() }));

/** Selects the given product ids through the real selection context, as the search page does. */
function Select({ ids }: { ids: string[] }) {
  const { toggle } = useCompareSelection();
  useEffect(() => {
    ids.forEach(toggle);
    // Runs once on mount; the test controls the initial selection.
  }, []);
  return null;
}

function renderPage(children: ReactNode = null) {
  return render(
    <MemoryRouter>
      <CategoriesProvider categories={[headphonesCategory]}>
        <CompareSelectionProvider>
          {children}
          <ComparePage />
        </CompareSelectionProvider>
      </CategoriesProvider>
    </MemoryRouter>,
  );
}

describe('ComparePage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    const comparison: Comparison = { products: [sampleProduct], missingIds: [] };
    vi.mocked(compareProducts).mockResolvedValue(comparison);
  });

  it('explains how to choose products when nothing is selected, and does not call the API', () => {
    renderPage();

    expect(screen.getByText('Select two or three products to compare')).toBeInTheDocument();
    expect(compareProducts).not.toHaveBeenCalled();
  });

  it('requests the comparison for the selected products and shows their category specifications', async () => {
    renderPage(<Select ids={['sample-1', 'sample-2']} />);

    expect(await screen.findAllByText('Sonaro Pulse X3')).not.toHaveLength(0);
    expect(compareProducts).toHaveBeenCalledWith(['sample-1', 'sample-2']);
    expect(screen.getByRole('rowheader', { name: 'Battery life' })).toBeInTheDocument();
    expect(screen.getByRole('cell', { name: '40 h' })).toBeInTheDocument();
  });

  it('warns when a selected product is no longer in the catalogue', async () => {
    vi.mocked(compareProducts).mockResolvedValue({ products: [sampleProduct], missingIds: ['gone-9'] });
    renderPage(<Select ids={['sample-1', 'gone-9']} />);

    expect(await screen.findByText(/No longer available: gone-9/)).toBeInTheDocument();
  });
});
