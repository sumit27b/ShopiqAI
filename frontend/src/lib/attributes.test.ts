import { describe, expect, it } from 'vitest';
import type { AttributeDef } from '../api/types';
import { headphonesCategory, sampleProduct, speakersCategory } from '../test/fixtures';
import { attributeRows, comparisonAttributeRows, formatAttribute, hasRelevantCategorySpecs, highlightAttributes } from './attributes';

const flag: AttributeDef = { key: 'anc', label: 'Noise cancelling', kind: 'FLAG', unit: null };
const number: AttributeDef = { key: 'battery_hours', label: 'Battery life', kind: 'NUMBER', unit: 'h' };
const text: AttributeDef = { key: 'headphone_type', label: 'Type', kind: 'TEXT', unit: null };

describe('formatAttribute', () => {
  it('shows a flag as Yes or No', () => {
    expect(formatAttribute(flag, true)).toBe('Yes');
    expect(formatAttribute(flag, false)).toBe('No');
  });

  it('shows a number with its unit, and bare when the attribute has no unit', () => {
    expect(formatAttribute(number, 40)).toBe('40 h');
    expect(formatAttribute({ ...number, unit: null }, 40)).toBe('40');
  });

  it('shows text as it is', () => {
    expect(formatAttribute(text, 'Over-ear')).toBe('Over-ear');
  });

  it('shows Not provided for a missing or blank value of every kind', () => {
    expect(formatAttribute(flag, undefined)).toBe('Not provided');
    expect(formatAttribute(number, undefined)).toBe('Not provided');
    expect(formatAttribute(text, '')).toBe('Not provided');
  });
});

describe('attributeRows', () => {
  it('lists one product in the category definition order, with formatted values', () => {
    const rows = attributeRows([sampleProduct], [headphonesCategory]);

    expect(rows.map((row) => row.key)).toEqual(headphonesCategory.attributes.map((attribute) => attribute.key));
    expect(rows.find((row) => row.key === 'anc')?.values).toEqual(['Yes']);
    expect(rows.find((row) => row.key === 'battery_hours')?.values).toEqual(['40 h']);
  });

  it('shows Not provided for an attribute the product has no value for', () => {
    const product = { ...sampleProduct, attributes: { wireless: false } };
    const rows = attributeRows([product], [headphonesCategory]);

    expect(rows.find((row) => row.key === 'battery_hours')?.values).toEqual(['Not provided']);
    expect(rows.find((row) => row.key === 'wireless')?.values).toEqual(['No']);
  });

  it('puts products from different categories in one table, with Not provided where a category lacks the attribute', () => {
    const speaker = {
      ...sampleProduct,
      id: '9',
      category: 'speakers',
      attributes: { bluetooth: true, power_watts: 20 },
    };
    const rows = attributeRows([sampleProduct, speaker], [headphonesCategory, speakersCategory]);

    expect(rows.find((row) => row.key === 'anc')?.values).toEqual(['Yes', 'Not provided']);
    expect(rows.find((row) => row.key === 'bluetooth')?.values).toEqual(['Not provided', 'Yes']);
    expect(rows.find((row) => row.key === 'power_watts')?.values).toEqual(['Not provided', '20 W']);
  });
});

describe('highlightAttributes', () => {
  it('takes the first attributes that have a value, in definition order, up to the limit', () => {
    const highlights = highlightAttributes(sampleProduct, headphonesCategory);

    expect(highlights.map((highlight) => highlight.label)).toEqual(['Type', 'Wireless', 'Noise cancelling', 'Battery life']);
    expect(highlights.map((highlight) => highlight.value)).toEqual(['Over-ear', 'Yes', 'Yes', '40 h']);
  });

  it('skips attributes the product has no value for', () => {
    const product = { ...sampleProduct, attributes: { battery_hours: 12, weight_grams: 300 } };
    const highlights = highlightAttributes(product, headphonesCategory);

    expect(highlights.map((highlight) => highlight.label)).toEqual(['Battery life', 'Weight']);
  });
});

describe('hasRelevantCategorySpecs & comparisonAttributeRows', () => {
  it('treats live non-headphone items without attributes as irrelevant to headphone specs', () => {
    const sneaker = {
      ...sampleProduct,
      id: 'live-123',
      displayName: 'layasa Men Sneaker Shoes (Amazon.in)',
      attributes: {},
    };
    const liveHeadphone = {
      ...sampleProduct,
      id: 'live-456',
      displayName: 'Sony WH-1000XM5 Wireless Headphones',
      attributes: {},
    };

    expect(hasRelevantCategorySpecs(sneaker, headphonesCategory)).toBe(false);
    expect(hasRelevantCategorySpecs(liveHeadphone, headphonesCategory)).toBe(true);
    expect(comparisonAttributeRows([sneaker], [headphonesCategory])).toEqual([]);
  });
});
