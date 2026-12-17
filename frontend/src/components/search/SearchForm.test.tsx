import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { headphonesCategory, speakersCategory } from '../../test/fixtures';
import { SearchForm } from './SearchForm';

describe('SearchForm', () => {
  it('does not submit a budget that is not a number', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<SearchForm categories={[headphonesCategory]} onSubmit={onSubmit} />);

    await user.type(screen.getByLabelText('Budget (INR)'), 'five k');
    await user.click(screen.getByRole('button', { name: 'Search' }));

    expect(onSubmit).not.toHaveBeenCalled();
    expect(screen.getByText(/Enter a budget in rupees/)).toBeInTheDocument();
  });

  it('strips rupee signs and separators before submitting the budget, with the default category', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<SearchForm categories={[headphonesCategory]} onSubmit={onSubmit} />);

    await user.type(screen.getByLabelText('What do you need?'), '  travel earphones ');
    await user.type(screen.getByLabelText('Budget (INR)'), '₹5,000');
    await user.click(screen.getByRole('button', { name: 'Search' }));

    expect(onSubmit).toHaveBeenCalledWith('travel earphones', 5000, 'headphones');
  });

  it('shows the category selector only when there are several categories', () => {
    const { unmount } = render(<SearchForm categories={[headphonesCategory]} onSubmit={vi.fn()} />);
    expect(screen.queryByLabelText('Category')).not.toBeInTheDocument();
    unmount();

    render(<SearchForm categories={[headphonesCategory, speakersCategory]} onSubmit={vi.fn()} />);
    const selector = screen.getByLabelText('Category');
    expect(selector).toHaveValue('headphones');
    expect(screen.getByRole('option', { name: 'Speakers' })).toBeInTheDocument();
  });

  it('submits the category that was chosen', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<SearchForm categories={[headphonesCategory, speakersCategory]} onSubmit={onSubmit} />);

    await user.type(screen.getByLabelText('What do you need?'), 'loud speaker');
    await user.selectOptions(screen.getByLabelText('Category'), 'speakers');
    await user.click(screen.getByRole('button', { name: 'Search' }));

    expect(onSubmit).toHaveBeenCalledWith('loud speaker', undefined, 'speakers');
  });
});
