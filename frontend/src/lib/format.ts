const inr = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 0,
});

/** Indian rupee amount, e.g. ₹4,999. */
export function formatINR(amount: number): string {
  return inr.format(amount);
}

/** Timestamp shown next to a price, e.g. "15 Dec 2026, 08:00". */
export function formatRetrieved(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return 'time unknown';
  }
  return date.toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' });
}

export type ScoreTone = 'good' | 'fair' | 'low';

/** Colour band for a 0 to 100 score. Thresholds match the value-score summary in the README. */
export function scoreTone(score: number): ScoreTone {
  if (score >= 70) return 'good';
  if (score >= 45) return 'fair';
  return 'low';
}
