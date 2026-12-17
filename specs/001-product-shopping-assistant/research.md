# Research: Headphone Shopping Assistant

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Date**: 2026-12-17

Each entry records a decision that the code already makes, why, and what was rejected. The spec left no
`NEEDS CLARIFICATION` markers, so no research was needed to resolve unknowns; these entries explain choices.

## R1. Backend framework and the pinned Spring pair

- **Decision**: Spring Boot 4.1.4 (parent) with Spring AI 2.0.4 (BOM), Java 21, Maven.
- **Rationale**: Spring AI 2.0.x is documented as compatible with Spring Boot 4.0.x and 4.1.x. Pinning one documented pair
  is what the PRD asked for (D3, Section 5), so dependency conflicts are avoided by construction.
- **Alternatives considered**: Spring AI 2.1.1 exists but was not adopted, to stay on the documented pair. A later upgrade
  should be a planned task. Gradle was not considered; Maven was in the PRD.

## R2. Web layer and assistant streaming

- **Decision**: Spring Web MVC with virtual threads enabled. The assistant streams Server-Sent Events through `SseEmitter`,
  started on a virtual thread.
- **Rationale**: The product's streaming is one-way (server to browser), which SSE fits without a protocol upgrade.
  Virtual threads keep blocking model streams cheap.
- **Alternatives considered**: WebSocket (two-way channel not needed). WebFlux (a second programming model for one stream).

## R3. Persistence and schema

- **Decision**: PostgreSQL 17 with pgvector, run from `pgvector/pgvector:pg17` in Docker Compose. Relational schema is
  owned by Flyway (`V1__create_catalog.sql`). JPA runs with `ddl-auto: validate`. The host port is configurable through
  `DB_PORT` because port 5432 is commonly in use on developer machines.
- **Rationale**: The schema is explicit and reviewable; `validate` fails fast if entities drift from it. Compose gives a
  reproducible database, and deleting its volume is the retention mechanism (FR-034).
- **Alternatives considered**: `ddl-auto: update` (silent schema changes, rejected). An embedded database for development
  (would not exercise pgvector, which the spec requires).

## R4. Money and provenance

- **Decision**: `BigDecimal` in code; `NUMERIC(12,2)` in the database; currency and `retrieved_at` stored with every listing.
- **Rationale**: Constitution II and PRD Section 5. Floating-point money would round incorrectly in comparisons.
- **Alternatives considered**: integer paise (workable, but less readable in the data files and the API).

## R5. Language model seam and offline mode

- **Decision**: One interface `LlmClient` (`isConfigured()`, `stream(turns, tools)` returning `Flux<String>`).
  `SpringAiLlmClient` implements it using an `ObjectProvider<ChatModel>`. When no model is configured
  (`AI_CHAT_PROVIDER=none`, the default), the assistant answers from retrieved excerpts and says it is in offline mode.
- **Rationale**: Constitution III and PRD Section 5 ("swap the provider in one file"). The offline path lets the spec's
  grounding behaviour be tested without a key (SC-010).
- **Alternatives considered**: Calling the Spring AI chat client directly from `AssistantService` (couples business logic
  to a vendor and removes the offline path). Using a fake model in tests only (leaves the no-model path unverified in
  production runs).

## R6. Embeddings: local by default

- **Decision**: `LocalHashingEmbeddingModel` is the default (`AI_EMBEDDING_PROVIDER=local`). It hashes unigrams and bigrams
  into a fixed number of dimensions with sign hashing, uses sublinear term frequency, L2-normalises, and applies simple
  suffix stemming. Dimensions default to 1536. An OpenAI-compatible embedding model can replace it through configuration.
- **Rationale**: No key and no network are needed, so retrieval is testable offline (FR-036). The vector index limit
  matters: pgvector's HNSW index cannot index more than 2000 dimensions, so 2048 was rejected.
- **Alternatives considered**: A hosted embedding model by default (needs a key, breaks offline tests). Full-text search only
  (not the RAG on pgvector that FR-013 requires).

## R7. Retrieval settings and evaluation gate

- **Decision**: Cosine distance; top-k 4; minimum similarity 0.18. Chunking emits one passage per paragraph, prefixed with
  its section heading. A retrieval evaluation test checks 13 answerable and 3 unsupported questions; at least 10 answerable
  questions must cite correct evidence, and the unsupported ones must return no evidence.
- **Rationale**: The eval gate is how FR-009/FR-014 and SC-005 are enforced. Paragraph-level chunks stopped long sections from
  diluting similarity; the stemmer and heading prefix recovered recall. Both thresholds were tuned against the evaluation set.
- **Risk**: The margin is narrow: unsupported questions reach about 0.16 and answerable ones fall to about 0.17. Any change to
  chunking, embeddings or the threshold must re-run the evaluation (constitution quality gate). The evaluation set is small
  and was written with the knowledge base, so it measures consistency rather than real-world recall.

## R8. Free-text request parsing is rule-based

- **Decision**: `SearchQueryParser` extracts the budget (amount patterns that ignore model codes), preferences (keywords),
  and brands (whole-word matches against known brands) deterministically. The budget must be at least ₹100 and at most
  ₹10,000,000.
