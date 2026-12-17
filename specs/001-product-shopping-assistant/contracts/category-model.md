# Contract: category-agnostic catalogue (amendment 1)

**Status**: Decided 2026-12-17 (defaults taken). This contract replaces the headphone-only model.
Headphones is kept as the sample category. Other product categories are added as data, not code.

**Written for**: the backend and frontend implementers. Both must follow this contract exactly, so the two halves
agree without talking to each other.

## 1. Category definitions: `data/categories.json`

A JSON array. The first entry is the default category, used when a request does not name one.

```json
[
  {
    "key": "headphones",
    "label": "Headphones",
    "defaultPriorities": ["battery", "comfort"],
    "attributes": [
      {"key": "headphone_type", "label": "Type", "kind": "TEXT"},
      {"key": "wireless", "label": "Wireless", "kind": "FLAG"},
      {"key": "anc", "label": "Noise cancelling", "kind": "FLAG"},
      {"key": "battery_hours", "label": "Battery life", "kind": "NUMBER", "unit": "h", "min": 0, "max": 40, "higherIsBetter": true},
      {"key": "weight_grams", "label": "Weight", "kind": "NUMBER", "unit": "g", "min": 200, "max": 350, "higherIsBetter": false},
      {"key": "foldable", "label": "Foldable", "kind": "FLAG"},
      {"key": "bluetooth_version", "label": "Bluetooth version", "kind": "TEXT"}
    ],
    "priorities": {
      "battery": {"label": "Battery life", "words": ["battery", "battery life", "playback"],
                  "terms": [{"attribute": "battery_hours", "weight": 1}]},
      "comfort": {"label": "Comfort", "words": ["comfort", "comfortable"],
                  "terms": [{"attribute": "weight_grams", "weight": 1}]},
      "anc": {"label": "Noise cancelling", "words": ["anc", "noise cancelling", "noise cancellation", "noise canceling"],
              "terms": [{"attribute": "anc", "weight": 1}]},
      "travel": {"label": "Travel", "words": ["travel", "portable", "foldable"],
                 "terms": [{"attribute": "foldable", "weight": 0.5},
                           {"attribute": "weight_grams", "weight": 0.3},
                           {"attribute": "anc", "weight": 0.2}]},
      "wireless": {"label": "Wireless", "words": ["wireless", "bluetooth"],
                   "terms": [{"attribute": "wireless", "weight": 1}]}
    }
  }
]
```

### Field rules

- `key`: lowercase, `[a-z0-9_]+`, unique across categories.
- `attributes[].kind` is one of:
  - `NUMBER`: needs `min` < `max`. `unit` is optional. `higherIsBetter` is required.
  - `FLAG`: a yes/no value.
  - `TEXT`: a string. It is shown but never scored.
- `attributes[].key` is unique within the category.
- `priorities` keys are the names a shopper can ask for. Each term's `attribute` must exist and must be a NUMBER or
  FLAG attribute. `weight` is a positive number.
- `words` are matched case-insensitively as whole words in search text, longest first. A word may belong to only one
  priority.
- `defaultPriorities` must name keys in `priorities`. They are used when a request gives no priorities.
- An invalid file is a startup failure with a message that names the category and the problem.

### Scoring rules (replace the headphone-specific fit functions)

- **NUMBER fit**: `clamp((v - min) / (max - min))` when `higherIsBetter`, otherwise `clamp((max - v) / (max - min))`.
  A missing value scores 0 and is explained as "<label> unknown".
- **FLAG fit**: `true` gives 1, `false` gives 0. A missing value scores 0 and is explained as "<label> unknown".
- **Priority fit**: `sum(term.weight * termFit) / sum(term.weight)`, each in 0 to 1.
- **Spec fit**: the mean of the requested priorities' fits, scaled to 0 to 100. With no requested priorities,
  `defaultPriorities` apply.
- Review sentiment, price competitiveness and the 40/30/20/10 weights are unchanged.
- **Completeness**: the share of the category's attributes that have a value, combined with price and reviews as
  before.
- Warnings are unchanged in form: `Missing data: <attribute label>`.

## 2. Products and listings

### Domain (pure Java, no Spring imports)

- `Category(key, label, defaultPriorities, attributes, priorities)`. `AttributeDef(key, label, kind, unit, min, max,
  higherIsBetter)`. `Kind` is an enum of `NUMBER`, `FLAG`, `TEXT`. `Priority(key, label, words, terms)`.
  `Term(attribute, weight)`.
- `Product(id, category, brand, model, displayName, attributes, listings, reviews)`. `attributes` is an unmodifiable
  `Map<String, Object>` whose values are `Number`, `Boolean` or `String`. A missing key means no value.
- `HeadphoneSpecs` and the `Preference` enum are removed.
- `RawListing(sourceProductId, category, brand, model, title, price, currency, retrievedAt, attributes)`.

### Catalogue CSV: `data/products.csv`

