# ShopIQ AI: backend

Spring Boot 4.1 service on Java 21. It provides the catalogue API, the value scoring, duplicate handling, review insights,
the budget basket, the grounded buying assistant (streamed over SSE), a knowledge-base ingest endpoint, and a
read-only MCP server.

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
| `APP_DATA_DIR` | `../data` | Folder with `products.csv`, `reviews.csv` and `knowledge/`. |
| `AI_CHAT_PROVIDER` | `none` | `none` runs the assistant offline. `openai` enables a chat model. |
| `OPENAI_API_KEY` | empty | Key for the chat model. Never commit it. |
| `OPENAI_BASE_URL` | `https://api.openai.com` | OpenAI-compatible endpoint. |
| `AI_CHAT_MODEL` | `gpt-4o-mini` | Chat model name. |
| `AI_EMBEDDING_PROVIDER` | `local` | `local` is the offline hashing embedding model and needs no key. |
| `EMBEDDING_DIMENSIONS` | `1536` | Vector size. pgvector's HNSW index accepts up to 2000. |
| `LIVE_SOURCE_ENABLED` | `false` | Turns on the optional live listing source. |
| `LIVE_SOURCE_NAME` | `live` | Label shown on live listings. |
| `LIVE_SOURCE_BASE_URL` | empty | Base URL of the live source, required when it is enabled. |

Other settings, such as retrieval top-k and similarity threshold, the session limits, the duplicate-title threshold and
CORS origins, live in `src/main/resources/application.yml` under `app.*`. The value-score weights (40, 30, 20, 10) are
fixed in code in `ValueScoreCalculator`, as the PRD specifies.

On startup the backend runs the Flyway migrations, loads the sample catalogue when the tables are empty, and ingests
`data/knowledge/` into the vector store. Ingestion is idempotent: re-running it does not duplicate documents.

## API

Base path `/api`. All responses are JSON unless noted.

| Method and path | Purpose |
| --- | --- |
| `GET /api/search?query=&budget=` | Ranked products with value scores, listings, source status and review flags. |
| `GET /api/products/{id}?preferences=` | One product with its score breakdown and review themes. |
| `GET /api/compare?ids=a,b[,c]&budget=&preferences=` | Two or three products side by side. Unknown ids are listed in `missingIds`. |
| `POST /api/basket` | Best single headphone within a budget. Body fields: budget, preferences, requireAnc, minBatteryHours. |
| `POST /api/assistant/messages` | Streams the buying assistant's reply as server-sent events. Needs an `X-Session-Id` header (8 to 64 characters). |
| `POST /api/admin/ingest` | Re-ingests the knowledge base. Intended for local use only. |

Full request and response shapes are in
[specs/001-product-shopping-assistant/contracts/http-api.md](../specs/001-product-shopping-assistant/contracts/http-api.md)
and the assistant event stream in
[contracts/assistant-stream.md](../specs/001-product-shopping-assistant/contracts/assistant-stream.md).

Errors are returned as `ProblemDetail` JSON. Bad input returns 400 with the reason. A server-state failure returns a
generic 500. The underlying message is written to the server log and is not sent to the client.

## MCP server

The backend exposes a Model Context Protocol server over streamable HTTP at `/mcp`.

- Server name: `shopiqai-catalog`
- Tools: `search_products`, `get_product_details`, `compare_products`, `optimise_basket`. All four are read-only.
- Contract: [contracts/mcp-tools.md](../specs/001-product-shopping-assistant/contracts/mcp-tools.md)

You can check the server with any MCP client, such as MCP Inspector, by pointing it at `http://localhost:8080/mcp`.

## Structure

The code is split so that pure logic has no Spring imports:

| Package | Contents | Spring? |
| --- | --- | --- |
| `domain/` | Records: products, listings, specs, reviews, preferences | No |
| `scoring/ValueScoreCalculator`, `matching/ProductMatcher`, `reviews/ReviewThemeAnalyzer`, `basket/BasketOptimizer` | Value score, duplicate matching, review themes, basket optimiser | No. Registered as beans in `config/AppConfig`. |
| `search/SearchQueryParser` | Free-text query parsing | No. Registered in `config/AppConfig`. |
| `scoring/ProductScorer`, `basket/BasketService`, `search/CandidateBuilder`, `search/SearchService` | Services that combine the pure logic with catalogue and sources | Yes (Spring services) |
| `knowledge/` | Markdown chunker, local embedding model, retriever, ingestion | Mixed, at the edges |
| `assistant/` | Grounded assistant, session store, the `LlmClient` seam | Spring AI behind `LlmClient` only |
| `catalog/` | JPA entities, repositories, seeding, CSV import | Yes |
| `sources/` | Source adapters: sample catalogue and optional live HTTP source | Yes |
| `mcp/` | The four MCP tools | Yes |
| `web/` | REST controllers and the exception handler | Yes |
| `config/` | Properties and bean wiring | Yes |

## Tests

```bash
cd backend
mvn test
```

The suite covers the pure logic with plain JUnit tests, the basket and duplicate rules, the assistant (including the
session limit and offline mode), the MCP tool contract, the basket endpoint through a `WebMvcTest` slice, and a retrieval
evaluation. The retrieval evaluation requires at least 10 of 13 answerable questions to be answered, and the 3
unsupported questions to return no evidence.

Tests need no database, network or model key.

## Limitations

- **Unknown brands are ignored in search text.** A brand word that is not in the catalogue does not filter the results,
  so the search returns the other matches.
- **Missing reviews.** A product with no reviews gets a neutral sentiment of 50 and a warning. The score says so.
- **Compare with a budget.** A product above the budget is left out of the comparison. It is not shown as missing.
- **Ingest is not restricted.** `POST /api/admin/ingest` does not check where the request comes from. Keep the port private.
- **Retrieval margin is narrow.** The similarity threshold (0.18) separates unsupported from answerable questions by a
  small margin. Any change to chunking, the embedding model or the threshold must re-run the retrieval evaluation.
- **Live model tool calling is not verified.** Offline mode is the tested path.
- **Live source** is disabled by default. When it fails, the search still returns the sample results and names the
  failed source.
