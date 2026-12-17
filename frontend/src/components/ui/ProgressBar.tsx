import { type ScoreTone, scoreTone } from '../../lib/format';

const fills: Record<ScoreTone, string> = {
  good: 'bg-emerald-500',
  fair: 'bg-amber-400',
  low: 'bg-rose-400',
};

/**
 * Bar for a 0 to 100 value. Exposes the value to assistive technology. Colour is never the only cue:
 * the number is always shown next to it.
 */
export function ProgressBar({
  value,
  label,
  showValue = true,
  tone,
}: {
  value: number;
  label: string;
  showValue?: boolean;
  tone?: ScoreTone;
}) {
  const clamped = Math.max(0, Math.min(100, Math.round(value)));
  const resolved = tone ?? scoreTone(clamped);
  return (
    <div className="flex items-center gap-3">
      <div
        role="progressbar"
        aria-label={label}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={clamped}
        className="h-1.5 w-full overflow-hidden rounded-full bg-slate-100"
      >
        <div className={`h-full rounded-full ${fills[resolved]}`} style={{ width: `${clamped}%` }} />
      </div>
      {showValue && <span className="w-8 shrink-0 text-right text-sm font-semibold tabular-nums text-slate-900">{clamped}</span>}
    </div>
  );
}
