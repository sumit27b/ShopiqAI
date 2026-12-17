import { afterEach, describe, expect, it, vi } from 'vitest';
import { headphonesCategory } from '../test/fixtures';

type FetchFn = (url: string) => Promise<Response>;

function jsonResponse(body: unknown, status = 200): Response {
  return { ok: status >= 200 && status < 300, status, json: async () => body } as unknown as Response;
}

/** Loads a fresh copy of the module, so each test starts with no cached categories. */
async function freshApi() {
  vi.resetModules();
  return import('./shopiqApi');
}

describe('getCategories', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('requests the categories once and shares the result between callers', async () => {
    const fetchMock = vi.fn<FetchFn>(async () => jsonResponse([headphonesCategory]));
    vi.stubGlobal('fetch', fetchMock);
    const api = await freshApi();

    const [first, second] = await Promise.all([api.getCategories(), api.getCategories()]);
    await api.getCategories();

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/categories');
    expect(first).toEqual([headphonesCategory]);
    expect(second).toEqual([headphonesCategory]);
  });

  it('retries after a failed request instead of caching the failure', async () => {
    const fetchMock = vi.fn<FetchFn>();
    fetchMock
      .mockResolvedValueOnce(jsonResponse({ detail: 'The backend is starting.' }, 503))
      .mockResolvedValueOnce(jsonResponse([headphonesCategory]));
    vi.stubGlobal('fetch', fetchMock);
    const api = await freshApi();

    await expect(api.getCategories()).rejects.toThrow('The backend is starting.');
    await expect(api.getCategories()).resolves.toEqual([headphonesCategory]);
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });
});

describe('search', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('sends the category, and leaves out filters that are not set', async () => {
    const fetchMock = vi.fn<FetchFn>(async () => jsonResponse({}));
    vi.stubGlobal('fetch', fetchMock);
    const api = await freshApi();

    await api.search({ text: 'loud', category: 'speakers' });
    await api.search({ text: 'loud' });

    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/search?query=loud&category=speakers');
    expect(fetchMock.mock.calls[1]?.[0]).toBe('/api/search?query=loud');
  });
});
