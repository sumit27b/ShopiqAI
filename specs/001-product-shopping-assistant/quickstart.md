# Quickstart: Validation Guide

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Contracts**: [contracts/](contracts/)

This guide runs the feature end to end on a machine with the repository checked out. It is a validation script, not a
tutorial. The full setup instructions belong in `backend/README.md`, `frontend/README.md` and the root `README.md`,
which are still to be written (Finding F5).

## Prerequisites

- Java 21 and Maven 3.9 or later on `PATH`
- Node.js 20 or later with npm
- Docker with Compose v2
- `curl` (for the checks below)

## 1. Configure

```bash
cd <repository-root>
cp .env.example .env          # once; .env is git-ignored
```

Edit `.env`: set `DB_PASSWORD`. If port 5432 is already used on this machine, set `DB_PORT` to a free port (for example `5433`).

## 2. Start the database

```bash
docker compose up -d db
docker compose ps             # wait until db shows "healthy"
```

**Expected**: container `shopiqai-db` is healthy on the host port set in `DB_PORT`.

## 3. Start the backend

The backend does not read `.env` itself, so load it into the shell first (Finding F6). Use a free port if 8080 is taken
(on the reference machine, 8080 is used by Jenkins, so `PORT=8081` is used).

```bash
cd backend
set -a && source ../.env && set +a
PORT=8081 mvn spring-boot:run
```

**Expected** in the log: Flyway applies `V1`, the catalogue is seeded (9 products, 12 listings, 18 reviews, 2 review
flags), and the knowledge base is ingested (6 documents, 26 passages).

```bash
curl -s localhost:8081/actuator/health
# {"status":"UP"}
```

## 4. Start the frontend

```bash
cd frontend
npm install
VITE_BACKEND_URL=http://localhost:8081 npm run dev
```

Open <http://localhost:5173>.

**Expected**: the search page loads with the header (Search, Compare, Basket, Assistant).

## 5. Scenario checks

Each check maps to spec requirements and user stories. Run them against the backend, or click the same flow in the UI.

### S1. Search within budget (US1, FR-001, FR-002, FR-004)

```bash
curl -s "localhost:8081/api/search?query=headphones%20for%20travel%20with%20long%20battery%20and%20comfort&budget=5000"
```

**Expected**:
- every entry in `results` has a listing at or under 5000 (`bestListing.price`);
- `results` are in descending `score.total` order;
- each `bestListing.sourceLabel` is `Sample data` and has a `retrievedAt`;
- `sources` contains one `OK` entry for the sample source.

Observed on 2026-12-17 with budget 5000 and battery, comfort and travel preferences (the request text used then may have differed slightly), the top result was Bassfield Trail Lite.

### S2. Live source failure is tolerated (US1 scenario 4, FR-005)

Enable the live source with an unreachable base URL (for example `LIVE_SOURCE_ENABLED=true`,
`LIVE_SOURCE_BASE_URL=http://localhost:9`), restart, and repeat S1.

**Expected**: results are still returned; `warnings` names the unavailable source; that source's `sources` entry is `FAILED`.

### S3. Duplicates and review flags (US5, FR-005, FR-006)

```bash
curl -s "localhost:8081/api/search?query=headphones&budget=5000" | grep -o '"reviewFlags":\[[^]]*\]'
```

**Expected**: a review flag appears for the Veda Aero 2 and Aero II pair when both are in results. Automated checks:
`ProductMatcherTest` (includes "similar title, different model" staying separate).

### S4. Product detail and review sample size (US4, FR-011, FR-012)

Take a product `id` from S1, then:

```bash
curl -s "localhost:8081/api/products/<id>?preferences=battery,comfort"
```

**Expected**: `product.score.factors` has four entries with weights 40, 30, 20, 10 and an `explanation` each;
`insights.reviewsAnalysed` is a number greater than zero for products with reviews.

### S5. Compare (US3, FR-008)

```bash
curl -s "localhost:8081/api/compare?ids=<id1>,<id2>,<id3>"
```

**Expected**: `products` has the requested items; `missingIds` is empty. With an unknown id, the id appears in `missingIds`.
Four ids return 400.

### S6. Basket within budget (US2, FR-021 to FR-024)

```bash
curl -s -X POST localhost:8081/api/basket -H 'Content-Type: application/json' \
  -d '{"budget":5000,"preferences":["battery","comfort"]}'
```

**Expected**: `status` is `FOUND`; `total` is at most 5000; `remaining` equals `5000 - total`; `tradeOffs` is present.

```bash
curl -s -X POST localhost:8081/api/basket -H 'Content-Type: application/json' -d '{"budget":1000}'
```

**Expected**: `status` is `NO_MATCH`, `blockingConstraint` is `budget`, `suggestion` is present.

```bash
curl -s -X POST localhost:8081/api/basket -H 'Content-Type: application/json' -d '{"budget":5000,"requireAnc":true,"minBatteryHours":40}'
```

**Expected**: a `NO_MATCH` or a `FOUND` item that satisfies both requirements. Any `NO_MATCH` names the requirement.

### S7. Grounded assistant (US6, FR-013, FR-014, FR-017)

With no model configured (the default `AI_CHAT_PROVIDER=none`):

```bash
curl -N -X POST localhost:8081/api/assistant/messages \
  -H 'Content-Type: application/json' -H 'X-Session-Id: quickstart-session-1' \
  -d '{"message":"What does ANC mean for travel?"}'
```

