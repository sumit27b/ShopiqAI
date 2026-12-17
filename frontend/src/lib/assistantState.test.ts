import { describe, expect, it } from 'vitest';
import { applyAssistantEvent, assistantPlaceholder, toolLabel } from './assistantState';

describe('applyAssistantEvent', () => {
  it('appends streamed tokens in order', () => {
    let message = assistantPlaceholder('a');
    message = applyAssistantEvent(message, { event: 'token', data: { text: 'Hello ' } });
    message = applyAssistantEvent(message, { event: 'token', data: { text: 'there' } });
    expect(message.text).toBe('Hello there');
  });

  it('updates a tool entry in place rather than adding a second row', () => {
    let message = assistantPlaceholder('a');
    message = applyAssistantEvent(message, { event: 'tool', data: { tool: 'search_products', state: 'started' } });
    message = applyAssistantEvent(message, { event: 'tool', data: { tool: 'search_products', state: 'finished' } });
    expect(message.tools).toEqual([{ tool: 'search_products', state: 'finished' }]);
  });

  it('keeps an error status even when a done event follows', () => {
    let message = assistantPlaceholder('a');
    message = applyAssistantEvent(message, { event: 'error', data: { message: 'offline' } });
    message = applyAssistantEvent(message, { event: 'done', data: {} });
    expect(message.status).toBe('error');
    expect(message.error).toBe('offline');
  });

  it('marks a successful stream as done', () => {
    const message = applyAssistantEvent(assistantPlaceholder('a'), { event: 'done', data: {} });
    expect(message.status).toBe('done');
  });
});

describe('toolLabel', () => {
  it('gives a readable label and falls back to the raw name', () => {
    expect(toolLabel('optimise_basket')).toBe('Building a basket');
    expect(toolLabel('some_other_tool')).toBe('some other tool');
  });
});
