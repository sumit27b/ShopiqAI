import { type FormEvent, useState } from 'react';
import type { AttributeDef, BasketRequest, BasketRequirements, Category } from '../../api/types';
import { defaultCategory, findCategory, priorityLabel, requirementAttributes } from '../../lib/categories';
import { Button, SelectField, TextField } from '../ui';

export interface BasketFormProps {
  categories: Category[];
  loading?: boolean;
  onSubmit: (request: BasketRequest) => void;
}

/** A tick for a FLAG requirement, typed text for a NUMBER requirement. */
type RequirementInput = boolean | string;

/** Label for a NUMBER requirement: a minimum, with the attribute's unit when it has one. */
function minimumLabel(attribute: AttributeDef): string {
  return `${attribute.label}, minimum${attribute.unit ? ` (${attribute.unit})` : ''}`;
}

/** A tick presented as a bordered chip; the chip itself shows the checked state, not only the tick. */
const chipClass =
  'inline-flex h-10 cursor-pointer items-center gap-2 rounded-lg border border-slate-300 bg-white px-3 text-sm text-slate-700 transition-colors hover:bg-slate-50 has-[:checked]:border-indigo-500 has-[:checked]:bg-indigo-50 has-[:checked]:text-indigo-900';

const checkboxClass = 'size-4 shrink-0 rounded border-slate-300 accent-indigo-600';

/**
 * Category, budget, ranking priorities and optional requirements for a one-item basket. The priorities
 * and requirement fields come from the chosen category: a "must have" tick for each FLAG attribute and a
 * minimum for each NUMBER attribute. Requirements exclude items; priorities only change the ranking.
 */
export function BasketForm({ categories, loading = false, onSubmit }: BasketFormProps) {
  const [categoryKey, setCategoryKey] = useState(() => defaultCategory(categories).key);
  const category = findCategory(categories, categoryKey) ?? defaultCategory(categories);
  const [budgetText, setBudgetText] = useState('5000');
  const [priorities, setPriorities] = useState<string[]>(() => category.defaultPriorities);
  const [requirementInputs, setRequirementInputs] = useState<Record<string, RequirementInput>>({});
  const [budgetError, setBudgetError] = useState<string | undefined>();
  const [requirementErrors, setRequirementErrors] = useState<Record<string, string>>({});

  const requirements = requirementAttributes(category);
  const defaultLabels = category.defaultPriorities.map((key) => priorityLabel(category, key)).join(', ');

  /** A different category has different priorities and requirements, so the form starts again from its defaults. */
  function changeCategory(key: string) {
    const next = findCategory(categories, key) ?? defaultCategory(categories);
    setCategoryKey(next.key);
    setPriorities(next.defaultPriorities);
    setRequirementInputs({});
    setRequirementErrors({});
  }

  function togglePriority(value: string) {
    setPriorities((current) =>
      current.includes(value) ? current.filter((item) => item !== value) : [...current, value],
    );
  }

  function setRequirement(key: string, input: RequirementInput) {
    setRequirementInputs((current) => ({ ...current, [key]: input }));
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const budget = Number(budgetText.replace(/[₹,\s]/g, ''));
    const nextBudgetError = !Number.isFinite(budget) || budget <= 0 ? 'Enter a budget above zero.' : undefined;

    const built: BasketRequirements = {};
    const nextErrors: Record<string, string> = {};
    for (const attribute of requirements) {
      const input = requirementInputs[attribute.key];
      if (attribute.kind === 'FLAG') {
        if (input === true) built[attribute.key] = true;
        continue;
      }
      const text = typeof input === 'string' ? input.trim() : '';
      if (text === '') continue;
      const minimum = Number(text);
      if (!Number.isFinite(minimum) || minimum <= 0) {
        nextErrors[attribute.key] = 'Enter a number above zero.';
      } else {
        built[attribute.key] = minimum;
      }
    }

    setBudgetError(nextBudgetError);
    setRequirementErrors(nextErrors);
    if (nextBudgetError || Object.keys(nextErrors).length > 0) return;

    // Priorities are sent in the category's own order. Sending none lets the backend use the defaults.
    const chosen = category.priorities.map((priority) => priority.key).filter((key) => priorities.includes(key));
    onSubmit({
      category: category.key,
      budget,
      priorities: chosen.length > 0 ? chosen : undefined,
      requirements: Object.keys(built).length > 0 ? built : undefined,
    });
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-6" aria-label="Build a basket">
      <div className="grid gap-4 sm:grid-cols-2">
        {categories.length > 1 && (
          <SelectField
            label="Category"
            value={category.key}
            onChange={(e) => changeCategory(e.target.value)}
            options={categories.map((item) => ({ value: item.key, label: item.label }))}
            hint="Priorities and requirements follow the category."
          />
        )}
        <TextField
          label="Budget (INR)"
          inputMode="numeric"
          value={budgetText}
          onChange={(e) => setBudgetText(e.target.value)}
          error={budgetError}
          hint="The basket total will never exceed this."
        />
      </div>

      <fieldset>
        <legend className="text-sm font-medium text-slate-700">What matters most (ranks the options)</legend>
        <div className="mt-2.5 flex flex-wrap gap-2">
          {category.priorities.map((priority) => (
            <label key={priority.key} className={chipClass}>
              <input
                type="checkbox"
                className={checkboxClass}
                checked={priorities.includes(priority.key)}
                onChange={() => togglePriority(priority.key)}
              />
              {priority.label}
            </label>
          ))}
        </div>
        <p className="mt-2.5 text-xs text-slate-600">Leave all unticked to use the defaults: {defaultLabels}.</p>
      </fieldset>

      {requirements.length > 0 && (
        <fieldset>
          <legend className="text-sm font-medium text-slate-700">Requirements (optional)</legend>
          <p className="mt-1 text-xs text-slate-600">
            A ticked item must have the feature. Products that do not confirm it, or have no value for a minimum, are excluded.
          </p>
          <div className="mt-3 grid items-start gap-4 sm:grid-cols-2">
            {requirements.map((attribute) => {
              const input = requirementInputs[attribute.key];
              if (attribute.kind === 'FLAG') {
                return (
                  <label key={attribute.key} className={chipClass}>
                    <input
                      type="checkbox"
                      className={checkboxClass}
                      checked={input === true}
                      onChange={(e) => setRequirement(attribute.key, e.target.checked)}
                    />
                    {`${attribute.label} (must have)`}
                  </label>
                );
              }
              return (
                <TextField
                  key={attribute.key}
                  label={minimumLabel(attribute)}
                  inputMode="decimal"
                  value={typeof input === 'string' ? input : ''}
                  onChange={(e) => setRequirement(attribute.key, e.target.value)}
                  error={requirementErrors[attribute.key]}
                />
              );
            })}
          </div>
        </fieldset>
      )}

      <div>
        <Button type="submit" loading={loading}>
          Build basket
        </Button>
      </div>
    </form>
  );
}
