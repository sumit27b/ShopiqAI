# Contract: HTTP API

> **Superseded in part by [category-model.md](category-model.md) (amendment 1, 2026-12-17).** Where this file names headphone-only parameters (`preferences`, `requireAnc`, `minBatteryHours`, `specs`), use the category-based names in that contract.

**Base URL**: `http://localhost:8080` by default (`PORT` overrides it). In development, the frontend calls `/api/...`
on its own origin, and the Vite dev server proxies to the backend. CORS allows `http://localhost:5173` and `http://127.0.0.1:5173`.
**Format**: JSON in and out, except the assistant endpoint, which streams `text/event-stream`.
**Auth**: none (single-user, local; see Principle V).

## Errors

Errors use RFC 9457 problem details (`application/problem+json`): `type`, `title`, `status`, `detail`, `instance`.

| Status | When | `detail` example |
|---|---|---|
| 400 | Invalid budget, unknown preference, fewer than 2 or more than 3 compare ids, empty assistant message, missing or malformed `X-Session-Id`, invalid basket body | "Unknown preference: foo. Use battery, comfort, anc, travel or wireless." |
| 404 | Unknown product id | "No product with id 99" |
| 413 | Assistant message longer than 1000 characters | "message is too long" |
| 500 | Unexpected failure (details are logged, not returned) | Generic message |

## Endpoints

### GET /api/search

Search the catalogue with a free-text request and an optional budget.

| Parameter | Type | Required | Rules |
|---|---|---|---|
| `query` | string | no (default empty) | Free text, e.g. `headphones for travel with long battery life` |
| `budget` | decimal (INR) | no | Must be positive if given (400 otherwise). Overrides a budget stated in `query`. |

**200 response** (`SearchResponse`):

```json
{
  "interpreted": { "text": "headphones", "budget": 5000, "preferences": ["BATTERY", "COMFORT"], "brands": [] },
  "results": [ ScoredProduct ],
  "sources": [ { "name": "sample", "label": "Sample data", "status": "OK", "listingCount": 12, "retrievedAt": "...", "message": null } ],
  "reviewFlags": [ { "productIdA": "2", "productIdB": "5", "reason": "..." } ],
  "retrievedAt": "2026-12-17T18:00:00Z",
  "warnings": [ "Live source 'live' is unavailable; showing sample results only." ]
}
```

`ScoredProduct`: `id`, `brand`, `model`, `displayName`, `specs` (type, wireless, anc, batteryHours, weightGrams, foldable,
bluetoothVersion; `null` = unknown), `bestListing`, `listings`, `reviewCount`, `score` (`total`, `factors[]` with `name`,
`weightPercent`, `score`, `explanation`, and `warnings[]`). Results are ordered by value score, then price, then id.

Only products with a listing within the budget are returned when a budget applies.

### GET /api/products/{id}

| Parameter | Type | Rules |
|---|---|---|
| `id` (path) | string | Product id from a search result |
| `preferences` (query) | comma-separated list | Any of `battery`, `comfort`, `anc`, `travel`, `wireless` |

**200 response** (`ProductDetails`): `{ "product": ScoredProduct, "insights": ReviewInsights }`.
`ReviewInsights`: `productId`, `reviewsAnalysed` (sample size), `themes[]` each with `theme`
(BATTERY, COMFORT, SOUND, BUILD_QUALITY, CONNECTIVITY), `mentions`, `positive`, `neutral`, `negative`, and their percentages.

**404** if the id is unknown.

### GET /api/compare

| Parameter | Type | Rules |
|---|---|---|
| `ids` | comma-separated list | 2 or 3 distinct ids, required |
| `budget` | decimal | Optional; products with no listing within it are omitted (Finding F11) |
| `preferences` | comma-separated list | Optional |

**200 response** (`Comparison`): `{ "products": [ScoredProduct], "missingIds": ["..."] }`. `missingIds` lists requested ids
that are not in the catalogue. The response is 200 even when fewer than two products are found; `products` then holds
whatever was found. With a `budget`, a product whose cheapest listing is over the budget is left out of `products` and is
**not** listed in `missingIds` (Finding F11).

### POST /api/basket

**Request** (`BasketRequest`):

```json
{ "budget": 5000, "preferences": ["battery", "comfort"], "requireAnc": false, "minBatteryHours": null }
```

| Field | Type | Rules |
|---|---|---|
| `budget` | decimal | Required; positive (400 otherwise) |
| `preferences` | list of strings | Optional; ranking only |
| `requireAnc` | boolean | Optional; omitted means no requirement |
| `minBatteryHours` | integer | Optional; `>= 1` (400 otherwise). Excludes items with unknown or lower battery life. |

**200 response** (`BasketResult`):

- `status`: `FOUND` or `NO_MATCH`
- `FOUND`: `items` (one `BasketItem`: productId, displayName, price, currency, sourceLabel, score), `total`, `remaining`
  (`budget - total`), `tradeOffs[]`, `budget`.
- `NO_MATCH`: `blockingConstraint` (for example "budget", "the noise cancelling requirement"), `suggestion`, `items: []`.

The `total` is never greater than `budget` in a `FOUND` result (tested).

### POST /api/assistant/messages

Streams one assistant reply. Request headers and body:

- `X-Session-Id` (required): 8 to 64 characters of letters, digits or hyphens. The frontend keeps one id per tab.
- `Content-Type: application/json`, body `{ "message": "..." }` (1 to 1000 characters).

**200 response**: `text/event-stream`. Event sequence and payloads are in [assistant-stream.md](assistant-stream.md).

Errors before streaming: 400 (missing header, empty message), 413 (too long). A session over its request limit receives an
`error` event with the limit message and no model call.

### POST /api/admin/ingest

Loads or refreshes knowledge-base documents from `app.data-dir/knowledge/*.md`. **Local use only** (documented; not enforced
in code, Finding F8).

**200 response** (`IngestResult`): `{ "documents": 6, "chunks": 26 }`. Re-running gives the same counts (FR-028).

## Versioning

No version prefix. Breaking changes to any field in this document require a constitution-compliant amendment note in the
change description and an update to the frontend types in `frontend/src/api/types.ts`, which mirror these shapes.
