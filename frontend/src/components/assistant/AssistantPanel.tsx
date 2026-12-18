import { type FormEvent, useEffect, useRef, useState } from 'react';
import { ApiError } from '../../api/client';
import { streamAssistant } from '../../api/shopiqApi';
import type { AssistantContext, AssistantEvent, AssistantRequest } from '../../api/types';
import { applyAssistantEvent, assistantPlaceholder, type ChatMessage, userMessage } from '../../lib/assistantState';
import { getSessionId } from '../../lib/session';
import { Button, Disclaimer } from '../ui';
import { CitationList } from './CitationList';
import { ToolActivity } from './ToolActivity';

export type SendFn = (
  sessionId: string,
  request: AssistantRequest,
  onEvent: (event: AssistantEvent) => void,
  signal?: AbortSignal,
) => Promise<void>;

export interface AssistantPanelProps {
  /** Injected for tests; defaults to the real streaming client. */
  send?: SendFn;
  /** The category being browsed. The catalogue tools look in it. */
  category?: string;
  /** Products the user selected for comparison. Sent with each question so the assistant can compare them. */
  selectedIds?: string[];
  /** The search and results on the page. Sent with each question so answers are about them. */
  context?: AssistantContext;
}

const UNAVAILABLE = 'Assistant unavailable, try again.';
const COMPARE_PROMPT = 'Compare the selected products and tell me which fits best, with the main trade-offs.';
const SUGGESTIONS = ['Which of these is the best value?', 'Explain the value score'];

const inputClass =
  'h-11 min-w-0 flex-1 rounded-full border border-stone-200 bg-white px-4 text-sm text-stone-900 shadow-sm placeholder:text-stone-400 focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-600/20';

/**
 * The buying assistant, shown inside the page it helps with rather than in a separate drawer. It answers
 * about the results on the page and, when products are selected, can compare them. Answers stream in with
 * the catalogue tools they used and their sources. If a question fails, its text goes back in the input.
 */
export function AssistantPanel({ send = streamAssistant, category, selectedIds = [], context }: AssistantPanelProps) {
  const [sessionId] = useState(getSessionId);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState('');
  const [busy, setBusy] = useState(false);
  const nextId = useRef(0);
  const bottomRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (messages.length > 0) {
      bottomRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'nearest' });
    }
  }, [messages.length]);

  function patchMessage(id: string, update: (message: ChatMessage) => ChatMessage) {
    setMessages((current) => current.map((m) => (m.id === id ? update(m) : m)));
  }

  async function submitPrompt(rawText: string) {
    const text = rawText.trim();
    if (text === '' || busy) return;

    const userId = `m${nextId.current++}`;
    const assistantId = `m${nextId.current++}`;
    setMessages((current) => [...current, userMessage(userId, text), assistantPlaceholder(assistantId)]);
    setInput('');
    setBusy(true);

    const request: AssistantRequest = {
      message: text,
      ...(category ? { category } : {}),
      ...(selectedIds.length > 0 ? { productIds: selectedIds } : {}),
      ...(context ? { context } : {}),
    };
    try {
      await send(sessionId, request, (ev) => patchMessage(assistantId, (m) => applyAssistantEvent(m, ev)));
      patchMessage(assistantId, (m) => (m.status === 'streaming' ? { ...m, status: 'done' } : m));
    } catch (err) {
      // Keep the question so the user can retry without retyping it.
      const detail = err instanceof ApiError && err.status !== 500 ? err.message : UNAVAILABLE;
      patchMessage(assistantId, (m) => ({ ...m, status: 'error', error: detail }));
      setInput(text);
    } finally {
      setBusy(false);
    }
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    void submitPrompt(input);
  }

  const canCompare = selectedIds.length >= 2;

  return (
    <section
      aria-labelledby="assistant-heading"
      className="space-y-4 rounded-2xl border border-l-4 border-white/80 border-l-teal-600 bg-white/85 p-4 shadow-[0_16px_40px_-28px_rgba(15,118,110,0.45)] sm:p-5"
    >
      <header className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 id="assistant-heading" className="text-base font-semibold text-stone-900">
          Ask about these results
        </h2>
        <p className="text-xs text-stone-500">Answers come from the catalogue tools and cite their sources.</p>
      </header>

      {messages.length > 0 && (
        <div className="max-h-96 space-y-4 overflow-y-auto pr-1" aria-live="polite">
          {messages.map((m) => (
            <AnswerBlock key={m.id} message={m} />
          ))}
          <div ref={bottomRef} />
        </div>
      )}

      {messages.length === 0 && (
        <div className="flex flex-wrap gap-1.5">
          {canCompare && (
            <button
              type="button"
              onClick={() => void submitPrompt(COMPARE_PROMPT)}
              className="rounded-full border border-teal-300 bg-teal-50 px-3 py-1.5 text-left text-xs font-semibold text-teal-900 transition-colors hover:bg-teal-100"
            >
              Compare my {selectedIds.length} selected products
            </button>
          )}
          {SUGGESTIONS.map((suggestion) => (
            <button
              key={suggestion}
              type="button"
              onClick={() => void submitPrompt(suggestion)}
              className="rounded-full border border-stone-200 bg-stone-50 px-3 py-1.5 text-left text-xs font-medium text-stone-700 transition-colors hover:border-teal-300 hover:bg-teal-50 hover:text-teal-900"
            >
              {suggestion}
            </button>
          ))}
        </div>
      )}

      <form onSubmit={handleSubmit} className="flex gap-2">
        <label htmlFor="assistant-input" className="sr-only">
          Your question
        </label>
        <input
          id="assistant-input"
          value={input}
          onChange={(e) => setInput(e.target.value)}
          maxLength={1000}
          placeholder={canCompare ? 'e.g. Which of my selected products has the better battery?' : 'e.g. Which of these is quietest?'}
          className={inputClass}
        />
        <Button type="submit" loading={busy} disabled={input.trim() === ''}>
          Send
        </Button>
      </form>
      <Disclaimer />
    </section>
  );
}

/** One exchange, laid out as plain text under the results rather than as chat bubbles. */
function AnswerBlock({ message }: { message: ChatMessage }) {
  if (message.role === 'user') {
    return (
      <p className="text-sm font-medium text-stone-700">
        <span className="sr-only">You: </span>
        {message.text}
      </p>
    );
  }
  return (
    <div className="space-y-2 border-l-2 border-teal-200 pl-3">
      {(message.text || message.status === 'streaming') && (
        <p className="whitespace-pre-wrap text-sm leading-6 text-stone-800">
          {message.text || 'Thinking…'}
        </p>
      )}
      {message.tools.length > 0 && <ToolActivity tools={message.tools} />}
      <CitationList citations={message.citations} />
      {message.status === 'error' && message.error && (
        <p role="alert" className="text-sm text-rose-700">
          {message.error}
        </p>
      )}
    </div>
  );
}
