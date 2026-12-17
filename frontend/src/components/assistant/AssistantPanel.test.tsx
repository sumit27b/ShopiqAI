import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../api/client';
import { headphonesCategory, speakersCategory } from '../../test/fixtures';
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

  it('sends the chosen category with the message, and no category while "Any category" is kept', async () => {
    const user = userEvent.setup();
    const send = vi.fn<SendFn>(async () => {});
    render(<AssistantPanel send={send} categories={[headphonesCategory, speakersCategory]} />);

    await user.type(screen.getByLabelText('Your question'), 'Which is loudest?');
    await user.click(screen.getByRole('button', { name: 'Send' }));
    await waitFor(() => expect(send).toHaveBeenCalledTimes(1));
    expect(send).toHaveBeenLastCalledWith(expect.any(String), { message: 'Which is loudest?' }, expect.any(Function));

    await user.selectOptions(screen.getByLabelText('Category for questions'), 'speakers');
    await user.type(screen.getByLabelText('Your question'), 'Which is loudest now?');
    await user.click(screen.getByRole('button', { name: 'Send' }));
    await waitFor(() => expect(send).toHaveBeenCalledTimes(2));
    expect(send).toHaveBeenLastCalledWith(
      expect.any(String),
      { message: 'Which is loudest now?', category: 'speakers' },
      expect.any(Function),
    );
  });

  it('shows the category choice only when there are several categories', () => {
    const { unmount } = render(<AssistantPanel send={vi.fn<SendFn>()} categories={[headphonesCategory]} />);
    expect(screen.queryByLabelText('Category for questions')).not.toBeInTheDocument();
    unmount();

    render(<AssistantPanel send={vi.fn<SendFn>()} categories={[headphonesCategory, speakersCategory]} />);
    expect(screen.getByLabelText('Category for questions')).toHaveValue('');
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
