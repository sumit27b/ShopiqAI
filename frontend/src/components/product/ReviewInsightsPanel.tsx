import type { ReviewInsights, ThemeInsight } from '../../api/types';
import { Card } from '../ui';

/** Stacked bar: positive, neutral, negative shares of a theme's mentions. */
function SentimentBar({ theme }: { theme: ThemeInsight }) {
  const segments = [
    { key: 'positive', value: theme.positivePercent, className: 'bg-emerald-500', label: 'positive' },
    { key: 'neutral', value: theme.neutralPercent, className: 'bg-slate-300', label: 'neutral' },
    { key: 'negative', value: theme.negativePercent, className: 'bg-rose-400', label: 'negative' },
  ];
  const description = `${theme.positivePercent}% positive, ${theme.neutralPercent}% neutral, ${theme.negativePercent}% negative`;
  return (
    <div role="img" aria-label={`${theme.theme}: ${description}`} className="flex h-2 w-full overflow-hidden rounded-full bg-slate-100">
      {segments.map((s) =>
        s.value > 0 ? <div key={s.key} className={s.className} style={{ width: `${s.value}%` }} title={`${s.value}% ${s.label}`} /> : null,
      )}
    </div>
  );
}

/**
 * Review themes with sentiment proportions. The sample size is always shown, because a
 * percentage from three reviews means something very different from one from three hundred.
 */
export function ReviewInsightsPanel({ insights }: { insights: ReviewInsights }) {
  return (
    <Card>
      <div className="mb-5 flex flex-wrap items-baseline justify-between gap-2">
        <h2 className="text-base font-semibold text-slate-900">Review themes</h2>
        <p className="text-sm text-slate-600">
          Based on <strong className="font-semibold text-slate-900">{insights.reviewsAnalysed}</strong>{' '}
          {insights.reviewsAnalysed === 1 ? 'review' : 'reviews'}
        </p>
      </div>
      {insights.reviewsAnalysed === 0 ? (
        <p className="text-sm text-slate-600">No reviews are available for this product yet.</p>
      ) : (
        <ul className="space-y-5">
          {insights.themes.map((theme) => (
            <li key={theme.theme} className="space-y-2">
              <div className="flex items-center justify-between gap-3 text-sm">
                <span className="font-medium text-slate-800">{theme.theme}</span>
                <span className="text-xs text-slate-600">
                  {theme.mentions === 0 ? 'No mentions' : `${theme.mentions} mention${theme.mentions === 1 ? '' : 's'}`}
                </span>
              </div>
              {theme.mentions > 0 && (
                <>
                  <SentimentBar theme={theme} />
                  <p className="text-xs text-slate-600">
                    {theme.positivePercent}% positive · {theme.neutralPercent}% neutral · {theme.negativePercent}% negative
                  </p>
                </>
              )}
            </li>
          ))}
        </ul>
      )}
    </Card>
  );
}
