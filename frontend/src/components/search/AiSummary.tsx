import type { Understood } from '../../api/types';
import { Badge, MarkdownText } from '../ui';

function sourceLabel(by: Understood): string {
  return by === 'ai' ? 'AI' : 'Rule-based';
}

/**
 * The short summary of the results, highlighted with an animated neon/sparkling border so it stands
 * out clearly above the product grid.
 */
export function AiSummary({
  summary,
  understoodBy,
  summarizedBy,
  aiAvailable,
}: {
  summary: string;
  understoodBy: Understood;
  summarizedBy: Understood;
  aiAvailable: boolean;
}) {
  return (
    <div className="ai-sparkle-border rounded-3xl p-[1.5px]" aria-label="AI summary">
      <div className="space-y-2.5 rounded-[calc(1.5rem-1.5px)] bg-gradient-to-br from-white via-teal-50/35 to-amber-50/25 p-4 backdrop-blur-md">
        <div className="flex flex-wrap items-center gap-2">
          <span className="inline-flex items-center gap-1.5 rounded-full bg-gradient-to-r from-teal-700 to-emerald-600 px-2.5 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-white shadow-sm">
            <span aria-hidden="true" className="ai-sparkle-icon">
              ✦
            </span>
            AI Summary
          </span>
          <Badge tone={summarizedBy === 'ai' ? 'info' : 'neutral'}>Summary: {sourceLabel(summarizedBy)}</Badge>
          <Badge tone={understoodBy === 'ai' ? 'info' : 'neutral'}>Request read by: {sourceLabel(understoodBy)}</Badge>
        </div>
        <MarkdownText text={summary} />
        {!aiAvailable && (
          <p className="text-xs text-stone-500">
            No language model is configured on the server, so the request was read with the built-in rules. Set
            AI_CHAT_PROVIDER to enable AI.
          </p>
        )}
      </div>
    </div>
  );
}