- **Rationale**: Constitution I and PRD Section 5 forbid a model from setting prices or budgets. Deterministic parsing also
  makes the parser unit-testable (`SearchQueryParserTest`, 8 tests).
- **Alternatives considered**: Letting the model parse the request (non-deterministic; removes the offline path).
- **Consequence**: Unknown brands are not recognised; see Finding F2 in the plan.

## R9. Value score rules

- **Decision**: Four factors, weights 40/30/20/10: specification fit (battery, weight, ANC, travel fit), review sentiment
  (netSentiment mapped from [-1, 1] to [0, 100]), price competitiveness (peer min/max normalisation, otherwise budget headroom),
  and completeness (present fields out of nine). Missing data produces warnings. With no reviews, sentiment is a neutral 50
  with a warning.
- **Rationale**: Constitution I and FR-009 to FR-011. Rules are fixed and visible, so a shopper can check the number by hand.
- **Alternatives considered**: A learned score (non-deterministic, not explainable, rejected by the PRD). Excluding the
  sentiment factor when there are no reviews (see Finding F4).

## R10. Duplicate matching rules

- **Decision**: `ProductMatcher` returns MERGE, REVIEW or SEPARATE. Different brand keys are always SEPARATE. Equal model keys
  with title similarity at or above the threshold (default 0.5) are MERGE. Equal model keys with lower similarity are REVIEW.
  Model keys within Levenshtein distance 2 are REVIEW. Everything else is SEPARATE. Brand and stopwords are removed before
  the title comparison.
- **Rationale**: FR-005 and FR-006 require that uncertain pairs are never auto-merged. Brand must agree, so "similar title,
  different model" pairs stay apart (User Story 5, scenario 2).
- **Alternatives considered**: Title-only fuzzy matching (merges different models with similar titles, rejected).

## R11. Basket selection

- **Decision**: A greedy rule. Eligible items are those within the budget that satisfy the hard constraints (ANC, minimum
  battery when set). Among them, the highest value score wins. Ordering is value score, then lower price, then id, set by the scorer. Trade-offs list weak factors,
  unverified requirements, and any unspent remainder. If nothing is eligible, the result is `NO_MATCH` with the blocking
  constraint and a suggestion.
- **Rationale**: PRD FR-10 specifies a greedy heuristic, and for one item there is no combination problem to solve.
  `BasketOptimizerTest` checks the budget invariant over a range of budgets.
- **Alternatives considered**: Knapsack optimisation (needed only for multi-item baskets, which are out of scope).

## R12. Tool interface

- **Decision**: Four read-only tools are defined as `@Tool` methods on `CatalogTools` and exposed two ways: to the assistant
  through `MethodToolCallbackProvider`, and to MCP clients through the Spring AI MCP server on streamable HTTP at `/mcp`.
  Server name `shopiqai-catalog`.
- **Rationale**: One implementation serves both the assistant and external MCP clients (FR-026). Streamable HTTP suits a web
  server; it needs no separate process.
- **Alternatives considered**: MCP over stdio (would need a second process and a second launch path). A separate tool
  implementation for each consumer (duplicated logic).

## R13. Sessions and cost caps

- **Decision**: Sessions live in memory, keyed by the `X-Session-Id` header (8 to 64 characters). Each has a request cap of
  40 and a window of 6 turns. When 500 sessions exist, the store evicts an arbitrary existing session, a deliberate simplification for a single-user app. Replies are capped at 500 output
  tokens; messages at 1000 characters.
- **Rationale**: PRD Section 4 excludes persistent chat history, and Section 5 requires cost caps. In-memory state needs no
  database write and is erased on restart.
- **Alternatives considered**: Persisted sessions (contradicts the PRD). No cap (unbounded cost).

## R14. Frontend architecture

- **Decision**: React 19 with TypeScript in strict mode; Vite 7; Tailwind CSS 4 through the Vite plugin; react-router 7 with
  `BrowserRouter`. Compare selection is shared through React context (maximum three). Asynchronous loading is a small
  `useAsync` hook with request cancellation. The assistant reducer (`applyAssistantEvent`) is a pure function. The
  development server proxies `/api` to `VITE_BACKEND_URL`.
- **Rationale**: The state is small and local. A context and a hook cover it without adding a data library. Pure reducers and
  the SSE parser are unit-tested without a browser. The proxy means the browser needs no CORS configuration in development.
- **Alternatives considered**: TanStack Query (reasonable later; unnecessary for four pages). Redux (too heavy for this state).
  Component libraries (the spec asks for reusable components styled with Tailwind, which the `ui` folder provides).

## R15. Configuration and secrets

- **Decision**: All environment-specific values come from environment variables with defaults in `application.yml`. Secrets have
  no defaults (the database password is required). The data directory is a `String` in `AppProperties` and converted to a
  path where used, because Spring failed to bind `../data` to a `Path`.
- **Rationale**: Constitution V. Keeping the directory as a string avoids a binding failure found during implementation.
- **Consequence**: The backend does not read `.env` itself (Finding F6).

## R16. Error responses

- **Decision**: Errors use RFC 9457 problem details. `IllegalArgumentException` becomes 400 with the message. Unexpected
  `IllegalStateException` becomes 500 with a generic message; the details are logged, not returned.
- **Rationale**: Consistent client handling; no internal detail reaches the browser (Section 5).
