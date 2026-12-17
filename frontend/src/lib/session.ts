const KEY = 'shopiqai.sessionId';

/**
 * A per-tab session id for the assistant's in-memory conversation and request budget. It lives in
 * sessionStorage: nothing personal, cleared when the tab closes, and never sent anywhere else.
 */
export function getSessionId(): string {
  const existing = window.sessionStorage.getItem(KEY);
  if (existing) return existing;
  const id = crypto.randomUUID();
  window.sessionStorage.setItem(KEY, id);
  return id;
}
