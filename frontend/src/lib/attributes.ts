import type { AttributeDef, AttributeValue, Category, ScoredProduct } from '../api/types';
import { findCategory } from './categories';

export const NOT_PROVIDED = 'Not provided';

const HEADPHONE_TITLE_PATTERN =
  /\b(headphone|headphones|headset|headsets|earphone|earphones|earbud|earbuds|airpod|airpods|neckband|tws|over-ear|on-ear|in-ear)\b/i;

/**
 * Returns true when the category's specification schema applies to this product.
 * Sample catalogue items always match their declared category; live items fall back to the default
 * category in the backend, so non-matching live products (e.g. shoes or laptops when only headphones
 * is configured) should not display irrelevant headphone specs.
 */
export function hasRelevantCategorySpecs(product: ScoredProduct, category: Category | undefined): boolean {
  if (!category) return false;
  if (!product.id.startsWith('live-')) return true;
  if (Object.keys(product.attributes).length > 0) return true;
  if (category.key === 'headphones') {
    return HEADPHONE_TITLE_PATTERN.test(product.displayName);
  }
  return false;
}

/**
 * Shows one attribute value by its kind: FLAG as Yes or No, NUMBER with its unit, TEXT as it is.
 * A missing or blank value shows as "Not provided".
 */
export function formatAttribute(def: AttributeDef, value: AttributeValue | undefined): string {
  if (value === undefined || value === null || value === '') return NOT_PROVIDED;
  switch (def.kind) {
    case 'FLAG':
      if (typeof value === 'boolean') return value ? 'Yes' : 'No';
      return String(value);
    case 'NUMBER':
      return def.unit ? `${value} ${def.unit}` : String(value);
    case 'TEXT':
      return String(value);
    default:
      return String(value);
  }
}

/** One specification row: the attribute and its formatted value for each product, in product order. */
export interface AttributeRow {
  key: string;
  label: string;
  values: string[];
}

/**
 * Rows for a specification table, in the category's definition order. With products from more than
 * one category, the rows are the union of their attributes: a row takes its label from the first
 * category that defines it, and a product whose category does not define it shows "Not provided".
 */
export function attributeRows(products: readonly ScoredProduct[], categories: readonly Category[]): AttributeRow[] {
  const defs: AttributeDef[] = [];
  const seen = new Set<string>();
  for (const product of products) {
    for (const def of findCategory(categories, product.category)?.attributes ?? []) {
      if (!seen.has(def.key)) {
        seen.add(def.key);
        defs.push(def);
      }
    }
  }
  return defs.map((def) => ({
    key: def.key,
    label: def.label,
    values: products.map((product) => {
      const own = findCategory(categories, product.category)?.attributes.find((attribute) => attribute.key === def.key);
      return own ? formatAttribute(own, product.attributes[def.key]) : NOT_PROVIDED;
    }),
  }));
}

/**
 * Builds comparison specification rows only for categories that actually apply to at least one
 * compared product, avoiding empty headphone spec rows when comparing unrelated live items.
 */
export function comparisonAttributeRows(products: readonly ScoredProduct[], categories: readonly Category[]): AttributeRow[] {
  const relevantProducts = products.filter((product) =>
    hasRelevantCategorySpecs(product, findCategory(categories, product.category)),
  );
  if (relevantProducts.length === 0) return [];

  const defs: AttributeDef[] = [];
  const seen = new Set<string>();
  for (const product of relevantProducts) {
    for (const def of findCategory(categories, product.category)?.attributes ?? []) {
      if (!seen.has(def.key)) {
        seen.add(def.key);
        defs.push(def);
      }
    }
  }
  return defs.map((def) => ({
    key: def.key,
    label: def.label,
    values: products.map((product) => {
      const category = findCategory(categories, product.category);
      if (!hasRelevantCategorySpecs(product, category)) return NOT_PROVIDED;
      const own = category?.attributes.find((attribute) => attribute.key === def.key);
      return own ? formatAttribute(own, product.attributes[def.key]) : NOT_PROVIDED;
    }),
  }));
}

export interface AttributeHighlight {
  key: string;
  label: string;
  value: string;
}

/** The first attributes that have a value, in definition order. Used for compact product cards. */
export function highlightAttributes(
  product: ScoredProduct,
  category: Category | undefined,
  limit = 4,
): AttributeHighlight[] {
  const highlights: AttributeHighlight[] = [];
  for (const def of category?.attributes ?? []) {
    const value = product.attributes[def.key];
    if (value === undefined || value === '') continue;
    highlights.push({ key: def.key, label: def.label, value: formatAttribute(def, value) });
    if (highlights.length >= limit) break;
  }
  return highlights;
}
