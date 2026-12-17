import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import { headphonesCategory, sampleProduct } from '../../test/fixtures';
import { ProductCard } from './ProductCard';

function renderCard(onToggleCompare?: (id: string) => void) {
  return render(
    <MemoryRouter>
      <ProductCard product={sampleProduct} category={headphonesCategory} onToggleCompare={onToggleCompare} />
    </MemoryRouter>,
  );
}

describe('ProductCard', () => {
  it('shows the best price, its source and a link to the product page', () => {
    renderCard();

    expect(screen.getByText('₹4,999')).toBeInTheDocument();
    expect(screen.getByText('Sample data')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /View details/ })).toHaveAttribute('href', '/products/1');
  });

  it('shows key specifications from the category attributes, formatted by kind', () => {
    renderCard();

    const specs = screen.getByRole('list', { name: 'Key specifications' });
    expect(specs).toHaveTextContent('Battery life: 40 h');
    expect(specs).toHaveTextContent('Noise cancelling: Yes');
  });

  it('reports the product id when the compare box is toggled', async () => {
    const user = userEvent.setup();
    const onToggle = vi.fn();
    renderCard(onToggle);

    await user.click(screen.getByRole('checkbox', { name: 'Compare' }));

    expect(onToggle).toHaveBeenCalledWith('1');
  });
});
