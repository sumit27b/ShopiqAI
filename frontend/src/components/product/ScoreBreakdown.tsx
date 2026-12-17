import type { ValueScore } from '../../api/types';
import { ProgressBar } from '../ui';

/**
 * Shows the value score and each factor with its weight and explanation, so the number is
 * explainable. Missing-data warnings appear below the factors.
 */
export function ScoreBreakdown({ score }: { score: ValueScore }) {
  return (
    <div className="space-y-4">
      <div className="flex items-baseline justify-between">
        <p className="text-sm font-medium text-slate-700">Value score</p>
        <p className="text-2xl font-bold tabular-nums" aria-label={`Value score ${score.total} out of 100`}>
          {score.total}
          <span className="text-sm font-normal text-slate-500"> / 100</span>
        </p>
      </div>

      <ul className="space-y-3">
        {score.factors.map((factor) => (
          <li key={factor.name} className="space-y-1">
            <div className="flex items-center justify-between text-sm">
              <span className="font-medium text-slate-800">
                {factor.name} <span className="font-normal text-slate-500">({factor.weightPercent}%)</span>
              </span>
            </div>
            <ProgressBar value={factor.score} label={`${factor.name} score`} />
            <p className="text-xs text-slate-600">{factor.explanation}</p>
          </li>
        ))}
      </ul>

      {score.warnings.length > 0 && (
        <div>
          <p className="text-sm font-medium text-amber-800">Limits on this score</p>
          <ul className="mt-1 list-disc space-y-0.5 pl-5 text-xs text-amber-900">
            {score.warnings.map((warning) => (
              <li key={warning}>{warning}</li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}
