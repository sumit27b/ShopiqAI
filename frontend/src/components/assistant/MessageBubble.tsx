import type { ChatMessage } from '../../lib/assistantState';
import { CitationList } from './CitationList';
import { ToolActivity } from './ToolActivity';

export function MessageBubble({ message }: { message: ChatMessage }) {
  const isUser = message.role === 'user';
  return (
    <div className={`flex ${isUser ? 'justify-end' : 'justify-start'}`}>
      <div
        className={[
          'max-w-[90%] rounded-2xl px-4 py-2.5 text-sm leading-relaxed',
          isUser ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-900',
        ].join(' ')}
      >
        <span className="sr-only">{isUser ? 'You: ' : 'Assistant: '}</span>
        {message.text && <p className="whitespace-pre-wrap">{message.text}</p>}
        {!isUser && message.status === 'streaming' && !message.text && (
          <p className="text-slate-500" aria-live="polite">Thinking…</p>
        )}
        {!isUser && message.tools.length > 0 && <div className="mt-2"><ToolActivity tools={message.tools} /></div>}
        {!isUser && <CitationList citations={message.citations} />}
        {message.status === 'error' && message.error && (
          <p role="alert" className="mt-2 text-rose-700">{message.error}</p>
        )}
      </div>
    </div>
  );
}
