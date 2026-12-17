import type { AssistantEvent } from './types';

/**
 * Incremental parser for the text/event-stream format. Feed it chunks as they arrive; it calls
 * `onEvent` for each complete event. Pure and framework-free so it can be unit-tested.
 */
export function createSseParser(onEvent: (name: string, data: string) => void) {
  let buffer = '';

  return {
    feed(chunk: string): void {
      buffer += chunk.replace(/\r\n/g, '\n');
      let boundary = buffer.indexOf('\n\n');
      while (boundary !== -1) {
        const raw = buffer.slice(0, boundary);
        buffer = buffer.slice(boundary + 2);
        dispatch(raw, onEvent);
        boundary = buffer.indexOf('\n\n');
      }
    },
    /** Flushes a final event that was not terminated by a blank line. */
    end(): void {
      if (buffer.trim().length > 0) {
        dispatch(buffer, onEvent);
      }
      buffer = '';
    },
  };
}

function dispatch(block: string, onEvent: (name: string, data: string) => void): void {
  let name = 'message';
  const dataLines: string[] = [];
  for (const line of block.split('\n')) {
    if (line.startsWith(':') || line.length === 0) {
      continue; // comment or blank
    }
    const colon = line.indexOf(':');
    const field = colon === -1 ? line : line.slice(0, colon);
    const value = colon === -1 ? '' : line.slice(colon + 1).replace(/^ /, '');
    if (field === 'event') {
      name = value;
    } else if (field === 'data') {
      dataLines.push(value);
    }
  }
  if (dataLines.length > 0) {
    onEvent(name, dataLines.join('\n'));
  }
}

/** Parses a raw SSE event into a typed assistant event. Unknown events are ignored. */
export function toAssistantEvent(name: string, data: string): AssistantEvent | null {
  let payload: unknown;
  try {
    payload = JSON.parse(data);
  } catch {
    return null;
  }
  switch (name) {
    case 'citations':
    case 'tool':
    case 'token':
    case 'error':
    case 'done':
      return { event: name, data: payload } as AssistantEvent;
    default:
      return null;
  }
}
