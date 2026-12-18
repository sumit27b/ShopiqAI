import { type FormEvent, useEffect, useRef, useState } from 'react';
import { ApiError } from '../../api/client';
import { streamAssistant } from '../../api/shopiqApi';
import type { AssistantContext, AssistantEvent, AssistantRequest } from '../../api/types';
import { applyAssistantEvent, assistantPlaceholder, type ChatMessage, userMessage } from '../../lib/assistantState';
import { getSessionId } from '../../lib/session';
import { Button, Disclaimer } from '../ui';
import { MarkdownText } from '../ui';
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
const SUGGESTIONS = [
  'Which of these is the best value?',
  'Spot any hidden trade-offs before I buy',
  'Is it worth stretching my budget?',
  'Explain the value score',
];
const TYPING_PROMPTS = [
  'Which one is actually worth the price?',
  'Spot any hidden trade-offs before I buy...',
  'Compare the top 2 picks for everyday use',
  'Should I stretch my budget or save here?',
];

const inputClass =
  'h-11 min-w-0 flex-1 rounded-full border border-teal-200/80 bg-white px-4 text-sm text-stone-900 shadow-sm placeholder:text-stone-400 focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-600/20';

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
  const [typedPlaceholder, setTypedPlaceholder] = useState('');
  const nextId = useRef(0);
  const bottomRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (input !== '' || messages.length > 0) return;
    let promptIdx = 0;
    let charIdx = 0;
    let deleting = false;
    let timeoutId: number;

    const tick = () => {
      const target = TYPING_PROMPTS[promptIdx] ?? '';
      if (!deleting) {
        charIdx++;
        setTypedPlaceholder(target.slice(0, charIdx));
        if (charIdx >= target.length) {
          deleting = true;
          timeoutId = window.setTimeout(tick, 1800);
          return;
        }
        timeoutId = window.setTimeout(tick, 38);
      } else {
        charIdx--;
        setTypedPlaceholder(target.slice(0, Math.max(0, charIdx)));
        if (charIdx <= 0) {
          deleting = false;
          promptIdx = (promptIdx + 1) % TYPING_PROMPTS.length;
          timeoutId = window.setTimeout(tick, 350);
          return;
        }
        timeoutId = window.setTimeout(tick, 20);
      }
    };

    timeoutId = window.setTimeout(tick, 400);
    return () => window.clearTimeout(timeoutId);
  }, [input, messages.length]);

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
      className="ai-sparkle-border rounded-3xl p-[1.5px]"
    >
      <div className="space-y-3.5 rounded-[calc(1.5rem-1.5px)] bg-gradient-to-br from-white via-white to-teal-50/45 p-4 backdrop-blur-md sm:p-5">
        <header className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <span className="relative flex size-2.5" aria-hidden="true">
              <span className="absolute inline-flex size-full animate-ping rounded-full bg-emerald-400 opacity-75" />
              <span className="relative inline-flex size-2.5 rounded-full bg-emerald-500" />
            </span>
            <h2 id="assistant-heading" className="text-base font-semibold text-stone-900">
              Ask about these results
            </h2>
          </div>
          <p className="text-xs text-stone-500">
            Before you decide — check hidden trade-offs, price-vs-spec gaps, or get a quick verdict.
          </p>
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
          placeholder={
            canCompare
              ? 'Compare my selected products — which one is the smarter buy?'
              : typedPlaceholder || 'Ask about trade-offs, best value, or which to pick...'
          }
          className={inputClass}
        />
        <Button type="submit" loading={busy} disabled={input.trim() === ''}>
          Send
        </Button>
      </form>
      <Disclaimer />
      </div>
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
      {(message.text || message.status === 'streaming') &&
        (message.text ? (
          <MarkdownText text={message.text} />
        ) : (
          <p className="text-sm leading-6 text-stone-500">Thinking…</p>
        ))}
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
