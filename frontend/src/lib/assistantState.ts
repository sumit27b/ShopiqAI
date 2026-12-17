import type { AssistantEvent, Citation } from '../api/types';

export interface ToolActivity {
  tool: string;
  state: 'started' | 'finished' | 'failed';
}

export interface ChatMessage {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  citations: Citation[];
  tools: ToolActivity[];
  status: 'streaming' | 'done' | 'error';
  error?: string;
}

export function userMessage(id: string, text: string): ChatMessage {
  return { id, role: 'user', text, citations: [], tools: [], status: 'done' };
}

export function assistantPlaceholder(id: string): ChatMessage {
  return { id, role: 'assistant', text: '', citations: [], tools: [], status: 'streaming' };
}

/**
 * Pure reducer from one stream event to the next message state. A tool event updates the matching
 * entry in place, so "started" becomes "finished" rather than producing two rows.
 */
export function applyAssistantEvent(message: ChatMessage, event: AssistantEvent): ChatMessage {
  switch (event.event) {
    case 'citations':
      return { ...message, citations: event.data.citations };
    case 'tool': {
      const { tool, state } = event.data;
      const existing = message.tools.findIndex((t) => t.tool === tool);
      const tools =
        existing === -1
          ? [...message.tools, { tool, state }]
          : message.tools.map((t, index) => (index === existing ? { tool, state } : t));
      return { ...message, tools };
    }
    case 'token':
      return { ...message, text: message.text + event.data.text };
    case 'error':
      return { ...message, status: 'error', error: event.data.message };
    case 'done':
      return message.status === 'error' ? message : { ...message, status: 'done' };
  }
}

/** Human label for a tool name, e.g. "search_products" becomes "Searching the catalogue". */
export function toolLabel(tool: string): string {
  const labels: Record<string, string> = {
    search_products: 'Searching the catalogue',
    get_product_details: 'Reading product details',
    compare_products: 'Comparing products',
    optimise_basket: 'Building a basket',
  };
  return labels[tool] ?? tool.replace(/_/g, ' ');
}
