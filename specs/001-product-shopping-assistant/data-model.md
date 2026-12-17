# Data Model: Headphone Shopping Assistant

**Feature**: [spec.md](spec.md) | **Research**: [research.md](research.md)

This model describes the persisted tables (Flyway V1), the in-memory domain records used for scoring and responses,
and the in-memory assistant session. Field names are shown in their code form.

## Persisted tables (relational, Flyway V1)

### products

One headphone model. Grouping of listings into one product is decided by the matching rules (research R10).

| Column | Type | Rules |
|---|---|---|
| id | BIGSERIAL, PK | |
| brand, model | VARCHAR(120), NOT NULL | Display values |
| display_name | VARCHAR(255), NOT NULL | |
| brand_key, model_key | VARCHAR(120), NOT NULL | Normalised for matching; indexed together |
| headphone_type | VARCHAR(40) | Nullable: unknown |
| wireless, anc, foldable | BOOLEAN | Nullable: `null` means unknown, not false |
| battery_hours | INTEGER | Nullable; `>= 0` when present |
| weight_grams | INTEGER | Nullable; `> 0` when present |
| bluetooth_version | VARCHAR(20) | Nullable |

### listings

One seller's offer for a product.

| Column | Type | Rules |
|---|---|---|
| id | BIGSERIAL, PK | |
| product_id | BIGINT, FK to products, ON DELETE CASCADE | |
| source | VARCHAR(60), NOT NULL | For sample data: `sample`. Live source: its configured name |
| source_product_id | VARCHAR(120), NOT NULL | Unique together with `source` |
| title | VARCHAR(400), NOT NULL | |
| price_amount | NUMERIC(12,2), NOT NULL | `>= 0` |
| currency | VARCHAR(3), NOT NULL | ISO code, e.g. `INR` |
| retrieved_at | TIMESTAMPTZ, NOT NULL | Shown to the shopper as "as of" |

Indexes: `(product_id)`; unique `(source, source_product_id)`.

### reviews

| Column | Type | Rules |
|---|---|---|
| id | BIGSERIAL, PK | |
| product_id | BIGINT, FK, ON DELETE CASCADE | |
| source | VARCHAR(60), NOT NULL | |
| rating | INTEGER, NOT NULL | `1` to `5` |
| body | VARCHAR(1000), NOT NULL | Analysed for themes; the sample size is the count of rows |

### match_flags

Pairs the matcher could not decide (research R10). Never used to merge.

| Column | Type | Rules |
|---|---|---|
| id | BIGSERIAL, PK | |
| product_a_id, product_b_id | BIGINT, FK, ON DELETE CASCADE | |
| reason | VARCHAR(255), NOT NULL | Plain-language reason shown to the shopper |
| created_at | TIMESTAMPTZ, NOT NULL, default now() | |

### vector_store (knowledge passages)

Created and managed by Spring AI's pgvector store (default table name; `initialize-schema: true`). Not part of Flyway.
Each row is one passage: `id`, `content` (text, prefixed with its section heading), `metadata` (JSON: `doc_id`, `doc_title`,
`section`, `source_path`), and an `embedding` of `EMBEDDING_DIMENSIONS` (default 1536) with cosine distance. Re-ingestion
deletes rows by `doc_id` and inserts again, so repeats do not duplicate (FR-028).

## Domain records (in memory, pure Java)

| Record | Fields | Notes |
|---|---|---|
| `HeadphoneSpecs` | type, wireless, anc, batteryHours, weightGrams, foldable, bluetoothVersion | `null` = unknown. Nine fields counted for completeness (FR-011). |
| `Listing` | source, sourceLabel, sourceProductId, title, price (BigDecimal), currency, retrievedAt | `sourceLabel` is "Sample data" for sample rows. Factories `sample(...)` and `live(...)`. |
| `Product` | id, brand, model, displayName, specs, listings, reviews | Cheapest listing gives the best price. |
| `Review` | rating (1–5), body | |
| `Preference` | BATTERY, COMFORT, ANC, TRAVEL, WIRELESS | Parsed from text or from request parameters. Unknown names are rejected. |
| `ScoreFactor` | name, weightPercent, score, explanation | Four per product, weights 40/30/20/10. |
| `ValueScore` | total (0–100), factors, warnings | Warnings name missing data. |
| `ScoredProduct` (response) | id, brand, model, displayName, specs, bestListing, listings, reviewCount, score | `id` is the product id as a string. |
| `ReviewInsights` | productId, reviewsAnalysed, themes | Each theme: mentions, positive/neutral/negative counts and percentages. |
| `ReviewFlag` | productIdA, productIdB, reason | Shown only when one of the pair is in the results. |
| `SearchQuery` | text, budget, preferences, brands | "Understood as" in the UI. |
| `SearchResponse` | interpreted, results, sources, reviewFlags, retrievedAt, warnings | `sources` holds one `SourceStatus` per adapter (OK or FAILED). |
| `BasketRequest` | budget (BigDecimal, `@Positive`), preferences, requireAnc (Boolean, nullable), minBatteryHours (Integer, `>= 1`) | `requiresAnc()` treats null as false. |
| `BasketResult` | status (FOUND or NO_MATCH), budget, items, total, remaining, tradeOffs, blockingConstraint, suggestion | `remaining = budget - total`. |
| `Citation` | number, docTitle, section, sourcePath, excerpt | Numbered `[n]` in the answer. |
| `ChatTurn` | role (SYSTEM, USER or ASSISTANT), content | Kept in the session window; SYSTEM is used only for the prompt. |

## Relationships

- `products` 1 — * `listings`; `products` 1 — * `reviews`; `products` 1 — * `match_flags` (as A or B).
- A product's *canonical* listings are all listings linked to it. Merging happens in the matcher at search time for live
  listings and at import time for sample listings (CatalogImporter), never by changing `match_flags`.
- Knowledge passages are independent of products; they are linked only through citations in answers.

## Validation rules (from the spec)

- Budget: must be positive (400 otherwise); the text-parsed budget must be between ₹100 and ₹10,000,000.
- Comparison: 2 to 3 distinct product ids (fewer or more is rejected).
- Preferences: must be one of battery, comfort, anc, travel, wireless (400 naming the unknown value).
- Assistant message: non-empty (400) and at most 1000 characters (413). `X-Session-Id` is required, 8 to 64 characters of
  letters, digits, or hyphens (400 otherwise).
- Min battery: integer `>= 1`.
- Ratings: integers 1 to 5.

## State transitions

**Assistant message** (per reply, client side and server side): `streaming` → `done` (a `done` event arrives) or `error`
(an `error` event arrives, or the request fails). `error` is terminal for that reply. The user's text returns to the input
box on a request failure.

**Tool activity** (per tool name in one reply): `started` → `finished` or `failed`. A later event for the same tool updates
the same entry.

**Basket result**: request → `FOUND` (one item within budget) or `NO_MATCH` (blocking constraint named). There is no
persisted basket, so nothing is saved between requests.

**Source status**: each adapter returns `OK` with its listing count, or `FAILED` with a message. A failed live source does not
change the sample results.

## In-memory session (assistant)

| Attribute | Rule |
|---|---|
| session id | From the `X-Session-Id` header; 8–64 characters of letters, digits, hyphens |
| request count | Reserved by `SessionStore.tryReserveRequest` before any model call; at 40 the session gets the limit message and no model call |
| history window | The last 6 turns (12 messages) are sent to the model |
| lifetime | Until restart, or an arbitrary session is evicted when 500 sessions exist |
| persistence | None (PRD Section 4) |
