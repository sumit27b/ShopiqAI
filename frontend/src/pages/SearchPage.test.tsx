import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { search } from '../api/shopiqApi';
import type { Category, SearchResponse } from '../api/types';
import { CategoriesProvider } from '../hooks/CategoriesContext';
import { CompareSelectionProvider } from '../hooks/CompareSelection';
import { headphonesCategory, sampleProduct } from '../test/fixtures';
import { SearchPage } from './SearchPage';

vi.mock('../api/shopiqApi', () => ({ search: vi.fn() }));

const response: SearchResponse = {
  interpreted: { text: 'headphones', budget: 5000, priorities: [], brands: [], category: 'headphones' },
  results: [sampleProduct],
  sources: [],
  reviewFlags: [],
  retrievedAt: '2026-12-15T08:00:00Z',
  warnings: [],
};

function renderPage(url: string, categories: Category[] = [headphonesCategory]) {
  return render(
    <MemoryRouter initialEntries={[url]}>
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
    vi.mocked(search).mockResolvedValue(response);
  });

  it('runs the search from the URL, including its category, so a shared link reproduces the same results', async () => {
    renderPage('/?q=headphones&budget=5000&category=headphones');

    expect(await screen.findByText('Sonaro Pulse X3')).toBeInTheDocument();
    expect(search).toHaveBeenCalledWith({ text: 'headphones', budget: 5000, category: 'headphones' });
  });

  it('ignores a category in the URL that does not exist, so the backend uses its default', async () => {
    renderPage('/?q=headphones&category=unknown');

    expect(await screen.findByText('Sonaro Pulse X3')).toBeInTheDocument();
    expect(search).toHaveBeenCalledWith({ text: 'headphones' });
  });

  it('asks the user to search when the URL has no request', () => {
    renderPage('/');

    expect(screen.getByText('Try a request')).toBeInTheDocument();
    expect(search).not.toHaveBeenCalled();
  });
});
