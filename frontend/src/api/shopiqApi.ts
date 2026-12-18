import { API_BASE_URL, ApiError, getJson, postJson, query } from './client';
import { createSseParser, toAssistantEvent } from './sse';
import type {
  AiSearchResponse,
  AssistantEvent,
  AssistantRequest,
  BasketRequest,
  BasketResult,
  Category,
  Comparison,
  ProductDetails,
  SearchRequest,
  SearchResponse,
} from './types';

let categoriesRequest: Promise<Category[]> | null = null;

/**
 * The product categories. The request is made once and the same promise is shared by every caller,
 * so React StrictMode's double effects do not fetch twice. A failed request is forgotten so a later
 * call can retry.
 */
export function getCategories(): Promise<Category[]> {
  if (!categoriesRequest) {
    categoriesRequest = getJson<Category[]>('/api/categories').catch((error: unknown) => {
      categoriesRequest = null;
      throw error;
    });
  }
  return categoriesRequest;
}

export function search(request: SearchRequest): Promise<SearchResponse> {
  return getJson<SearchResponse>(
    `/api/search${query({ query: request.text, budget: request.budget, category: request.category })}`,
  );
}

/** AI-assisted search. The same results as `search`, with the request read and summarised by the model when one is configured. */
export function aiSearch(request: SearchRequest): Promise<AiSearchResponse> {
  return getJson<AiSearchResponse>(
    `/api/ai/search${query({ query: request.text, budget: request.budget, category: request.category })}`,
  );
}

export function productDetails(id: string, priorities: string[] = []): Promise<ProductDetails> {
  return getJson<ProductDetails>(`/api/products/${encodeURIComponent(id)}${query({ priorities: priorities.join(',') })}`);
}

export function compareProducts(ids: string[], budget?: number): Promise<Comparison> {
  return getJson<Comparison>(`/api/compare${query({ ids: ids.join(','), budget })}`);
}

export function buildBasket(request: BasketRequest): Promise<BasketResult> {
  return postJson<BasketResult, BasketRequest>('/api/basket', request);
}

/**
 * Sends one assistant message and calls `onEvent` for each streamed event, in order.
 * Resolves when the stream closes. Rejects with ApiError for HTTP errors, or a plain Error if the
 * connection drops mid-stream; callers show a friendly message and keep the user's text.
 */
export async function streamAssistant(
  sessionId: string,
  request: AssistantRequest,
  onEvent: (event: AssistantEvent) => void,
  signal?: AbortSignal,
): Promise<void> {
  const response = await fetch(`${API_BASE_URL}/api/assistant/messages`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      'X-Session-Id': sessionId,
    },
    body: JSON.stringify(request),
    signal,
  });
  if (!response.ok) {
    let detail = `Request failed (${response.status})`;
    try {
      const problem = (await response.json()) as { detail?: string };
      if (problem.detail) detail = problem.detail;
    } catch {
      // not JSON
    }
    throw new ApiError(response.status, detail);
  }
  if (!response.body) {
    throw new Error('The browser did not provide a response stream.');
  }

  const decoder = new TextDecoder();
  const parser = createSseParser((name, data) => {
    const event = toAssistantEvent(name, data);
    if (event) onEvent(event);
  });
  const reader = response.body.getReader();
  for (;;) {
    const { value, done } = await reader.read();
    if (done) break;
    parser.feed(decoder.decode(value, { stream: true }));
  }
  parser.feed(decoder.decode());
  parser.end();
}
