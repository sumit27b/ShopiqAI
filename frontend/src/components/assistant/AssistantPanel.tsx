import { type FormEvent, useEffect, useRef, useState } from 'react';
import { ApiError } from '../../api/client';
import { streamAssistant } from '../../api/shopiqApi';
import type { AssistantEvent, AssistantRequest, Category } from '../../api/types';
import { applyAssistantEvent, assistantPlaceholder, type ChatMessage, userMessage } from '../../lib/assistantState';
import { getSessionId } from '../../lib/session';
import { Button, Disclaimer, SelectField } from '../ui';
import { MessageBubble } from './MessageBubble';

export type SendFn = (
  sessionId: string,
  request: AssistantRequest,
  onEvent: (event: AssistantEvent) => void,
  signal?: AbortSignal,
) => Promise<void>;

export interface AssistantPanelProps {
  /** Injected for tests; defaults to the real streaming client. */
  send?: SendFn;
  /** Categories the assistant can be asked about. A category is sent only when one is chosen. */
  categories?: Category[];
  onClose?: () => void;
}

const UNAVAILABLE = 'Assistant unavailable, try again.';
const ANY_CATEGORY = '';

const inputClass =
  'h-11 min-w-0 flex-1 rounded-full border border-stone-200 bg-white px-4 text-sm text-stone-900 shadow-sm placeholder:text-stone-400 focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-600/20';

/**
 * Chat panel for buying questions and catalogue lookups. Replies stream in; tool calls and sources
 * appear as they happen. If the assistant fails, the user's text goes back in the input so nothing is lost.
 */
export function AssistantPanel({ send = streamAssistant, categories = [], onClose }: AssistantPanelProps) {
  const [sessionId] = useState(getSessionId);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState('');
  const [busy, setBusy] = useState(false);
  const [categoryKey, setCategoryKey] = useState(ANY_CATEGORY);
  const nextId = useRef(0);
  const bottomRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'end' });
  }, [messages]);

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

    const request: AssistantRequest = categoryKey === ANY_CATEGORY ? { message: text } : { message: text, category: categoryKey };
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

  return (
    <section
      aria-labelledby="assistant-heading"
      className="flex min-h-0 flex-1 flex-col gap-4 rounded-3xl border border-white/80 bg-white/90 p-4 shadow-[0_20px_40px_-28px_rgba(15,118,110,0.5)] backdrop-blur-sm sm:p-5"
    >
      <header className="flex items-center justify-between gap-3">
        <h2 id="assistant-heading" className="text-xl font-semibold text-stone-900">
          Buying assistant
        </h2>
        {onClose && (
          <Button variant="ghost" size="sm" onClick={onClose} aria-label="Close assistant">
            Close
          </Button>
        )}
      </header>

      <div className="min-h-0 flex-1 space-y-3 overflow-y-auto pr-1" aria-live="polite">
        {messages.length === 0 ? (
          <div className="space-y-3">
            <p className="text-sm leading-6 text-stone-600">
              Ask about buying terms, like "What does a value score mean?", or live product searches, like "Best ANC headphones under ₹15,000".
            </p>
            <div className="flex flex-wrap gap-1.5">
              {[
                'Best ANC headphones under ₹15,000',
                'Find wireless headphones under ₹5,000',
                'What does a value score mean?',
              ].map((suggestion) => (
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
          </div>
        ) : (
          messages.map((m) => <MessageBubble key={m.id} message={m} />)
        )}
        <div ref={bottomRef} />
      </div>

      {categories.length > 1 && (
        <SelectField
          label="Category for questions"
          value={categoryKey}
          onChange={(e) => setCategoryKey(e.target.value)}
          options={[
            { value: ANY_CATEGORY, label: 'Any category' },
            ...categories.map((category) => ({ value: category.key, label: category.label })),
          ]}
        />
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
          placeholder="Ask a buying question"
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
