import type { AttributeDef, Category } from '../api/types';

/** Finds a category by key. A missing or unknown key gives undefined. */
export function findCategory(categories: readonly Category[], key: string | null | undefined): Category | undefined {
  if (!key) return undefined;
  return categories.find((category) => category.key === key);
}

/** The first category, which the backend uses when a request names none. */
export function defaultCategory(categories: readonly Category[]): Category {
  const first = categories[0];
  if (!first) throw new Error('No product categories are available.');
  return first;
}

/** Label for a priority key. Falls back to the key when the category does not name it. */
export function priorityLabel(category: Category | undefined, key: string): string {
  return category?.priorities.find((priority) => priority.key === key)?.label ?? key;
}

/** The attributes a basket can require: FLAG (must have) and NUMBER (minimum). TEXT is never required. */
export function requirementAttributes(category: Category): AttributeDef[] {
  return category.attributes.filter((attribute) => attribute.kind === 'FLAG' || attribute.kind === 'NUMBER');
}

/** Readable name for the constraint that blocked a basket: an attribute key, "budget", or null. */
export function constraintLabel(category: Category | undefined, constraint: string | null): string {
  if (constraint === null) return 'the request';
  if (constraint === 'budget') return 'the budget';
  return category?.attributes.find((attribute) => attribute.key === constraint)?.label ?? constraint;
}
