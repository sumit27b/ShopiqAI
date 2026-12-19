import type { Category, SearchQuery } from '../../api/types';
import { findCategory, priorityLabel } from '../../lib/categories';
import { formatINR } from '../../lib/format';
import { Badge } from '../ui';

/**
 * Shows how the request was understood, so the user can see (and correct) the category, the budget,
 * the priorities and any brand that was applied.
 */
export function InterpretedQuery({ query, categories }: { query: SearchQuery; categories: Category[] }) {
  const category = findCategory(categories, query.category);
  const mentionsCategory =
    category !== undefined &&
    (categories.length > 1 ||
      query.priorities.length > 0 ||
      new RegExp(`\\b(${category.key}|${category.label})\\b`, 'i').test(query.text));
  const chips: string[] = [];
  if (category && mentionsCategory) chips.push(`Category: ${category.label}`);
  if (query.minBudget !== null && query.budget !== null) {
    chips.push(`Budget ${formatINR(query.minBudget)} to ${formatINR(query.budget)}`);
  } else if (query.budget !== null) {
    chips.push(`Budget ${formatINR(query.budget)}`);
  } else if (query.minBudget !== null) {
    chips.push(`Above ${formatINR(query.minBudget)}`);
  }
  if (query.priorities.length > 0) {
    chips.push(`Priorities: ${query.priorities.map((key) => priorityLabel(category, key)).join(', ')}`);
  }
  for (const brand of query.brands) chips.push(`Brand ${brand}`);
  if (chips.length === 0) return null;
  return (
    <div className="flex flex-wrap items-center gap-2 text-sm text-slate-600" aria-label="How your request was understood">
      <span className="text-slate-600">Understood as:</span>
      {chips.map((chip) => (
        <Badge key={chip}>{chip}</Badge>
      ))}
    </div>
  );
}
