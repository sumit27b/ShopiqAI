import { describe, expect, it } from 'vitest';
import { createSseParser, toAssistantEvent } from './sse';

describe('createSseParser', () => {
  it('joins an event that arrives split across chunks', () => {
    const events: [string, string][] = [];
    const parser = createSseParser((name, data) => events.push([name, data]));

    parser.feed('event: token\ndata: {"text":"Hel');
    parser.feed('lo"}\n\nevent: done\ndata: {}\n\n');

    expect(events).toEqual([
      ['token', '{"text":"Hello"}'],
      ['done', '{}'],
    ]);
  });

  it('handles CRLF line endings and ignores comment lines', () => {
    const events: [string, string][] = [];
    const parser = createSseParser((name, data) => events.push([name, data]));

    parser.feed(': keep-alive\r\nevent: error\r\ndata: {"message":"x"}\r\n\r\n');

    expect(events).toEqual([['error', '{"message":"x"}']]);
  });

  it('flushes a final event that was not followed by a blank line', () => {
    const events: [string, string][] = [];
    const parser = createSseParser((name, data) => events.push([name, data]));

    parser.feed('event: done\ndata: {}');
    expect(events).toHaveLength(0);
    parser.end();

    expect(events).toEqual([['done', '{}']]);
  });
});

describe('toAssistantEvent', () => {
  it('returns a typed event for known names', () => {
    expect(toAssistantEvent('token', '{"text":"hi"}')).toEqual({ event: 'token', data: { text: 'hi' } });
  });

  it('ignores unknown event names and malformed JSON', () => {
    expect(toAssistantEvent('ping', '{}')).toBeNull();
    expect(toAssistantEvent('token', '{not json')).toBeNull();
  });
});
