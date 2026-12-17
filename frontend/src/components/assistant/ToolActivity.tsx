import type { ToolActivity as ToolEntry } from '../../lib/assistantState';
import { toolLabel } from '../../lib/assistantState';
import { Badge } from '../ui';

/**
 * Shows which catalogue tools the assistant called. This is the "tool activity indicator" from the
 * demo walkthrough: the user can see facts were fetched, not invented.
 */
export function ToolActivity({ tools }: { tools: ToolEntry[] }) {
  if (tools.length === 0) return null;
  return (
    <ul className="flex flex-wrap gap-1.5" aria-label="Tools the assistant used">
      {tools.map((entry) => (
        <li key={entry.tool}>
          <Badge tone={entry.state === 'failed' ? 'danger' : entry.state === 'finished' ? 'success' : 'info'}>
            {toolLabel(entry.tool)}
            {entry.state === 'started' ? '…' : entry.state === 'failed' ? ' (failed)' : ' ✓'}
          </Badge>
        </li>
      ))}
    </ul>
  );
}
