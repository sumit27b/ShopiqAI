import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { aiSearch } from '../api/shopiqApi';
import type { AiSearchResponse, Category, SearchResponse } from '../api/types';
import { CategoriesProvider } from '../hooks/CategoriesContext';
import { CompareSelectionProvider } from '../hooks/CompareSelection';
import { headphonesCategory, sampleProduct } from '../test/fixtures';
import { SearchPage } from './SearchPage';

vi.mock('../api/shopiqApi', () => ({ aiSearch: vi.fn(), streamAssistant: vi.fn() }));

const response: SearchResponse = {
  interpreted: { text: 'headphones', minBudget: null, budget: 5000, priorities: [], brands: [], category: 'headphones' },
  results: [sampleProduct],
  sources: [],
  reviewFlags: [],
  retrievedAt: '2026-12-15T08:00:00Z',
  warnings: [],
};

const aiResponse: AiSearchResponse = {
  search: response,
  understoodBy: 'rules',
  summary: 'Found 1 product under ₹5,000. Top value pick: Sonaro Pulse X3 [1].',
  summarizedBy: 'rules',
  aiAvailable: false,
};

/** The request is passed as router state, the same way the search form hands it to the page. */
function renderPage(request: Record<string, string> | undefined, categories: Category[] = [headphonesCategory]) {
  return render(
    <MemoryRouter initialEntries={[{ pathname: '/', state: request }]}>
      <CategoriesProvider categories={categories}>
        <CompareSelectionProvider>
          <SearchPage />
        </CompareSelectionProvider>
      </CategoriesProvider>
    </MemoryRouter>,
  );
}

describe('SearchPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(aiSearch).mockResolvedValue(aiResponse);
  });

  it('runs the search it was given, including its category and budget', async () => {
    renderPage({ q: 'headphones', budget: '5000', category: 'headphones' });

    expect(await screen.findByText('Sonaro Pulse X3')).toBeInTheDocument();
    expect(aiSearch).toHaveBeenCalledWith({ text: 'headphones', budget: 5000, category: 'headphones' });
  });

  it('shows the summary, and says when the rules wrote it because no model is configured', async () => {
    renderPage({ q: 'headphones', budget: '5000', category: 'headphones' });

    expect(await screen.findByText(/Found 1 product under ₹5,000/)).toBeInTheDocument();
    expect(screen.getByText(/No language model is configured/)).toBeInTheDocument();
  });

  it('ignores a category that does not exist, so the backend uses its default', async () => {
    renderPage({ q: 'headphones', category: 'unknown' });

    expect(await screen.findByText('Sonaro Pulse X3')).toBeInTheDocument();
    expect(aiSearch).toHaveBeenCalledWith({ text: 'headphones' });
  });

  it('asks the user to search when the URL has no request', () => {
    renderPage(undefined);

    expect(screen.getByText('Try a request')).toBeInTheDocument();
    expect(aiSearch).not.toHaveBeenCalled();
  });
});
