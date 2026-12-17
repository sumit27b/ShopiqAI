# Implementation Plan: Headphone Shopping Assistant (ShopIQ AI)

**Branch**: none created (spec directory `001-product-shopping-assistant`) | **Date**: 2026-12-17 | **Spec**: [spec.md](spec.md)
**Input**: Feature specification from `specs/001-product-shopping-assistant/spec.md`
**Constitution**: `.specify/memory/constitution.md` v1.0.0

**Note**: This plan documents the architecture that is already implemented in this repository. It was written
from the code, not proposed ahead of it. No code was changed to produce it. Deviations from the spec and the
constitution are listed under [Findings](#findings-deviations-from-spec-and-constitution).

## Summary

The product is a single-user, local web application that helps a shopper choose headphones within a budget.
A backend (Java 21, Spring Boot 4.1.4, Spring AI 2.0.4) searches a sample catalogue (plus an optional, off-by-default
live source), groups likely duplicates, scores products with fixed rules, summarises review themes, answers buying
questions from a cited knowledge base, builds a budget-safe basket, and exposes four read-only tools over MCP.
A React 19 single-page frontend presents search, product detail, comparison, basket and an assistant side panel.

The technical approach keeps the decisions that matter for trust in pure, deterministic Java: scoring, duplicate
matching, basket selection, review analysis and query parsing have no network, model or database dependency.
The language model is optional and sits behind one `LlmClient` seam; with no model configured the assistant runs
in offline mode and answers only from retrieved excerpts. Embeddings run locally by default, so the full test suite
needs no network access.

## Technical Context

**Language/Version**: Java 21 (backend); TypeScript ~5.9 in strict mode (frontend)

**Primary Dependencies**:
- Backend: Spring Boot 4.1.4 (parent), Spring AI 2.0.4 (BOM; the documented compatible pair with Boot 4.1.x), Spring
  Web MVC (SSE via `SseEmitter`), Spring Data JPA, Flyway, Spring AI OpenAI starter (optional model), Spring AI pgvector
  vector store, Spring AI MCP server (streamable HTTP), Apache Commons CSV 1.14.1, Jakarta Validation.
- Frontend: React 19, Vite 7, Tailwind CSS 4 (via `@tailwindcss/vite`), react-router 7.

**Storage**: PostgreSQL 17 with pgvector (`pgvector/pgvector:pg17`, Docker Compose). Relational tables `products`,
`listings`, `reviews`, `match_flags` (Flyway V1). Knowledge chunks in the Spring AI `vector_store` table (default name,
not overridden). No user data is stored. See [data-model.md](data-model.md).

**Testing**: Backend: JUnit 5, Mockito, AssertJ, Spring Boot WebMvc test slice, and a retrieval evaluation test. Frontend:
Vitest 3, jsdom, React Testing Library 16, jest-dom 6, user-event 14.

**Target Platform**: Developer workstation (Linux verified; Docker for PostgreSQL); the UI runs in a modern browser.

**Project Type**: Web application (backend API plus single-page frontend), single user, run locally.

**Performance Goals**: The spec requires 95% of sample-catalogue searches in under 3 seconds (SC-001). This has not yet
been measured. No other throughput target applies to a single-user local app.

**Constraints**:
- Tests run offline: no network, no language model, no live source (FR-036).
- Assistant cost caps: 500 output tokens per call, 40 requests per session, 6-turn history window, 1000 characters
  per message.
- Live source (when enabled): 2 s connect timeout, 3 s read timeout; failure produces a warning, not an error.
- Secrets come only from environment variables; `.env` is git-ignored.
- Schema is managed by Flyway; JPA `ddl-auto` is `validate`.

**Scale/Scope**: One user. Current sample data: 9 products, 12 listings, 18 reviews, 2 review flags, 6 knowledge documents
(26 passages). 4 MCP tools. 37 functional requirements, 10 success criteria.

## Constitution Check

*GATE: checked before Phase 0 research and again after Phase 1 design.*

| # | Principle (constitution v1.0.0) | Result | Evidence and notes |
|---|---|---|---|
| I | Deterministic, Explainable Value Scoring | PASS | `ValueScoreCalculator` is rule-based with weights 40/30/20/10; `ScoreBreakdown` shows each factor and its warnings; 9 unit tests. |
| II | Honest Data Provenance | PASS | Money is `BigDecimal`; `listings.price_amount` is `NUMERIC(12,2)` with currency and `retrieved_at`; sample rows are labelled "Sample data"; a failing source yields a warning. |
| III | Grounded Assistant: Cite or Say "Not Covered" | PASS, with note | Citations `[n]` and the "not covered" path are implemented and tested (`AssistantServiceTest`, `KnowledgeRetrievalEvalTest`). Note: the similarity margin is narrow (see research R7). |
| IV | Budget-Safe Basket | PASS | `BasketOptimizerTest` checks the total never exceeds the budget across a range of budgets; `NO_MATCH` names the constraint and gives a suggestion. |
| V | Secrets, Privacy and Read-Only Integration | PASS, with note | `.env` is git-ignored; `.env.example` holds placeholders; MCP tools are read-only; the assistant logs only exception types. Note: the admin ingest endpoint is documented as local-only but not enforced (Finding F8). |
| VI | Clean Boundaries and Pinned Stack | PASS | The four pure-logic classes (`ValueScoreCalculator`, `BasketOptimizer`, `ReviewThemeAnalyzer`, `SearchQueryParser`) no longer carry `@Component` and have no Spring imports. They are registered with `@Bean` methods in `config/AppConfig` (Finding F1; T028, T039, T048). Evidence: `grep -n "@Component"` on those four files returns nothing; `grep -c springframework` on each returns 0; `domain/` has no Spring imports. |

**Gate outcome**: All gates pass. The principle VI failure (Finding F1) was an unjustified Spring dependency in pure-logic classes. It was fixed by T028, T039 and T048 and is recorded in Complexity Tracking. The design artifacts describe the code as built.

**Post-design re-check**: Design artifacts introduce no new principle violation. The contracts and data model describe
the existing code and add no new dependencies.

## Project Structure

### Documentation (this feature)

```text
specs/001-product-shopping-assistant/
├── spec.md              # Feature specification (source of requirements)
├── plan.md              # This file
├── research.md          # Phase 0: decisions and rationale
├── data-model.md        # Phase 1: entities, tables, rules
├── quickstart.md        # Phase 1: runnable validation guide
├── contracts/
│   ├── http-api.md          # REST endpoints
│   ├── assistant-stream.md  # SSE events from the assistant
│   └── mcp-tools.md         # Four MCP tools
├── checklists/
│   └── requirements.md  # Spec quality checklist (all pass)
└── tasks.md             # Created by /speckit-tasks, not by this plan
```

### Source Code (repository root)

```text
backend/                                  # Spring Boot 4.1.4 / Java 21 / Maven
├── pom.xml
└── src/main/
    ├── java/com/shopiqai/
    │   ├── ShopIqAiApplication.java
    │   ├── domain/       # Pure records and enums: Product, Listing, HeadphoneSpecs, Review, Preference, ValueScore...
    │   ├── scoring/      # ValueScoreCalculator (rules), ProductScorer (applies to a result set)
    │   ├── matching/     # ProductMatcher: duplicate rules (pure Java, wired by AppConfig)
    │   ├── reviews/      # ReviewThemeAnalyzer: lexicon sentiment, themes
    │   ├── search/       # SearchQueryParser, CandidateBuilder, SearchService, ProductQueryService
    │   ├── basket/      # BasketOptimizer (greedy), BasketConstraints, BasketService, BasketRequest/Result
    │   ├── catalog/      # JPA entities, repositories, CatalogImporter (seeding), CatalogService
    │   ├── sources/      # ProductSourceAdapter; SampleCatalogAdapter (CSV); LiveHttpSourceAdapter (optional)
    │   ├── knowledge/    # MarkdownChunker, LocalHashingEmbeddingModel, KnowledgeIngestionService, KnowledgeRetriever
    │   ├── assistant/    # LlmClient seam, SpringAiLlmClient, AssistantService, SessionStore, AssistantEvent
    │   ├── mcp/          # CatalogTools: four read-only @Tool methods
    │   ├── config/       # AppProperties, AppConfig (@Bean wiring), WebConfig (CORS)
    │   └── web/          # Controllers and ApiExceptionHandler (RFC 9457 problem details)
    └── resources/
        ├── application.yml
        └── db/migration/V1__create_catalog.sql

backend/src/test/java/com/shopiqai/  # Unit, slice and evaluation tests (see quickstart.md)

frontend/                                 # React 19 / Vite 7 / TypeScript strict / Tailwind 4
├── src/
│   ├── api/          # client (fetch helpers), shopiqApi (typed calls), sse (stream parser), types
│   ├── components/
│   │   ├── ui/       # Reusable primitives: Button, Card, Badge, Alert, TextField, ProgressBar, SourceBadge...
│   │   ├── layout/   # AppShell (header, nav, assistant side panel)
│   │   ├── search/   # SearchForm, InterpretedQuery, SourceStatusBar, ReviewFlagNotice
│   │   ├── product/  # ProductCard, ScoreBreakdown, ReviewInsightsPanel, ComparisonTable, ListingList
│   │   ├── basket/   # BasketForm, BasketResultView
│   │   └── assistant/# AssistantPanel, MessageBubble, CitationList, ToolActivity
│   ├── hooks/        # CompareSelection (context, max 3), useAsync
│   ├── lib/          # format, session, assistantState (pure reducer)
│   ├── pages/        # SearchPage, ProductPage, ComparePage, BasketPage, NotFoundPage
│   ├── test/         # setup and fixtures
│   ├── App.tsx       # routes under AppShell
│   └── main.tsx      # BrowserRouter, CompareSelectionProvider, StrictMode
└── vite.config.ts    # React + Tailwind plugins; /api proxy to VITE_BACKEND_URL; Vitest config

data/                                     # products.csv, reviews.csv, knowledge/*.md (sample and guidance content)
docker-compose.yml                        # PostgreSQL 17 + pgvector, named volume
.env.example                              # placeholders; copy to .env (git-ignored)
```

**Structure Decision**: A two-unit web application (backend API plus SPA) in one repository, with the database in Docker
Compose. Backend packages separate pure domain logic from Spring wiring, as far as the code currently does (see
Finding F1). Frontend components are split into reusable `ui` primitives and feature folders, and pages only compose them.

## Complexity Tracking

> Filled because Constitution Check has a failing gate and because two elements add dependency weight.

| Violation or addition | Why needed | Simpler alternative rejected because |
|---|---|---|
| **Principle VI: `@Component` on `ValueScoreCalculator`, `BasketOptimizer`, `ReviewThemeAnalyzer`, `SearchQueryParser`** (failing gate) | No requirement needs it. It is a development convenience. | `ProductMatcher` already shows the compliant pattern: a plain class registered with `@Bean` in `AppConfig`. This is the planned fix (F1). It is not justified and must not be carried forward. |
| Spring AI MCP server and Spring AI pgvector store | FR-026 requires four MCP tools; FR-013 requires retrieval on pgvector (PRD D-stack). | Hand-written JSON-RPC and raw vector SQL would duplicate maintained libraries and increase risk; the libraries are pinned to one tested pair. |
| Model seam `LlmClient` with an offline mode | Section 5 requires one swappable provider, and FR-017 requires working without a model. | Calling the provider directly from the service would couple business logic to one vendor and make offline tests impossible. |

## Findings (deviations from spec and constitution)

These are observations from the code, recorded for the maintainer. **The spec was not changed.** Each finding needs
a decision: fix the code, or amend the spec or constitution with a reason. The tasks step should turn the chosen
fixes into work items.

- **F1 (constitution VI, failing gate)**: `scoring/ValueScoreCalculator.java:21`, `basket/BasketOptimizer.java:20`,
  `reviews/ReviewThemeAnalyzer.java:19` and `search/SearchQueryParser.java:22` carry `@Component`. Remediation: remove the
  annotation and register each class with a `@Bean` method in `config/AppConfig.java`, as `ProductMatcher` already is.
  The tests use direct construction, so they should not change.
  **Status: resolved** (T028, T039, T048). The `@Bean` methods are in `AppConfig`; `mvn test` passes.

- **F2 (spec edge case: unknown brand)**: The spec says a request naming a brand the catalogue does not carry gets a
  message that no results match that brand. The code only recognises brands already in the catalogue
  (`search/SearchQueryParser` uses `knownBrands`). An unknown brand word is ignored, and the search returns general
  results or the generic warning "No headphones matched this request." (`search/SearchService.java:78-80`).
  **Decision (default taken, 2026-12-17): keep the current behaviour and change the spec edge case** (T031). The unknown brand word is ignored and the other matches are returned. Locked by `SearchQueryParserTest.unknownBrandWordIsIgnoredRatherThanInventedAsABrand` (T032). **Status: resolved by decision.**

- **F3 (spec edge case: malformed live data)**: The spec says malformed live items are ignored and valid items kept. In
  `search/CandidateBuilder.java:68-78`, the whole live source sits inside one `try`, so a single bad item (for example, a
  null price reaching `Listing.live`) fails the entire source for that request and shows "unavailable". Remediation:
  validate or catch per item inside the loop, and keep the source marked OK when some items were valid.
  **Status: resolved** (T029 per-item check and skip warning; T030 test `malformedLiveListingIsSkippedAndTheRestOfTheSourceIsKept`).

- **F4 (spec wording: missing reviews)**: US4 scenario 2 says the score must state sentiment is unknown "rather than
  treating it silently as neutral". The code gives a neutral value of 50 for the sentiment factor
  (`scoring/ValueScoreCalculator.java:158-159`) and adds a warning. The warning makes it non-silent, but the 50 still
  moves the total. **Decision (default taken, 2026-12-17): keep the neutral value and document it** in the backend README limitations. Covered by `ValueScoreCalculatorTest.noReviewsGivesNeutralSentimentAndAWarning`. **Status: resolved by decision.**

- **F5 (FR-035, FR-037, SC-009 not yet met)**: No `README.md` exists at the root, in `backend/`, or in `frontend/`. The
  Maven wrapper is also absent, so instructions must use a system `mvn`. Remediation: write the three READMEs
  (in the tasks step).
  **Status: resolved** (T071 to T073 written). The Maven wrapper was not added (T082 is optional; default taken: skip).

- **F6 (FR-035)**: The backend does not read `.env`. A developer must load it into the shell (`set -a; source .env;
  set +a`) before running the backend, or the required database password is missing. Remediation: document it, and make
  the README's first run command include it. (The database URL now uses `DB_PORT` and `DB_NAME`, so the same `.env`
  works for both the backend and Compose; this was fixed during implementation.)
  **Status: resolved** (T017 verified startup with `.env` loaded; the READMEs document the `set -a` step).

