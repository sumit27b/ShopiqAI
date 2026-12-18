import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../api/client';
import { AssistantPanel, type SendFn } from './AssistantPanel';

describe('AssistantPanel', () => {
  it('streams the reply into the conversation', async () => {
    const user = userEvent.setup();
    const send = vi.fn<SendFn>(async (_sessionId, _request, onEvent) => {
      onEvent({ event: 'token', data: { text: 'ANC blocks steady noise.' } });
      onEvent({ event: 'done', data: {} });
    });
    render(<AssistantPanel send={send} />);

    await user.type(screen.getByLabelText('Your question'), 'What is ANC?');
    await user.click(screen.getByRole('button', { name: 'Send' }));

    expect(await screen.findByText('ANC blocks steady noise.')).toBeInTheDocument();
    expect(send).toHaveBeenCalledWith(expect.any(String), { message: 'What is ANC?' }, expect.any(Function));
  });

  it('sends the category being browsed with each question', async () => {
    const user = userEvent.setup();
    const send = vi.fn<SendFn>(async () => {});
    render(<AssistantPanel send={send} category="speakers" />);

    await user.type(screen.getByLabelText('Your question'), 'Which is loudest?');
    await user.click(screen.getByRole('button', { name: 'Send' }));

    await waitFor(() => expect(send).toHaveBeenCalledTimes(1));
    expect(send).toHaveBeenLastCalledWith(
      expect.any(String),
      { message: 'Which is loudest?', category: 'speakers' },
      expect.any(Function),
    );
  });

  it('sends the selected products so the assistant can compare them', async () => {
    const user = userEvent.setup();
    const send = vi.fn<SendFn>(async () => {});
    render(<AssistantPanel send={send} selectedIds={['p1', 'p2']} />);

    await user.click(screen.getByRole('button', { name: 'Compare my 2 selected products' }));

    await waitFor(() => expect(send).toHaveBeenCalledTimes(1));
    expect(send).toHaveBeenLastCalledWith(
      expect.any(String),
      expect.objectContaining({ productIds: ['p1', 'p2'] }),
      expect.any(Function),
    );
  });

  it('offers the compare action only when at least two products are selected', () => {
    const { unmount } = render(<AssistantPanel send={vi.fn<SendFn>()} selectedIds={['p1']} />);
    expect(screen.queryByRole('button', { name: /selected products/ })).not.toBeInTheDocument();
    unmount();

    render(<AssistantPanel send={vi.fn<SendFn>()} selectedIds={['p1', 'p2']} />);
    expect(screen.getByRole('button', { name: 'Compare my 2 selected products' })).toBeInTheDocument();
  });

  it('restores the question and shows a friendly message when a generic failure happens', async () => {
    const user = userEvent.setup();
    const send = vi.fn<SendFn>(async () => {
      throw new TypeError('network down');
    });
    render(<AssistantPanel send={send} />);

    await user.type(screen.getByLabelText('Your question'), 'Find products under 3000');
    await user.click(screen.getByRole('button', { name: 'Send' }));

    expect(await screen.findByText('Assistant unavailable, try again.')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByLabelText('Your question')).toHaveValue('Find products under 3000'));
  });

  it('shows the server message for a client-side API error', async () => {
    const user = userEvent.setup();
    const send = vi.fn<SendFn>(async () => {
      throw new ApiError(429, 'Request limit reached for this session.');
    });
    render(<AssistantPanel send={send} />);

    await user.type(screen.getByLabelText('Your question'), 'hello');
    await user.click(screen.getByRole('button', { name: 'Send' }));

    expect(await screen.findByText('Request limit reached for this session.')).toBeInTheDocument();
  });
});
