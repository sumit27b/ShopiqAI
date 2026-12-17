import type { ValueScore } from '../../api/types';
import { ProgressBar } from '../ui';

/**
 * Shows the value score and each factor with its weight and explanation, so the number is
 * explainable. Missing-data warnings appear below the factors.
 */
export function ScoreBreakdown({ score }: { score: ValueScore }) {
  return (
    <div className="space-y-5">
      <div className="flex items-end justify-between gap-4 border-b border-slate-100 pb-4">
        <p className="text-sm font-medium text-slate-700">Value score</p>
        <p className="text-3xl font-semibold tabular-nums text-slate-900" aria-label={`Value score ${score.total} out of 100`}>
          {score.total}
          <span className="text-sm font-normal text-slate-500"> / 100</span>
        </p>
      </div>

      <ul className="space-y-4">
        {score.factors.map((factor) => (
          <li key={factor.name} className="space-y-1.5">
            <div className="text-sm">
              <span className="font-medium text-slate-800">
                {factor.name} <span className="font-normal text-slate-500">({factor.weightPercent}%)</span>
              </span>
            </div>
            <ProgressBar value={factor.score} label={`${factor.name} score`} />
            <p className="text-xs leading-relaxed text-slate-600">{factor.explanation}</p>
          </li>
        ))}
      </ul>

      {score.warnings.length > 0 && (
        <div className="rounded-lg border border-l-4 border-amber-200 border-l-amber-500 bg-amber-50 px-4 py-3">
          <p className="text-sm font-semibold text-amber-950">Limits on this score</p>
          <ul className="mt-1 list-disc space-y-0.5 pl-5 text-xs leading-relaxed text-amber-950">
            {score.warnings.map((warning) => (
              <li key={warning}>{warning}</li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}
