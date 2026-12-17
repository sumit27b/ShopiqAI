import { useEffect, useState } from 'react';
import { ApiError } from '../api/client';

export type AsyncState<T> =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'ready'; data: T }
  | { status: 'error'; error: string };

/** Turns any thrown value into text that is safe to show. */
export function describeError(err: unknown): string {
  if (err instanceof ApiError) return err.message;
  return 'Something went wrong. Check that the backend is running, then try again.';
}

/**
 * Runs `load` whenever `deps` change and `enabled` is true. A response that arrives after the inputs
 * have changed is discarded, so a slow old request can never overwrite a newer one.
 * `load` is deliberately not a dependency: callers list the values it reads in `deps`.
 */
export function useAsync<T>(load: () => Promise<T>, deps: unknown[], enabled = true): AsyncState<T> {
  const [state, setState] = useState<AsyncState<T>>({ status: 'idle' });

  useEffect(() => {
    if (!enabled) {
      setState({ status: 'idle' });
      return;
    }
    let current = true;
    setState({ status: 'loading' });
    load()
      .then((data) => {
        if (current) setState({ status: 'ready', data });
      })
      .catch((err: unknown) => {
        if (current) setState({ status: 'error', error: describeError(err) });
      });
    return () => {
      current = false;
    };
  }, [enabled, ...deps]);

  return state;
}
