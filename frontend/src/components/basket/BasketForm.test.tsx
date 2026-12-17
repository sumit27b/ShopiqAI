import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { headphonesCategory, speakersCategory } from '../../test/fixtures';
import { BasketForm } from './BasketForm';

describe('BasketForm', () => {
  it('submits the budget and the category default priorities, leaving requirements unset', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<BasketForm categories={[headphonesCategory]} onSubmit={onSubmit} />);

    await user.click(screen.getByRole('button', { name: 'Build basket' }));

    expect(onSubmit).toHaveBeenCalledWith({
      category: 'headphones',
      budget: 5000,
      priorities: ['battery', 'comfort'],
    });
  });

  it('generates a must-have tick for each FLAG and a labelled minimum for each NUMBER, and no field for TEXT', () => {
    render(<BasketForm categories={[headphonesCategory]} onSubmit={vi.fn()} />);

    expect(screen.getByRole('checkbox', { name: 'Noise cancelling (must have)' })).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: 'Wireless (must have)' })).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: 'Foldable (must have)' })).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: 'Battery life, minimum (h)' })).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: 'Weight, minimum (g)' })).toBeInTheDocument();
    expect(screen.queryByRole('checkbox', { name: /Bluetooth/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: /Bluetooth/ })).not.toBeInTheDocument();
  });

  it('sends the ticked requirements with the minimum values typed', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<BasketForm categories={[headphonesCategory]} onSubmit={onSubmit} />);

    await user.click(screen.getByRole('checkbox', { name: 'Noise cancelling (must have)' }));
    await user.type(screen.getByRole('textbox', { name: 'Battery life, minimum (h)' }), '10');
    await user.click(screen.getByRole('button', { name: 'Build basket' }));

    expect(onSubmit).toHaveBeenCalledWith(
      expect.objectContaining({
        category: 'headphones',
        requirements: { anc: true, battery_hours: 10 },
      }),
    );
  });

  it('rejects a minimum that is not a number above zero', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<BasketForm categories={[headphonesCategory]} onSubmit={onSubmit} />);

    await user.type(screen.getByRole('textbox', { name: 'Battery life, minimum (h)' }), '0');
    await user.click(screen.getByRole('button', { name: 'Build basket' }));

    expect(onSubmit).not.toHaveBeenCalled();
    expect(screen.getByText('Enter a number above zero.')).toBeInTheDocument();
  });

  it('rebuilds the requirement fields and priorities for the category chosen, and sends that category', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<BasketForm categories={[headphonesCategory, speakersCategory]} onSubmit={onSubmit} />);

    await user.selectOptions(screen.getByLabelText('Category'), 'speakers');

    expect(screen.getByRole('checkbox', { name: 'Waterproof (must have)' })).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: 'Bluetooth (must have)' })).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: 'Power, minimum (W)' })).toBeInTheDocument();
    expect(screen.queryByRole('checkbox', { name: 'Noise cancelling (must have)' })).not.toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Battery life, minimum (h)' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('checkbox', { name: 'Waterproof (must have)' }));
    await user.click(screen.getByRole('button', { name: 'Build basket' }));

    expect(onSubmit).toHaveBeenCalledWith({
      category: 'speakers',
      budget: 5000,
      priorities: ['power'],
      requirements: { waterproof: true },
    });
  });

  it('shows no category selector when there is only one category', () => {
    render(<BasketForm categories={[headphonesCategory]} onSubmit={vi.fn()} />);

    expect(screen.queryByLabelText('Category')).not.toBeInTheDocument();
  });
});
