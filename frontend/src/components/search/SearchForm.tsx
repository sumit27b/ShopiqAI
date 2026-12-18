import { type FormEvent, useEffect, useState } from 'react';
import type { Category } from '../../api/types';
import { defaultCategory, findCategory } from '../../lib/categories';
import { Button, SelectField, TextField } from '../ui';

export interface SearchFormProps {
  categories: Category[];
  initialQuery?: string;
  initialBudget?: string;
  /** Category to start with. A missing or unknown key starts with the first category. */
  initialCategory?: string;
  loading?: boolean;
  onSubmit: (query: string, budget: number | undefined, category: string) => void;
}

/**
 * Free-text request, an optional budget and, when there is more than one category, the category to
 * search. Validates the budget before submitting, so a typo never reaches the backend as a wrong number.
 */
export function SearchForm({
  categories,
  initialQuery = '',
  initialBudget = '',
  initialCategory,
  loading = false,
  onSubmit,
}: SearchFormProps) {
  const [query, setQuery] = useState(initialQuery);
  const [budgetText, setBudgetText] = useState(initialBudget);
  const [categoryKey, setCategoryKey] = useState(() => (findCategory(categories, initialCategory) ?? defaultCategory(categories)).key);
  const [budgetError, setBudgetError] = useState<string | undefined>();
  const showCategory = categories.length > 1;

  useEffect(() => {
    setQuery(initialQuery);
  }, [initialQuery]);

  useEffect(() => {
    setBudgetText(initialBudget);
  }, [initialBudget]);

  useEffect(() => {
    if (initialCategory !== undefined) {
      setCategoryKey((findCategory(categories, initialCategory) ?? defaultCategory(categories)).key);
    }
  }, [categories, initialCategory]);

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const trimmed = budgetText.replace(/[₹,\s]/g, '');
    if (trimmed === '') {
      setBudgetError(undefined);
      onSubmit(query.trim(), undefined, categoryKey);
      return;
    }
    const value = Number(trimmed);
    if (!Number.isFinite(value) || value <= 0) {
      setBudgetError('Enter a budget in rupees, for example 5000.');
      return;
    }
    setBudgetError(undefined);
    onSubmit(query.trim(), value, categoryKey);
  }

  return (
    <form
      onSubmit={handleSubmit}
      className={`grid gap-4 md:items-start ${showCategory ? 'md:grid-cols-[1fr_11rem_10rem_auto]' : 'md:grid-cols-[1fr_12rem_auto]'}`}
      aria-label="Search products"
    >
      <TextField
        label="What do you need?"
        name="query"
        placeholder="Search any product via Serper (e.g. Sony headphones, iPhone 16, mechanical keyboard)"
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        maxLength={300}
      />
      {showCategory && (
        <SelectField
          label="Category"
          name="category"
          value={categoryKey}
          onChange={(e) => setCategoryKey(e.target.value)}
          options={categories.map((category) => ({ value: category.key, label: category.label }))}
        />
      )}
      <TextField
        label="Budget (INR)"
        name="budget"
        inputMode="numeric"
        placeholder="5000"
        value={budgetText}
        onChange={(e) => setBudgetText(e.target.value)}
        hint="Optional. Leave blank to use a budget from your text, if any."
        error={budgetError}
      />
      {/* Sits on the same row as the inputs: the label above them is 26px tall (20px line + 6px gap). */}
      <Button type="submit" loading={loading} size="md" className="md:mt-6.5">
        Search
      </Button>
    </form>
  );
}
