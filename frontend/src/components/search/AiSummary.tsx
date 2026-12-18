import type { Understood } from '../../api/types';
import { Badge, Card } from '../ui';

function sourceLabel(by: Understood): string {
  return by === 'ai' ? 'AI' : 'Rule-based';
}

/**
 * The short summary of the results, and who produced each part: the language model, or the built-in rules.
 * When no model is configured on the server, the card says so, so a rule-based result is never mistaken for AI.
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
    <Card className="space-y-3 border-l-4 border-l-teal-600 p-4" aria-label="AI summary">
      <div className="flex flex-wrap items-center gap-2">
        <span className="text-xs font-semibold uppercase tracking-wide text-teal-800">Summary</span>
        <Badge tone={summarizedBy === 'ai' ? 'info' : 'neutral'}>Summary: {sourceLabel(summarizedBy)}</Badge>
        <Badge tone={understoodBy === 'ai' ? 'info' : 'neutral'}>Request read by: {sourceLabel(understoodBy)}</Badge>
      </div>
      <p className="text-sm leading-6 text-stone-800">{summary}</p>
      {!aiAvailable && (
        <p className="text-xs text-stone-500">
          No language model is configured on the server, so the request was read with the built-in rules. Set
          AI_CHAT_PROVIDER to enable AI.
        </p>
      )}
    </Card>
  );
}