- **F7 (verification gaps)**: (a) Live tool calling by a language model has not been exercised, because no provider key is
  configured (FR-015, FR-016 are verified only through the tool and offline paths). (b) SC-001 timing is not measured.
  (c) The MCP tools were checked over HTTP, not with a full MCP client session in a model.
  **Status:** (a) open, blocked by T064 (needs a provider key and the user's choice, D1). (b) resolved: T080 measured a p95 of 57 ms over 20 searches, against a 3 s target. (c) partly resolved: T068 checked `initialize`, `tools/list` and `tools/call` over HTTP with JSON-RPC; a full MCP Inspector session was not run.

- **F8 (FR-029 risk)**: The ingest endpoint `POST /api/admin/ingest` is documented as local-only but is not restricted
  by the app. FR-029 is met as written (documented). If the port is exposed beyond the machine, anyone can trigger
  ingestion. Consider binding to loopback for local runs; this was not changed.
  **Decision (default taken, 2026-12-17): keep it and document local-only use** in the README limitations. **Status: resolved by decision.**

- **F9 (retrieval margin)**: The similarity threshold 0.18 separates the unsupported questions (maximum about 0.16) from
  the answerable ones (minimum about 0.17) by a narrow margin. The evaluation gate passes, but any change to chunking,
  the embedding model, or the threshold must re-run it (constitution quality gate).
  **Status: documented** (README limitations, T072). `KnowledgeRetrievalEvalTest` passes in the test runs (T081).

- **F10 (spec US6 scenario 6: request limit)**: The per-session request cap is implemented
  (`SessionStore.tryReserveRequest`, checked before any model call in `AssistantService`). An earlier review said no test covered it, and that was wrong: `AssistantServiceTest.sessionRequestLimitStopsFurtherCalls` already asserts the limit error. The real gap was that nothing checked that the model is not called for the refused request. **Status: resolved** (T062): `requestBeyondTheSessionLimitNeverReachesTheModel` counts model calls with `FakeLlm.calls`. That test uses a cap of 3 rather than 40, which is the same rule at a smaller size.

- **F11 (compare with a budget)**: `ProductQueryService.compare` passes the budget to the scorer, which drops products whose
  cheapest listing is over budget. Those products are missing from `products` and are not reported in `missingIds`, so a
  shopper can compare fewer items than they selected without being told. The spec does not define this case. Decision
  **Decision (default taken, 2026-12-17): keep the behaviour and document it** in the backend and frontend READMEs. Locked by `ProductQueryServiceTest.productOverBudgetIsOmittedFromTheComparison` (T040). **Status: resolved by decision.**