- The existing columns are kept. A `category` column is optional. Blank or absent means the default category.
- Any header equal to an attribute key of the row's category is parsed by that attribute's kind:
  - `NUMBER`: decimal. Blank means no value.
  - `FLAG`: `true`, `false`, `yes`, `no`, `1` or `0`, case-insensitive. Blank means no value.
  - `TEXT`: the string. Blank means no value.
- Other headers, such as `price_inr` and `retrieved_at`, are used as today. Unknown headers are logged once.
- `data/reviews.csv` is unchanged.

### Persistence (Flyway V2)

- `products` gets `category VARCHAR(40) NOT NULL DEFAULT 'headphones'` and `attributes JSONB NOT NULL DEFAULT '{}'`.
- Existing rows are converted into `attributes`. The typed spec columns and their CHECK constraints are then dropped.
- `ProductEntity` maps `attributes` with `@JdbcTypeCode(SqlTypes.JSON)`. `ddl-auto` stays `validate`.

## 3. Knowledge base

- Guides live in `data/knowledge/<category>/*.md`. Guides that apply to every category go in `data/knowledge/general/`.
- The existing headphone guides move to `data/knowledge/headphones/`.
- Ingestion walks the folders recursively. Each chunk's metadata gets `category`, taken from the folder name.
- Retrieval, when a category is given, returns chunks from that category plus `general`. When no category is given, it
  searches all chunks.
- Document ids stay stable across re-ingestion.

## 4. HTTP API (replaces the headphone-specific parameters)

Base path `/api`. All responses are JSON unless noted.

| Method and path | Request | Response |
|---|---|---|
| `GET /api/categories` | none | `[{key, label, attributes:[{key, label, kind, unit}], priorities:[{key, label}], defaultPriorities:[key]}]` |
| `GET /api/search` | `query` (optional text), `budget` (optional INR), `category` (optional key) | `SearchResponse` (below) |
| `GET /api/products/{id}` | `priorities` (optional, repeated or comma-separated) | `{product, insights}` |
| `GET /api/compare` | `ids` (2 or 3 distinct), `budget` (optional), `priorities` (optional) | `{products, missingIds}` |
| `POST /api/basket` | `{category?, budget, priorities?, requirements?}` | `BasketResult` |
| `POST /api/assistant/messages` | `{message, category?}`; header `X-Session-Id` (8 to 64 chars) | SSE, as before |
| `POST /api/admin/ingest` | none | `{documents, chunks}` |

- `requirements` is an object keyed by attribute key. A `FLAG` attribute takes `true` (must be present). A `NUMBER`
  attribute takes a minimum number. Any other value is a 400.
- An unknown category or priority is a 400 that lists the valid keys. The message format is
  `Unknown priority: X. Use one of: battery, comfort, anc, travel, wireless.`
- **Product JSON** replaces `specs` with `attributes` and adds `category`. `attributes` is an object with only the keys
  that have values.
- **SearchResponse**: `interpreted` is `{text, budget, priorities:[key], brands:[string], category}`. `results`,
  `sources`, `reviewFlags`, `retrievedAt` and `warnings` are unchanged.
- **Category detection**: an explicit `category` wins. Otherwise a category label or key that appears as a whole word
  in the text is used. Otherwise the default category.
- Errors keep the `ProblemDetail` shape.

## 5. MCP tools (Spring AI `@Tool`, server name `shopiqai-catalog`)

| Tool | Parameters | Read-only |
|---|---|---|
| `search_products` | `query` (optional), `budgetInr` (optional), `category` (optional) | yes |
| `get_product_details` | `productId`, `priorities` (optional list) | yes |
| `compare_products` | `productIds` (2 or 3), `budgetInr` (optional), `priorities` (optional) | yes |
| `optimise_basket` | `budgetInr`, `category` (optional), `priorities` (optional), `requirements` (optional object) | yes |

The tool descriptions must not mention headphones. The sample category is shown only in the returned data.

## 6. Basket rules (unchanged in principle)

- Greedy: the highest value score first, then the lower price, then the id.
- The total never exceeds the budget.
- Each requirement is checked. A failed requirement gives `NO_MATCH` with `blockingConstraint` set to the attribute key,
  or `budget`. The response includes a `suggestion`.

## 7. Frontend obligations

- Load `GET /api/categories` once. Use the category list for the search category selector, the basket requirement
  fields, the priority checkboxes, the spec tables and the comparison rows.
- The basket requirement fields are generated per category: a checkbox for each FLAG attribute, and a minimum input
  for each NUMBER attribute.
- Spec values are formatted by kind: flag as Yes or No, number with its unit, text as is. Missing values show as "Not
  provided".
- No page or component may hard-code headphone attribute names. The application title is "ShopIQ AI".

## 8. Acceptance checks

- `data/categories.json` with only the headphones category reproduces the sample catalogue and the default search
  results (the top result for the quickstart S1 query is still Bassfield Trail Lite).
- A second, test-only category (for example "Speakers") added to a temporary `categories.json` in a test works
  through search, details, compare, basket and the knowledge filter without code changes.
- An invalid `categories.json` fails startup with a clear message.
