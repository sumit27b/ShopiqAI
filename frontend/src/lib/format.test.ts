import { describe, expect, it } from 'vitest';
import { formatINR, scoreTone } from './format';

describe('formatINR', () => {
  it('uses rupee symbol, Indian digit grouping and no decimals', () => {
    expect(formatINR(4999)).toBe('₹4,999');
    expect(formatINR(100000)).toBe('₹1,00,000');
  });
});

describe('scoreTone', () => {
  it('maps the value score bands', () => {
    expect(scoreTone(70)).toBe('good');
    expect(scoreTone(45)).toBe('fair');
    expect(scoreTone(44)).toBe('low');
  });
});
