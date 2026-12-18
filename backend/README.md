# ShopIQ AI: backend

Spring Boot 4.1 service on Java 21. It provides the catalogue API, the value scoring, duplicate handling, review insights,
the budget basket, the grounded buying assistant (streamed over SSE), a knowledge-base ingest endpoint, and a
read-only MCP server.

Product categories are data, not code. The sample data ships with one category, headphones. See [Categories](#categories).

For the whole-product view, start at the [root README](../README.md).

## Prerequisites

- Java 21 (JDK)
- Maven 3.9 or later. This project has no Maven wrapper yet, so use the installed `mvn`.
- PostgreSQL 17 with pgvector. Use the `db` service in the root `docker-compose.yml`.

## Configuration

Spring reads its settings from environment variables. **It does not read the `.env` file.** Load it into the shell
before you start the backend:

```bash
cd backend
set -a && source ../.env && set +a
mvn spring-boot:run
```

Values in the table are defaults. Required values have no default.

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_PASSWORD` | none (required) | Database password. Set it in `.env`. |
| `DB_USERNAME` | `shopiqai` | Database user. |
| `DB_NAME` | `shopiqai` | Database name. |
| `DB_PORT` | `5432` | Database port on localhost. Use `5433` if 5432 is taken. |
| `DB_URL` | built from the values above | Full JDBC URL, if you need to override it. |
| `PORT` | `8080` | HTTP port for the backend. |
| `APP_DATA_DIR` | `../data` | Folder with `categories.json`, `products.csv`, `reviews.csv` and `knowledge/`. The backend does not start without a valid `categories.json`. |
| `AI_CHAT_PROVIDER` | `none` | `none` runs the assistant offline. `openai` enables a chat model. |
| `OPENAI_API_KEY` | empty | Key for the chat model. Never commit it. |
| `OPENAI_BASE_URL` | `https://api.openai.com` | OpenAI-compatible endpoint. |
| `AI_CHAT_MODEL` | `gpt-4o-mini` | Chat model name. |
| `AI_EMBEDDING_PROVIDER` | `local` | `local` is the offline hashing embedding model and needs no key. |
| `EMBEDDING_DIMENSIONS` | `1536` | Vector size. pgvector's HNSW index accepts up to 2000. |
| `LIVE_SOURCE_ENABLED` | `false` | Turns on the optional live listing source. |
| `LIVE_SOURCE_NAME` | `live` | Label shown on live listings. |
| `LIVE_SOURCE_BASE_URL` | empty | Base URL of the live source, required when it is enabled. |
| `LIVE_SOURCE_PROVIDER` | `http` | `http` for a plain JSON listings API, or `serper` for the Serper Google Shopping API. |
| `LIVE_SOURCE_API_KEY` | empty | Key for the `serper` provider. Never commit it. |

**Live source (optional).** Two providers exist. `http` reads `GET {LIVE_SOURCE_BASE_URL}/listings`. `serper` calls the Serper Google Shopping API with a fixed request: India (`gl=in`), English (`hl=en`) and shopping results. Serper bills in credits (2 credits were reported for a 10-result search), and its terms describe its data as web-scraped without a rule for non-commercial use. Use `serper` for local demos only, and do not publish its results.

Other settings, such as retrieval top-k and similarity threshold, the session limits, the duplicate-title threshold and
CORS origins, live in `src/main/resources/application.yml` under `app.*`. The value-score weights (40, 30, 20, 10) are
fixed in code in `ValueScoreCalculator`, as the PRD specifies.

On startup the backend runs the Flyway migrations, validates `categories.json`, loads the sample catalogue when the
tables are empty, and ingests the guides under `data/knowledge/<category>/` into the vector store. Ingestion is
idempotent: re-running it does not duplicate documents.

## Categories

Categories are defined in `data/categories.json`. The file is a JSON array with one entry per category. Unknown fields
are rejected, and an invalid file stops startup with a message that names the file and the problem.

Each category has:

- `key`: lowercase letters, digits and underscores. It is used in the API and as the `category` value in `products.csv`.
- `label`: the display name.
- `attributes`: the product attributes the category uses. `kind` is one of:
  - `NUMBER`, with `min`, `max` and `higherIsBetter`. A number is scored against its range.
  - `FLAG`, a yes or no value.
  - `TEXT`, shown to the user but not scored.
  - `unit` is optional and is shown after a number.
- `priorities`: the ways a product can be scored, keyed by name. Each has a `label`, `words` (phrases that select it in
  search text) and `terms` (an `attribute` and a `weight`). A term must name a `NUMBER` or `FLAG` attribute. A phrase may
  belong to only one priority in a category.
- `defaultPriorities`: the priorities used when a request names none.

A product row with a blank `category` uses the default category, which is the first entry in `categories.json`.

Adding a category is a data change: an entry in `categories.json`, rows with that `category` in `products.csv`, and guides
in `data/knowledge/<key>/`.

## API

Base path `/api`. All responses are JSON unless noted. The category keys are listed by `GET /api/categories`.

| Method and path | Purpose |
| --- | --- |
| `GET /api/categories` | Each category with its attributes, priorities and default priorities. |
| `GET /api/search?query=&budget=&category=` | Ranked products with value scores, listings, source status and review flags. `category` is optional. When it is omitted, the category is detected from the query, and otherwise the default category is used. |
| `GET /api/products/{id}?priorities=` | One product with its score breakdown and review themes. `priorities` is optional. Omit it to use the category defaults. |
| `GET /api/compare?ids=a,b[,c]&budget=&priorities=` | Two or three products side by side. Unknown ids are listed in `missingIds`. Each product's priorities are checked against its own category. |
| `POST /api/basket` | Best single product within a budget. Body: `{"category", "budget", "priorities", "requirements"}`. Only `budget` is required. A requirement maps an attribute key to `true` for a flag the item must have, or to a number for a minimum on a number attribute. A `null` value is ignored. |
| `POST /api/assistant/messages` | Streams the buying assistant's reply as server-sent events. Needs an `X-Session-Id` header (8 to 64 characters). Body: `{"message", "category"}`, where `category` is optional. |
| `POST /api/admin/ingest` | Re-ingests the knowledge base. Intended for local use only. |

Full request and response shapes are in
[specs/001-product-shopping-assistant/contracts/http-api.md](../specs/001-product-shopping-assistant/contracts/http-api.md)
and the assistant event stream in
[contracts/assistant-stream.md](../specs/001-product-shopping-assistant/contracts/assistant-stream.md).

Errors are returned as `ProblemDetail` JSON. Bad input returns 400 with the reason. That includes an unknown category,
priority or requirement. A server-state failure returns a generic 500. The underlying message is written to the server log
and is not sent to the client.

## MCP server

The backend exposes a Model Context Protocol server over streamable HTTP at `/mcp`.

- Server name: `shopiqai-catalog`
- Tools. All four are read-only.
  - `search_products(query, budgetInr, category)`
  - `get_product_details(productId, priorities)`
  - `compare_products(productIds, budgetInr, priorities)`
  - `optimise_basket(budgetInr, category, priorities, requirements)`
- Optional parameters can be omitted. Priorities then default to the category's defaults, and the basket uses the default
  category.
- Contract: [contracts/mcp-tools.md](../specs/001-product-shopping-assistant/contracts/mcp-tools.md)

You can check the server with any MCP client, such as MCP Inspector, by pointing it at `http://localhost:8080/mcp`.

## Structure

The code is split so that pure logic has no Spring imports:

| Package | Contents | Spring? |
| --- | --- | --- |
| `domain/` | Records: products, listings, reviews, and categories (`Category`, `CategoryRegistry`, and the attribute, priority and term types) | No |
| `config/CategoryFileLoader` | Reads and validates `categories.json` | Plain class, Jackson only. Wired in `config/AppConfig`. |
| `scoring/ValueScoreCalculator`, `scoring/ProductScorer`, `matching/ProductMatcher`, `reviews/ReviewThemeAnalyzer`, `basket/BasketOptimizer` | Value score, product scoring by category, duplicate matching, review themes, basket optimiser | No. Registered as beans in `config/AppConfig`. |
| `search/SearchQueryParser` | Free-text query parsing, including each category's priority words | No. Registered in `config/AppConfig`. |
| `basket/BasketService`, `search/CandidateBuilder`, `search/SearchService`, `search/ProductQueryService` | Services that combine the pure logic with catalogue and sources | Yes (Spring services) |
| `knowledge/` | Markdown chunker, local embedding model, retriever, ingestion | Mixed, at the edges |
| `assistant/` | Grounded assistant, session store, the `LlmClient` seam | Spring AI behind `LlmClient` only |
| `catalog/` | JPA entities, repositories, seeding, CSV import | Yes |
| `sources/` | Source adapters: sample catalogue and the optional live source (HTTP or Serper) | Yes |
| `mcp/` | The four MCP tools | Yes |
| `web/` | REST controllers, including `CategoryController`, and the exception handler | Yes |
| `config/` | Properties, bean wiring, and the categories file loader | Yes |

## Tests

```bash
cd backend
mvn test
```

The suite covers the pure logic with plain JUnit tests. That includes loading and validating `categories.json`, both the
real file and invalid variants. It also covers the value-score weights, duplicate matching, the basket and its
requirements, the assistant (including the session limit and offline mode), and the MCP tool contract. The basket
endpoint is tested through a `WebMvcTest` slice.

A second, test-only category is taken end to end through search, details, compare, basket and the knowledge filter. The
knowledge filter test checks that a category search returns its own guides and general guides only.

The retrieval evaluation runs over the real guides in `data/knowledge/`. It requires at least 10 of 13 answerable
questions to be answered, and the 3 unsupported questions to return no evidence.

Tests need no database, network or model key.

## Limitations

- **Unknown brands are ignored in search text.** A brand word that is not in the catalogue does not filter the results,
  so the search returns the other matches.
- **Missing reviews.** A product with no reviews gets a neutral sentiment of 50 and a warning. The score says so.
- **Compare with a budget.** A product above the budget is left out of the comparison. It is not shown as missing.
- **Ingest is not restricted.** `POST /api/admin/ingest` does not check where the request comes from. Keep the port private.
- **Retrieval margin is narrow.** The similarity threshold (0.18) separates unsupported from answerable questions by a
  small margin. Any change to chunking, the embedding model or the threshold must re-run the retrieval evaluation.
- **Live model tool calling** is verified with Google AI Studio (`gemini-3.1-flash-lite` via the OpenAI-compatible endpoint). Offline mode remains available when `AI_CHAT_PROVIDER=none`.
- **Live source** (`serper`) is optional (`LIVE_SOURCE_ENABLED=false` by default in `.env.example`). Serper listings are assigned the default category, have basic attributes (`wireless`, `anc`, `foldable`, `battery_hours`) extracted from titles, are prioritized ahead of sample-only results when present, and are cached in `LiveProductCache` (up to 500 entries) so `/api/products/{id}` and `/api/compare` work for `live-*` items. When a live source fails, the search returns sample results with a warning.
- **Review themes are fixed and headphone-flavoured.** The lexicon (battery, comfort, sound, build quality, connectivity)
  is not per category.
- **Knowledge layout is strict.** A guide must sit in a category folder under `data/knowledge/`. A file placed directly in
  `data/knowledge/` is refused. Guide file names must be unique across all categories, because the file name is the
  document id.
