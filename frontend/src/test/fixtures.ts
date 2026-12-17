import type { Category, ScoredProduct } from '../api/types';

/** The sample category, shaped as GET /api/categories returns it. */
export const headphonesCategory: Category = {
  key: 'headphones',
  label: 'Headphones',
  attributes: [
    { key: 'headphone_type', label: 'Type', kind: 'TEXT', unit: null },
    { key: 'wireless', label: 'Wireless', kind: 'FLAG', unit: null },
    { key: 'anc', label: 'Noise cancelling', kind: 'FLAG', unit: null },
    { key: 'battery_hours', label: 'Battery life', kind: 'NUMBER', unit: 'h' },
    { key: 'weight_grams', label: 'Weight', kind: 'NUMBER', unit: 'g' },
    { key: 'foldable', label: 'Foldable', kind: 'FLAG', unit: null },
    { key: 'bluetooth_version', label: 'Bluetooth version', kind: 'TEXT', unit: null },
  ],
  priorities: [
    { key: 'battery', label: 'Battery life' },
    { key: 'comfort', label: 'Comfort' },
    { key: 'anc', label: 'Noise cancelling' },
    { key: 'travel', label: 'Travel' },
    { key: 'wireless', label: 'Wireless' },
  ],
  defaultPriorities: ['battery', 'comfort'],
};

/** A second, test-only category. It shares no attribute keys with the sample, so it proves nothing is hard-coded. */
export const speakersCategory: Category = {
  key: 'speakers',
  label: 'Speakers',
  attributes: [
    { key: 'speaker_type', label: 'Style', kind: 'TEXT', unit: null },
    { key: 'bluetooth', label: 'Bluetooth', kind: 'FLAG', unit: null },
    { key: 'waterproof', label: 'Waterproof', kind: 'FLAG', unit: null },
    { key: 'power_watts', label: 'Power', kind: 'NUMBER', unit: 'W' },
  ],
  priorities: [
    { key: 'power', label: 'Power' },
    { key: 'portable', label: 'Portable' },
  ],
  defaultPriorities: ['power'],
};

/** A realistic search result in the sample category. Mirrors the shape the backend returns. */
export const sampleProduct: ScoredProduct = {
  id: '1',
  category: 'headphones',
  brand: 'Sonaro',
  model: 'Pulse X3',
  displayName: 'Sonaro Pulse X3',
  attributes: {
    headphone_type: 'Over-ear',
    wireless: true,
    anc: true,
    battery_hours: 40,
    weight_grams: 250,
    foldable: true,
    bluetooth_version: '5.3',
  },
  bestListing: {
    source: 'sample',
    sourceLabel: 'Sample data',
    sourceProductId: 'SP-001',
    title: 'Sonaro Pulse X3',
    price: 4999,
    currency: 'INR',
    retrievedAt: '2026-12-15T08:00:00Z',
  },
  listings: [],
  reviewCount: 4,
  score: {
    total: 81,
    factors: [
      { name: 'Spec fit', weightPercent: 40, score: 85, explanation: 'Battery, ANC and weight are known.' },
    ],
    warnings: [],
  },
};
