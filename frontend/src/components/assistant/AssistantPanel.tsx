import { type FormEvent, useRef, useState } from 'react';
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
  'h-10 min-w-0 flex-1 rounded-lg border border-slate-300 bg-white px-3 text-sm text-slate-900 shadow-sm placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/25';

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

  function patchMessage(id: string, update: (message: ChatMessage) => ChatMessage) {
    setMessages((current) => current.map((m) => (m.id === id ? update(m) : m)));
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const text = input.trim();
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

  return (
    <section
      aria-labelledby="assistant-heading"
      className="flex min-h-0 flex-1 flex-col gap-4 rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-5"
    >
      <header className="flex items-center justify-between gap-3">
        <h2 id="assistant-heading" className="text-base font-semibold text-slate-900">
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
          <p className="text-sm leading-6 text-slate-600">
            Ask about buying terms, like "What does a value score mean?", or about the catalogue, like "Find products under ₹3,000".
          </p>
        ) : (
          messages.map((m) => <MessageBubble key={m.id} message={m} />)
        )}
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