**Expected**: `citations` event with at least one citation, an `error` event saying the assistant is in offline mode, and
`token` events quoting excerpts with `[n]` markers, then `done`.

```bash
curl -N -X POST localhost:8081/api/assistant/messages \
  -H 'Content-Type: application/json' -H 'X-Session-Id: quickstart-session-1' \
  -d '{"message":"Which laptop should I buy?"}'
```

**Expected**: a `token` event stating the knowledge base does not cover the question, then `done`. No factual claim.

Without the `X-Session-Id` header the response is 400.

### S8. Session request limit (US6 scenario 6)

Send 41 messages with the same `X-Session-Id`. **Expected**: the 41st produces an `error` event with the limit message and
no model call. **Note**: covered by `AssistantServiceTest.requestBeyondTheSessionLimitNeverReachesTheModel` (Finding F10, resolved).

### S9. Read-only tools over MCP (US7, FR-026, FR-027)

Connect an MCP client (for example MCP Inspector) to `http://localhost:8081/mcp`.

**Expected**: the server name is `shopiqai-catalog`; tools listed are `search_products`, `get_product_details`,
`compare_products`, `optimise_basket`. Calling `optimise_basket` with `budgetInr` 5000 and preferences `battery` and `comfort` returns the same result as S6 (same status, total and items).

### S10. Knowledge-base ingestion (US8, FR-028)

```bash
curl -s -X POST localhost:8081/api/admin/ingest
```

**Expected**: `{"documents":6,"chunks":26}`. Running it again returns the same counts.

## 6. Automated checks

```bash
cd backend && mvn test            # JUnit and Mockito; WebMvc slice; retrieval evaluation
cd frontend && npm test           # Vitest and Testing Library
cd frontend && npm run build      # TypeScript strict check, then production build
```

**Expected**: backend 81 tests pass (last run on 2026-12-17). Frontend 29 tests pass, the build succeeds.

For SC-010, run the two test commands with network access disabled (or inside a sandbox with no network). They must
pass without a model or live source.

## 7. Clean up

```bash
docker compose down           # stops the database; data stays in the volume
docker compose down -v        # deletes all local data (retention rule, FR-034)
```

## Pass criteria

The feature is validated when S1, S3, S4, S5, S6, S7 (both queries), S9 and S10 meet their expected results, the automated
checks pass, and the findings in [plan.md](plan.md#findings-deviations-from-spec-and-constitution) are either resolved or
recorded as accepted decisions.

## 8. Run log

Run on 2026-12-17 against the backend on port 8081 (`mvn spring-boot:run` with `.env` loaded, so the database is on
port 5433 with PostgreSQL 17 and pgvector). Results come from `curl`-equivalent HTTP calls and a short script.

| Check | Result |
| --- | --- |
| Startup (T017) | UP. Flyway applied. JDBC URL is `localhost:5433` from `DB_PORT`. |
| S1 search within budget | Pass. 7 results, all at or under 4999, sorted by score. Labelled `Sample data`. Sample source `OK`. Top result: Bassfield Trail Lite. |
| S2 live source failure | Not run in this log. It is not in the pass criteria. Covered by `CandidateBuilderTest.failingLiveSourceIsAWarningAndCatalogResultsStillReturn`. |
| S3 duplicates and review flags | Pass. Veda Aero II and Veda Aero 2 are flagged and kept separate. |
| S4 product detail | Pass. Four factors weighted 40, 30, 20 and 10, each with an explanation. `reviewsAnalysed` is 3. |
| S5 compare | Pass. Three products, `missingIds` empty. An unknown id is listed in `missingIds`. Four ids return 400. |
| S6 basket | Pass. Budget 5000 with battery and comfort: `FOUND`, total 2499, remaining 2501. Budget 1000: `NO_MATCH` naming `budget`. ANC and 40 h: `FOUND`. |
| S7 grounded assistant | Pass. Stream is `citations`, `error` (offline mode), `token` with `[n]` markers, `done`. The uncovered question gets the "not cover" answer. Missing `X-Session-Id` returns 400. |
| S8 session limit | Pass. The 41st message in a session gets the limit error. Offline mode makes no model call either way. The no-call property is covered by `requestBeyondTheSessionLimitNeverReachesTheModel`. |
| S9 MCP | Pass. Server name `shopiqai-catalog`. Tools are exactly the four read-only ones. `optimise_basket` with budget 5000 and battery and comfort returns the same status, total and items as S6. Checked with JSON-RPC over HTTP (`initialize`, `tools/list`, `tools/call`), not with an MCP Inspector session. |
| S10 ingestion | Pass. `{"documents":6,"chunks":26}`. The second run returns the same counts. |
| SC-001 latency | 20 varied searches: median 42 ms, p95 57 ms, max 65 ms. Target is p95 under 3 s. |
| `mvn test` | 81 tests, 0 failures, `BUILD SUCCESS`. Run online and again with no network (`unshare -rn`, `mvn -o`). |
| `npm test` | 29 tests in 9 files, all pass. Run online and again with no network. |
| `npm run build` | Passes. Run with no network. |

Notes:

- Inside `unshare -rn`, `$HOME` maps to `/root`, so Maven needs `-Dmaven.repo.local=/home/<user>/.m2/repository` to find the cached dependencies.
- The backend log has benign startup warnings. They are Spring AI MCP bean post-processor notices and an empty annotation-scanner message. The four MCP tools are registered through `MethodToolCallbackProvider`, and `tools/list` shows them.
- Live model tool calling (T064) is still blocked. It needs a provider key and the user's choice (D1).
