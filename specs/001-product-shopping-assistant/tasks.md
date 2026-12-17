# Tasks: Headphone Shopping Assistant (ShopIQ AI)

**Input**: Design documents from `specs/001-product-shopping-assistant/`
**Prerequisites**: [plan.md](plan.md) (required), [spec.md](spec.md) (required), [research.md](research.md),
[data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md)
**Constitution**: `.specify/memory/constitution.md` v1.0.0

**Status legend**: `[X]` = the repository already satisfies the task; the evidence is cited. `[ ]` = real remaining work.
Dates in evidence refer to the live checks run on 2026-12-17.

**Tests**: Test tasks are included because the spec's Independent Test sections, success criteria SC-003, SC-004,
SC-005, SC-006 and SC-010, and FR-036 require them, and because the user asked for specific tests (F3, F10).

**Organization**: Setup, then Foundational, then one phase per user story in priority order, then Polish.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Different files, no dependency on an incomplete task. Tasks that touch `config/AppConfig.java` are never [P].
- **[Story]**: US1 to US8, from spec.md. Setup, Foundational and Polish tasks have no story label.

## Decisions taken by default (no user answer needed)

These were open in plan.md. Each default keeps the current behaviour and is recorded in T074.

| Finding | Default taken | Where it is recorded |
|---|---|---|
| F2 unknown brand | Keep current behaviour: unknown brand words are not filters; generic no-match message | T031 (spec), T032 (test), T074 (plan) |
| F4 no-review sentiment | Keep neutral 50 with a warning, and say so in the README | T045 (test), T072 (README), T074 (plan) |
| F8 admin ingest not restricted in code | Keep it; document local-only use (FR-029 as written) | T072 (README), T074 (plan) |
| F11 compare with budget omits over-budget products | Keep it; document the behaviour | T040 (test), T072 (README), T074 (plan) |
| D1 live language model | Not chosen. Offline mode stays the default | T064 (blocked, see below) |

## Findings to tasks

| Finding (plan.md) | Tasks |
|---|---|
| F1 constitution VI: `@Component` on pure logic | T028, T039, T048, T079 |
| F2 unknown brand | T031, T032 |
| F3 malformed live listing fails whole source | T029, T030 |
| F4 no-review sentiment | T045, T072, T074 |
| F5 no READMEs, no Maven wrapper | T071, T072, T073, T082 |
| F6 backend does not read `.env` | T017, T072, T073 |
| F7 verification gaps | T064 (blocked), T068, T078, T080 |
| F8 admin ingest unrestricted | T072, T074 |
| F9 retrieval margin | T072, T081 |
| F10 request limit untested | T062 |
| F11 compare budget | T040, T072, T074 |

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Repository layout, pinned toolchains and safe defaults for secrets and data.

- [X] T001 Create the two-unit repository layout: `backend/` (Maven project), `frontend/` (Vite project), `data/` and `docker-compose.yml`. Evidence: `backend/pom.xml`, `frontend/package.json`, `docker-compose.yml`, `data/`.
- [X] T002 Pin the backend stack in `backend/pom.xml`: parent `spring-boot-starter-parent` 4.1.4, `spring-ai-bom` 2.0.4, `java.version` 21; starters for webmvc, validation, actuator, data-jpa, flyway, postgresql, Spring AI OpenAI model, pgvector vector store and MCP server (webmvc); `commons-csv` 1.14.1; `spring-boot-webmvc-test` in test scope. Evidence: `backend/pom.xml`.
- [X] T003 [P] Pin the frontend toolchain in `frontend/package.json` (React 19, Vite 7, TypeScript ~5.9, Tailwind CSS 4, react-router 7, Vitest 3) and configure `frontend/tsconfig.app.json` (strict, `noUncheckedIndexedAccess`, `noUnusedLocals`, `verbatimModuleSyntax`) and `frontend/vite.config.ts` (React and Tailwind plugins, `/api` proxy to `VITE_BACKEND_URL`, Vitest jsdom). Evidence: `frontend/tsconfig.app.json`, `frontend/vite.config.ts`; `npm run build` passes.
- [X] T004 [P] Create the root `.gitignore`: `.env`, `.env.*`, `!.env.example`, `.claude/settings.local.json`, `backend/target/`, `frontend/dist/`, `frontend/node_modules/`, `frontend/coverage/`, editor and OS files. Evidence: `.gitignore`.
- [X] T005 [P] Create `.env.example` with placeholders only: `DB_PASSWORD=change-me-local-only`, `OPENAI_API_KEY=` (blank), `AI_CHAT_PROVIDER=none`, `AI_EMBEDDING_PROVIDER=local`, `EMBEDDING_DIMENSIONS=1536`, `LIVE_SOURCE_ENABLED=false`. Evidence: `.env.example`.
- [X] T006 [P] Create `docker-compose.yml`: service `db` on `pgvector/pgvector:pg17`; `POSTGRES_PASSWORD: ${DB_PASSWORD:?Set DB_PASSWORD in .env (see .env.example)}`; port `${DB_PORT:-5432}:5432`; named volume `shopiqai-pgdata`; `pg_isready` healthcheck. Evidence: `docker-compose.yml`; `shopiqai-db` reported healthy on 2026-12-17.
- [X] T007 [P] Create the sample data: `data/products.csv` (12 listings for 9 products), `data/reviews.csv` (18 reviews), and `data/knowledge/` (6 documents: buying guides for ANC, battery, comfort and travel, `spec-glossary.md`, `faq.md`). Evidence: the files exist; startup logs show 9 products, 12 listings, 18 reviews, 2 flags, 6 documents, 26 passages.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Schema, configuration, pure domain types, persistence and the error model. Every story depends on these.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T008 Create the Flyway V1 schema in `backend/src/main/resources/db/migration/V1__create_catalog.sql` with the constraints from [data-model.md](data-model.md), quoted verbatim: `battery_hours INTEGER CHECK (battery_hours IS NULL OR battery_hours >= 0)`; `weight_grams INTEGER CHECK (weight_grams IS NULL OR weight_grams > 0)`; `price_amount NUMERIC(12, 2) NOT NULL CHECK (price_amount >= 0)`; `rating INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5)`; `CONSTRAINT uq_listing_source UNIQUE (source, source_product_id)`; `body VARCHAR(1000) NOT NULL`; `reason VARCHAR(255) NOT NULL`. Evidence: the migration file; applied at startup.
- [X] T009 Configure `backend/src/main/resources/application.yml`: datasource URL `${DB_URL:jdbc:postgresql://localhost:${DB_PORT:5432}/${DB_NAME:shopiqai}}` (built from `DB_PORT` and `DB_NAME`, fixed on 2026-12-17); `password: ${DB_PASSWORD}` with no default; `jpa.hibernate.ddl-auto: validate`; Flyway enabled; virtual threads enabled; `spring.ai.model.chat: ${AI_CHAT_PROVIDER:none}`; `spring.ai.model.embedding: ${AI_EMBEDDING_PROVIDER:local}`; `app.*` settings. Evidence: `backend/src/main/resources/application.yml`.
- [X] T010 Create `backend/src/main/java/com/shopiqai/config/AppProperties.java` (record for `app.*`, with `dataDir` kept as a `String` because binding `../data` to `Path` failed) and `backend/src/main/java/com/shopiqai/config/WebConfig.java` (CORS for `/api/**` from the configured origins; methods GET, POST, OPTIONS; headers `Content-Type` and `X-Session-Id`). Evidence: both files; `BasketControllerTest` loads `AppProperties` through its test configuration.
- [X] T011 Create the pure domain records and enums in `backend/src/main/java/com/shopiqai/domain/`: `HeadphoneSpecs` (`null` = unknown), `Listing` (factories `sample(...)` and `live(...)`), `Product`, `Review` (rating 1 to 5), `Preference` (`parseAll` rejects unknown names with `Unknown preference: <name>. Use battery, comfort, anc, travel or wireless.`), `ScoreFactor`, `ValueScore`. Evidence: the files; no Spring imports in `domain/`.
- [X] T012 Create persistence in `backend/src/main/java/com/shopiqai/catalog/`: entities `entity/ProductEntity.java`, `entity/ListingEntity.java`, `entity/ReviewEntity.java`, `entity/MatchFlagEntity.java`; repositories `repository/ProductRepository.java` and `repository/MatchFlagRepository.java`; `CatalogService.java` (read-only mapping to domain types); `CatalogSeeder.java` (seeds when `app.catalog.seed-on-startup` is true). Evidence: the files; `CatalogImporterTest` (6 tests).
- [X] T013 Create the source boundary in `backend/src/main/java/com/shopiqai/sources/`: `ProductSourceAdapter.java` (interface: `name()`, `isLive()`, `fetch(query)`), `RawListing` (record), and `SampleCatalogAdapter.java` (reads `data/products.csv` and `data/reviews.csv` with commons-csv). Evidence: the files; `CandidateBuilderTest` (4 tests) uses the adapter interface.
- [X] T014 [P] Create `backend/src/main/java/com/shopiqai/web/ApiExceptionHandler.java`: `IllegalArgumentException` becomes HTTP 400 with its message as `detail`; `IllegalStateException` becomes HTTP 500 with a generic message, and the detail is logged, not returned. Evidence: the file; `BasketControllerTest.nonPositiveBudgetIsRejectedBeforeReachingTheService` checks 400.
- [X] T015 [P] Create the frontend API layer: `frontend/src/api/client.ts` (`ApiError`, `getJson`, `postJson`, `query`), `frontend/src/api/shopiqApi.ts` (typed calls and `streamAssistant`), `frontend/src/api/types.ts` (mirrors the backend records), `frontend/src/api/sse.ts` (incremental SSE parser). Evidence: `frontend/src/api/sse.test.ts` (5 tests).
- [X] T016 [P] Create reusable UI primitives in `frontend/src/components/ui/` (`Button`, `Card`, `Badge`, `Alert`, `TextField`, `ProgressBar`, `SourceBadge`, `Spinner`, `EmptyState`, `Disclaimer`, barrel `index.ts`) and `frontend/src/lib/format.ts` (INR formatting, score tones, `specValue`). Evidence: `frontend/src/lib/format.test.ts` (4 tests).
- [X] T017 Verify startup with `.env` loaded (F6, and the datasource fix in T009): `cd backend && set -a && source ../.env && set +a && PORT=8081 mvn spring-boot:run`. Expect the log to show a JDBC URL using the `DB_PORT` from `.env` (5433 locally), Flyway applying V1, and `curl -s localhost:8081/actuator/health` to return `{"status":"UP"}`. The database container is already running and healthy on port 5433. Evidence: backend started on port 8081 with `.env` loaded; `/actuator/health` UP; Flyway applied against `localhost:5433`.

**Checkpoint**: Foundation ready. User story work can start.

---

## Phase 3: User Story 1 - Find headphones that fit a budget and need (Priority: P1) 🎯 MVP

**Goal**: A shopper enters a plain-language request with a budget and gets a ranked, sourced shortlist (FR-001 to FR-004, FR-006, FR-009 to FR-011 in part).

**Independent Test** ([quickstart.md](quickstart.md) S1): a budgeted search returns only products with a listing within budget, ordered by value score, each price labelled with its source and time. A live source failure leaves sample results visible with a warning (S2).

### Tests for User Story 1

- [X] T018 [P] [US1] Unit tests for the rule-based request parser in `backend/src/test/java/com/shopiqai/search/SearchQueryParserTest.java` (8 tests), including model-code handling for the budget.
- [X] T019 [P] [US1] Unit tests for candidate building in `backend/src/test/java/com/shopiqai/search/CandidateBuilderTest.java` (4 tests), including the live source failure path: status `FAILED` and the warning `Live source '<name>' is unavailable; showing sample results only.`
- [X] T020 [P] [US1] Unit tests for the value score in `backend/src/test/java/com/shopiqai/scoring/ValueScoreCalculatorTest.java` (9 tests): weights and determinism.
- [X] T021 [P] [US1] Component tests for `frontend/src/components/search/SearchForm.test.tsx` (2 tests): non-numeric budgets are rejected; `₹5,000` is submitted as `5000`.
- [X] T022 [P] [US1] Page test in `frontend/src/pages/SearchPage.test.tsx` (2 tests): the request is read from the URL, so a shared link reproduces the search.

### Implementation for User Story 1

- [X] T023 [US1] Implement `SearchQueryParser` in `backend/src/main/java/com/shopiqai/search/SearchQueryParser.java`: rule-based extraction of budget (ignores model codes; accepts ₹100 to ₹10,000,000), preferences (keywords) and brands (whole-word matches against known brands).
- [X] T024 [US1] Implement `CandidateBuilder` in `backend/src/main/java/com/shopiqai/search/CandidateBuilder.java`: catalogue candidates plus live adapters; a live failure yields a `FAILED` source status and a warning; live listings merge through `ProductMatcher` or are flagged for review.
- [X] T025 [US1] Implement `ValueScoreCalculator` (weights 40/30/20/10; sentiment neutral 50 with a warning when there are no reviews) in `backend/src/main/java/com/shopiqai/scoring/ValueScoreCalculator.java`, and `ProductScorer` in `backend/src/main/java/com/shopiqai/scoring/ProductScorer.java` (drops products with no listing within budget; orders by total desc, price asc, id asc).
- [X] T026 [US1] Implement `SearchService` in `backend/src/main/java/com/shopiqai/search/SearchService.java` (budget override wins over text budget; positive budget required; brand filter; empty-result warning) and `GET /api/search` in `backend/src/main/java/com/shopiqai/web/ProductController.java`.
- [X] T027 [US1] Build the search UI: `frontend/src/pages/SearchPage.tsx` (URL-driven query), `frontend/src/components/search/SearchForm.tsx`, `InterpretedQuery.tsx`, `SourceStatusBar.tsx`, `ReviewFlagNotice.tsx`, and `frontend/src/components/product/ProductCard.tsx`.

### Remediation for User Story 1 (open findings)

- [X] T028 [US1] Fix F1 for `ValueScoreCalculator` and `SearchQueryParser`: remove `@Component` from `backend/src/main/java/com/shopiqai/scoring/ValueScoreCalculator.java` (line 21) and `backend/src/main/java/com/shopiqai/search/SearchQueryParser.java` (line 22), and register each with a `@Bean` method in `backend/src/main/java/com/shopiqai/config/AppConfig.java`, following the existing `productMatcher` bean. Remove any imports that become unused. Run `mvn test`; the existing tests must pass without changes. Evidence: `@Component` removed from `scoring/ValueScoreCalculator.java` and `search/SearchQueryParser.java`; both registered with `@Bean` in `config/AppConfig.java`; `mvn test` passes.
- [X] T029 [US1] Fix F3: in `backend/src/main/java/com/shopiqai/search/CandidateBuilder.java`, in the live loop, handle each `RawListing` separately so one malformed item is skipped instead of failing the source. An item is malformed if its title, source product id or price is missing, or its price is negative; the data-model rule is `price_amount NUMERIC(12,2), NOT NULL, >= 0`. Add a warning `N malformed listing(s) from '<name>' were skipped.` when any are skipped, and keep the source status `OK` with `listingCount` counting the valid items. Evidence: `search/CandidateBuilder.java` checks each listing with `isUsable`, wraps `attach` per item, and logs `N malformed listing(s) from '<name>' were skipped.`; the valid count goes into `SourceStatus`.
- [X] T030 [US1] Add a test for T029 in `backend/src/test/java/com/shopiqai/search/CandidateBuilderTest.java`: a live adapter returns one valid listing and one with a null price; expect the valid product in the results, one skip warning, and status `OK` with `listingCount` 1. Evidence: `CandidateBuilderTest.malformedLiveListingIsSkippedAndTheRestOfTheSourceIsKept` (null-price listing skipped, valid listing kept, one warning, status OK with count 1).
- [X] T031 [P] [US1] Apply F2 default (keep current behaviour) to `specs/001-product-shopping-assistant/spec.md`: replace the edge case "A request names a brand the catalogue does not carry" with the implemented behaviour: unknown brand words are not treated as filters, and the no-match warning is "No headphones matched this request." (or the budget variant). Evidence: `specs/001-product-shopping-assistant/spec.md` edge case states the implemented behaviour (default decision F2).
- [X] T032 [P] [US1] Add a test in `backend/src/test/java/com/shopiqai/search/SearchQueryParserTest.java` that an unknown brand word (for example `Zenith`) is not parsed into `brands` and does not filter results. This locks the decision in T031. Evidence: `SearchQueryParserTest.unknownBrandWordIsIgnoredRatherThanInventedAsABrand`.

**Checkpoint**: User Story 1 works independently. This is the MVP increment.

---

## Phase 4: User Story 2 - Build a basket that never overspends (Priority: P1)

**Goal**: A shopper sets a budget and preferences, and gets one eligible headphone within budget with trade-offs, or a named blocking constraint (FR-021 to FR-025).

**Independent Test** ([quickstart.md](quickstart.md) S6): the total is never greater than the budget; a `NO_MATCH` names the constraint and gives a suggestion.

### Tests for User Story 2

- [X] T033 [P] [US2] Unit tests in `backend/src/test/java/com/shopiqai/basket/BasketOptimizerTest.java` (7 tests), including the budget invariant checked across many budgets.
- [X] T034 [P] [US2] WebMvc slice tests in `backend/src/test/java/com/shopiqai/web/BasketControllerTest.java` (3 tests): omitted `requireAnc` is accepted (regression for the earlier 400); explicit `requireAnc: true` is passed through; a non-positive budget returns 400. Passes in isolation on 2026-12-17.
- [X] T035 [P] [US2] Component tests in `frontend/src/components/basket/BasketForm.test.tsx` (3 tests): default payload; noise-cancelling option; minimum battery validation.

### Implementation for User Story 2

- [X] T036 [US2] Implement `BasketRequest` (`budget` `@NotNull @Positive`; `requireAnc` as nullable `Boolean` with `requiresAnc()`; `minBatteryHours` `@Min(1)`) in `backend/src/main/java/com/shopiqai/basket/BasketRequest.java` and `BasketConstraints` in `backend/src/main/java/com/shopiqai/basket/BasketConstraints.java`.
- [X] T037 [US2] Implement `BasketService` in `backend/src/main/java/com/shopiqai/basket/BasketService.java` (candidate build, scoring, optimiser; cheapest overall reported when nothing is affordable) and `POST /api/basket` in `backend/src/main/java/com/shopiqai/web/BasketController.java`.
- [X] T038 [US2] Build the basket UI: `frontend/src/pages/BasketPage.tsx`, `frontend/src/components/basket/BasketForm.tsx`, and `BasketResultView.tsx` (shows the blocking constraint for `NO_MATCH`).

### Remediation for User Story 2 (open findings)

- [X] T039 [US2] Fix F1 for `BasketOptimizer`: remove `@Component` from `backend/src/main/java/com/shopiqai/basket/BasketOptimizer.java` (line 20) and register it with a `@Bean` method in `backend/src/main/java/com/shopiqai/config/AppConfig.java`. Run `mvn test`. Evidence: `@Component` removed from `basket/BasketOptimizer.java`; `@Bean` in `config/AppConfig.java`; `mvn test` passes.

---

## Phase 5: User Story 3 - Compare two or three headphones side by side (Priority: P2)

**Goal**: A shopper compares 2 or 3 products: specifications, prices with sources, and score factors with weights (FR-005, FR-007 in part, FR-008).

**Independent Test** ([quickstart.md](quickstart.md) S5): `GET /api/compare` with 2 or 3 ids returns the products, and unknown ids are listed in `missingIds`; four ids return 400.

### Tests for User Story 3

- [X] T040 [P] [US3] Create `backend/src/test/java/com/shopiqai/search/ProductQueryServiceTest.java` (Mockito for `CatalogService` and `ProductScorer`): one distinct id is rejected with `Compare between 2 and 3 distinct products`; four distinct ids are rejected the same way; duplicate ids collapse before the count; an unknown id appears in `missingIds`; a product whose cheapest listing is over the budget is omitted from `products` and not added to `missingIds` (the F11 default). Evidence: `backend/src/test/java/com/shopiqai/search/ProductQueryServiceTest.java` (5 tests: distinct-count rules, duplicates collapse, unknown id in `missingIds`, over-budget omission).
- [X] T041 [P] [US3] Create `frontend/src/pages/ComparePage.test.tsx`: with no selection the page shows "Select two or three headphones to compare"; with `compareProducts` mocked, the comparison table shows each product name and its score. Evidence: `frontend/src/pages/ComparePage.test.tsx` (3 tests: empty state, requested ids, missing-product warning); Vitest 29 passed.

### Implementation for User Story 3

- [X] T042 [US3] Implement `ProductQueryService.compare` in `backend/src/main/java/com/shopiqai/search/ProductQueryService.java` (2 to 3 distinct ids; missing ids returned; scores the found products) and `GET /api/compare` in `backend/src/main/java/com/shopiqai/web/ProductController.java`.
- [X] T043 [US3] Build the compare UI: `frontend/src/pages/ComparePage.tsx`, `frontend/src/components/product/ComparisonTable.tsx` (semantic table; "Not listed" for missing values), `frontend/src/hooks/CompareSelection.tsx` (context, maximum 3), the compare count in `frontend/src/components/layout/AppShell.tsx`, and the compare checkbox in `ProductCard.tsx`.


---

## Phase 6: User Story 4 - See review themes and how many reviews they rest on (Priority: P2)

**Goal**: Review themes (battery, comfort, sound, build quality, connectivity) with positive, neutral and negative proportions, and the review count (FR-007, FR-006 sentiment factor).

**Independent Test**: [quickstart.md](quickstart.md) S4: `GET /api/products/{id}` returns `insights.reviewsAnalysed` and four score factors with explanations.

### Tests for User Story 4

- [X] T044 [P] [US4] Unit tests in `backend/src/test/java/com/shopiqai/reviews/ReviewThemeAnalyzerTest.java` (5 tests): theme detection and negation handling.
- [X] T045 [P] [US4] Confirm, or add if missing, a test in `backend/src/test/java/com/shopiqai/scoring/ValueScoreCalculatorTest.java` that a product with zero reviews gets sentiment score 50 and a warning mentioning reviews (F4 default). Check the existing tests first, and do not duplicate one. Evidence: `ValueScoreCalculatorTest.noReviewsGivesNeutralSentimentAndAWarning`.

### Implementation for User Story 4

- [X] T046 [US4] Implement `ReviewThemeAnalyzer` in `backend/src/main/java/com/shopiqai/reviews/ReviewThemeAnalyzer.java` (lexicon polarity, negation flip, `ReviewTheme` enum, `ReviewInsights` with `reviewsAnalysed`) and `GET /api/products/{id}` in `backend/src/main/java/com/shopiqai/web/ProductController.java`.
- [X] T047 [US4] Build the product detail UI: `frontend/src/pages/ProductPage.tsx`, `frontend/src/components/product/ReviewInsightsPanel.tsx` ("Based on N reviews"), and `ScoreBreakdown.tsx` (each factor with weight and explanation).

### Remediation for User Story 4 (open findings)

- [X] T048 [US4] Fix F1 for `ReviewThemeAnalyzer`: remove `@Component` from `backend/src/main/java/com/shopiqai/reviews/ReviewThemeAnalyzer.java` (line 19) and register it with a `@Bean` method in `backend/src/main/java/com/shopiqai/config/AppConfig.java`. Run `mvn test`. Evidence: `@Component` removed from `reviews/ReviewThemeAnalyzer.java`; `@Bean` in `config/AppConfig.java`; `mvn test` passes.

---

## Phase 7: User Story 5 - Group true duplicates and keep different models apart (Priority: P2)

**Goal**: Duplicate listings for the same product are grouped; similar titles with different models stay separate; uncertain pairs are flagged, never auto-merged (FR-004 in PRD numbering; FR-005, FR-006 in spec numbering).

**Independent Test** ([quickstart.md](quickstart.md) S3): review flags are reported for the uncertain pairs, and "similar title, different model" pairs stay separate.

### Tests for User Story 5

- [X] T049 [P] [US5] Unit tests in `backend/src/test/java/com/shopiqai/matching/ProductMatcherTest.java` (8 tests), including the "similar title, different model" case that must stay separate.
- [X] T050 [P] [US5] Import tests in `backend/src/test/java/com/shopiqai/catalog/CatalogImporterTest.java` (6 tests): REVIEW pairs are written to `match_flags`, never merged.

### Implementation for User Story 5

- [X] T051 [US5] Implement `ProductMatcher` in `backend/src/main/java/com/shopiqai/matching/ProductMatcher.java` (MERGE, REVIEW, SEPARATE; brand must agree; model key equality with title similarity at or above threshold; Levenshtein distance up to 2 is REVIEW) and wire it with the `productMatcher` bean in `backend/src/main/java/com/shopiqai/config/AppConfig.java` using `app.catalog.title-similarity-threshold`.
- [X] T052 [US5] Implement `CatalogImporter` in `backend/src/main/java/com/shopiqai/catalog/CatalogImporter.java` (greedy grouping through `ProductMatcher`; `MatchFlagEntity` for REVIEW) and the flags UI in `frontend/src/components/search/ReviewFlagNotice.tsx`.

---

## Phase 8: User Story 6 - Ask buying questions and get answers with citations (Priority: P2)

**Goal**: The assistant answers from the knowledge base with numbered citations; says "not covered" when evidence is missing; shows tool activity; degrades to offline mode; handles failure and session limits (FR-008, FR-009, FR-015 to FR-020 in spec numbering).

**Independent Test** ([quickstart.md](quickstart.md) S7): an answerable question gets a citation; an unsupported question gets "not covered"; with no model configured the reply is offline and quotes excerpts.

### Tests for User Story 6

- [X] T053 [P] [US6] Retrieval evaluation in `backend/src/test/java/com/shopiqai/knowledge/KnowledgeRetrievalEvalTest.java` (3 tests): at least 10 of 13 answerable questions cite correct evidence; the 3 unsupported questions return no evidence.
- [X] T054 [P] [US6] Chunker tests in `backend/src/test/java/com/shopiqai/knowledge/MarkdownChunkerTest.java` (4 tests): one passage per paragraph, prefixed with its section.
- [X] T055 [P] [US6] Service tests in `backend/src/test/java/com/shopiqai/assistant/AssistantServiceTest.java` (9 tests): citations, offline mode, not-covered path, failure message.
- [X] T056 [P] [US6] Frontend tests: `frontend/src/components/assistant/AssistantPanel.test.tsx` (3 tests: streams the reply; restores the question on failure; shows the server message for client errors), `frontend/src/lib/assistantState.test.ts` (5 tests: reducer), `frontend/src/api/sse.test.ts` (5 tests: parser).

### Implementation for User Story 6

- [X] T057 [US6] Implement `MarkdownChunker` in `backend/src/main/java/com/shopiqai/knowledge/MarkdownChunker.java`, `LocalHashingEmbeddingModel` in `backend/src/main/java/com/shopiqai/knowledge/LocalHashingEmbeddingModel.java` (default 1536 dimensions, sign hashing, sublinear term frequency, suffix stemming), `KnowledgeRetriever` in `backend/src/main/java/com/shopiqai/knowledge/KnowledgeRetriever.java` (top-k 4, minimum similarity 0.18), and the `localEmbeddingModel` bean in `backend/src/main/java/com/shopiqai/config/AppConfig.java`.
- [X] T058 [US6] Implement the model seam `LlmClient` in `backend/src/main/java/com/shopiqai/assistant/LlmClient.java` and `SpringAiLlmClient` in `backend/src/main/java/com/shopiqai/assistant/SpringAiLlmClient.java` (returns `Flux.error` when no model is configured).
- [X] T059 [US6] Implement `AssistantService` in `backend/src/main/java/com/shopiqai/assistant/AssistantService.java` (retrieval before the model call; `citations` event; offline mode; failure message `Assistant unavailable, try again.`; 90-second block limit), `SessionStore` in `backend/src/main/java/com/shopiqai/assistant/SessionStore.java` (`tryReserveRequest`, bounded window, session cap), `AssistantEvent` in `backend/src/main/java/com/shopiqai/assistant/AssistantEvent.java`, and `ObservedToolCallback` in `backend/src/main/java/com/shopiqai/assistant/ObservedToolCallback.java` (tool activity events).
- [X] T060 [US6] Implement `POST /api/assistant/messages` as an SSE endpoint in `backend/src/main/java/com/shopiqai/web/AssistantController.java` (`X-Session-Id` required, 8 to 64 characters; 413 when the message exceeds 1000 characters).
- [X] T061 [US6] Build the assistant UI: `frontend/src/components/assistant/AssistantPanel.tsx`, `MessageBubble.tsx`, `CitationList.tsx`, `ToolActivity.tsx`; `frontend/src/lib/assistantState.ts` (pure reducer); `frontend/src/lib/session.ts`; `streamAssistant` in `frontend/src/api/shopiqApi.ts`.

### Remediation for User Story 6 (open findings)

- [X] T062 [US6] Fix F10: add a test in `backend/src/test/java/com/shopiqai/assistant/AssistantServiceTest.java` that, with `max-requests-per-session` at 40, the 41st message in one session emits an `error` event with "This session has reached its request limit. Start a new session to continue." and makes no call to `LlmClient.stream`. The data-model rule being tested, quoted verbatim: "Reserved by `SessionStore.tryReserveRequest` before any model call; at 40 the session gets the limit message and no model call." Evidence: `AssistantServiceTest.requestBeyondTheSessionLimitNeverReachesTheModel` (model call counter unchanged by the refused request). `sessionRequestLimitStopsFurtherCalls` already asserted the error event.
- [X] T063 [P] [US6] Remove the dead branch in `backend/src/main/java/com/shopiqai/assistant/AssistantService.java` (the `if (citations.isEmpty()) { log.debug(...) }` block, around line 101). It has no behaviour; remove the unused import if one becomes unused. Evidence: dead `if (citations.isEmpty()) { log.debug(...) }` removed from `assistant/AssistantService.java`.
- [ ] T064 [US6] BLOCKED — verify live model tool calling (FR-015, FR-016, F7a). This needs a provider key (`OPENAI_API_KEY`, or an OpenAI-compatible endpoint) from the user, and a choice of provider (decision D1). Default if not supplied: offline mode stays the default and this check remains unverified, recorded in the README limitations. When a key is available: set `AI_CHAT_PROVIDER=openai`, ask "Find headphones under ₹3,000", and confirm a `tool` event for `search_products` followed by a reply that quotes a price from the tool result.

---

## Phase 9: User Story 7 - Let an AI client use the catalogue through read-only tools (Priority: P3)

**Goal**: Four read-only tools are available to MCP clients and to the assistant (FR-026, FR-027).

**Independent Test** ([quickstart.md](quickstart.md) S9): the MCP server lists exactly the four tools, and `optimise_basket` returns the same result as `POST /api/basket`.

### Tests for User Story 7

- [X] T065 [P] [US7] Create `backend/src/test/java/com/shopiqai/mcp/CatalogToolsTest.java` (Mockito for the services): `search_products` returns the `SearchService` result; `compare_products` with one id throws `IllegalArgumentException`; `get_product_details` with an unknown id reports an error; `optimise_basket` with `requireAnc` null produces a request where `requiresAnc()` is false; an unknown preference yields `Unknown preference: foo. Use battery, comfort, anc, travel or wireless.` (see [contracts/mcp-tools.md](contracts/mcp-tools.md)). Evidence: `backend/src/test/java/com/shopiqai/mcp/CatalogToolsTest.java` (6 tests: four read-only tools found by reflection, search delegation, compare with one id, unknown product id, unknown preference message, `requiresAnc()` false when null).

### Implementation for User Story 7

- [X] T066 [US7] Implement `CatalogTools` in `backend/src/main/java/com/shopiqai/mcp/CatalogTools.java` with four `@Tool` methods: `search_products`, `get_product_details`, `compare_products`, `optimise_basket`. The class depends only on the search, product and basket services, not on any repository, so it cannot write.
- [X] T067 [US7] Expose the tools: `catalogToolCallbacks` bean in `backend/src/main/java/com/shopiqai/config/AppConfig.java` (`MethodToolCallbackProvider`) and the MCP server settings in `backend/src/main/resources/application.yml` (name `shopiqai-catalog`, protocol `STREAMABLE`, endpoint `/mcp`). Evidence: `tools/list` showed the four tools over HTTP on 2026-12-17.

### Verification for User Story 7

- [X] T068 [US7] Verify MCP with a real client, per [quickstart.md](quickstart.md) S9: connect MCP Inspector (or an equivalent client) to `http://localhost:8081/mcp`, list tools, and call `optimise_basket` with `budgetInr` 5000 and preferences `battery` and `comfort`. Expect the same `status`, `items` and `total` as the `POST /api/basket` call in S6. Evidence: quickstart S9 over HTTP with JSON-RPC (`initialize`, `tools/list`, `tools/call`): server `shopiqai-catalog`, four tools, `optimise_basket` matches the REST basket. An MCP Inspector session was not run.

---

## Phase 10: User Story 8 - Load knowledge-base documents (Priority: P3)

**Goal**: An operator triggers ingestion and gets document and passage counts; repeats do not duplicate (FR-028, FR-029).

**Independent Test** ([quickstart.md](quickstart.md) S10): `POST /api/admin/ingest` returns the counts, and a second run returns the same counts.

### Implementation for User Story 8

- [X] T069 [US8] Implement `KnowledgeIngestionService` in `backend/src/main/java/com/shopiqai/knowledge/KnowledgeIngestionService.java` (reads `app.data-dir/knowledge/*.md`; deletes existing passages by `doc_id`, then adds; returns `IngestResult` with documents and chunks), `AdminController` in `backend/src/main/java/com/shopiqai/web/AdminController.java` (`POST /api/admin/ingest`), and `KnowledgeStartupIngestion` in `backend/src/main/java/com/shopiqai/knowledge/KnowledgeStartupIngestion.java` (runs at startup and logs failures). Evidence: `POST /api/admin/ingest` returned `{"documents":6,"chunks":26}` on 2026-12-17.

### Tests for User Story 8

- [X] T070 [P] [US8] Create `backend/src/test/java/com/shopiqai/knowledge/KnowledgeIngestionServiceTest.java` using a `SimpleVectorStore` and `LocalHashingEmbeddingModel`: ingest a temporary knowledge folder twice; expect the same document and passage counts after each run, and no duplicate `doc_id` values in the store (FR-028). Evidence: `backend/src/test/java/com/shopiqai/knowledge/KnowledgeIngestionServiceTest.java` (ingest twice: same counts, no duplicate chunk ids, two distinct `doc_id` values).

---

## Phase 11: Polish & Cross-Cutting Concerns

**Purpose**: Documentation (FR-035, FR-037, SC-009), decision records, verification of the success criteria, and cleanup.

- [X] T071 [P] Write the root `README.md`: prerequisites; quick start (`cp .env.example .env`, edit `DB_PASSWORD`, `docker compose up -d db`, load `.env` into the shell before the backend, `PORT=8081 mvn spring-boot:run`, `VITE_BACKEND_URL=http://localhost:8081 npm run dev`); the three-minute demo mapped to PRD Section 6; test commands; a PRD-to-spec requirement map; known limitations with links to plan.md findings. Covers F5 and F6. Evidence: `README.md` at the repository root.
- [X] T072 [P] Write `backend/README.md`: prerequisites (Java 21, Maven 3.9+; no Maven wrapper, so use system `mvn`); the environment variable table from `.env.example` and `application.yml` (`DB_URL`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `AI_CHAT_PROVIDER`, `OPENAI_API_KEY`, `OPENAI_BASE_URL`, `AI_CHAT_MODEL`, `AI_EMBEDDING_PROVIDER`, `EMBEDDING_DIMENSIONS`, `LIVE_SOURCE_*`, `APP_DATA_DIR`, `PORT`); how to load `.env` (`set -a && source ../.env && set +a`, F6); a summary of the HTTP API linking [contracts/http-api.md](contracts/http-api.md); the MCP tool list linking [contracts/mcp-tools.md](contracts/mcp-tools.md); the test command; limitations: F2, F4, F7, F8 (the ingest endpoint is local-only by documentation, not by code), F9 (the narrow retrieval margin), F11 (compare with a budget), and offline mode as the default. Evidence: `backend/README.md` (environment table, `.env` loading, API and MCP summary, limitations F2, F4, F8, F9 and F11).
- [X] T073 [P] Write `frontend/README.md`: prerequisites (Node 20+); npm scripts (`dev`, `build`, `typecheck`, `test`, `test:watch`, `preview`); `VITE_BACKEND_URL` for the dev proxy; the folder structure (`api/`, `components/ui` primitives, feature folders, `hooks/`, `lib/`, `pages/`); test conventions. Evidence: `frontend/README.md` (scripts, environment variables, structure, routes, limitations).
- [X] T074 Record the default decisions in `specs/001-product-shopping-assistant/plan.md`: under each of F2, F4, F8 and F11, add "Decision: keep (default taken on 2026-12-17)" and name the document where the behaviour is recorded (spec edge case, README, contract). Do not change the Constitution Check table here (see T079). Evidence: `plan.md` findings F2, F4, F8 and F11 each carry a 'Decision (default taken, 2026-12-17)' note.
- [X] T075 [P] Verify no secrets are tracked: `git ls-files | grep -E '(^|/)\.env$'` returns nothing (checked on 2026-12-17). Repeat before any commit.
- [X] T076 [P] Remove the unused `ProductEntity` setters at `backend/src/main/java/com/shopiqai/catalog/entity/ProductEntity.java` (lines 112 to 118; no callers were found). Keep them only if `mvn test` fails without them. Evidence: unused setters removed from `catalog/entity/ProductEntity.java`; no callers existed; `mvn test` passes.
- [X] T077 [P] Replace the fully-qualified `java.util.ArrayList` in `backend/src/main/java/com/shopiqai/search/ProductQueryService.java` (lines 71 and 72) with an import. Evidence: `search/ProductQueryService.java` imports `java.util.ArrayList`; no fully-qualified name remains.
- [X] T078 Run the quickstart scenarios S1 to S10 on a fresh start, following [quickstart.md](quickstart.md), and record the result of each in a "Run log" section at the end of that file (SC-008 evidence). Evidence: run log in `quickstart.md` section 8 (S1 to S10 and the SC-001 measurement).
- [X] T079 Update the Constitution Check row VI in `specs/001-product-shopping-assistant/plan.md` to PASS, only after T028, T039 and T048 are done, with the evidence that `grep -rn "@Component" backend/src/main/java/com/shopiqai/{scoring,basket,reviews,search}` finds no pure-logic class (service wrappers such as `SearchService` and `ProductQueryService` may keep it). Then mark F1, F3 and F10 resolved in plan.md once T028 to T030 and T062 pass. Evidence: `plan.md` Constitution Check row VI is PASS; no `@Component` or Spring import remains in the four classes.
- [X] T080 Measure SC-001: run the demo search 20 times with `curl -s -o /dev/null -w "%{time_total}\n"` against the running backend, record the 95th percentile in the quickstart run log, and compare it with 3 seconds. Evidence: 20 searches against the running backend: median 42 ms, p95 57 ms, max 65 ms (target p95 under 3 s), recorded in `quickstart.md` section 8.
- [X] T081 Verify FR-036 and SC-010: run `mvn test` and `npm test` with no network access (for example in a network namespace, `unshare -rn`, if the environment permits; otherwise say so) and record the counts. Expected: backend 66 tests and frontend 26 tests, plus the new tests from T030, T032, T040, T041, T045, T062, T065 and T070. Evidence: with no network (`unshare -rn`, `mvn -o`): backend 81 tests, 0 failures; `vitest run` 29 passed; `npm run build` passes.
- [ ] T082 [P] Optional, default is skip: add a Maven wrapper (`mvnw`) to `backend/` so that setup does not need a system Maven (F5). If added, document it in `backend/README.md` (T072). Skipped: optional, default taken (no Maven wrapper; system `mvn` is documented).

**Final regression gate**: after all tasks, run `mvn test` in `backend/`, `npm test` and `npm run build` in `frontend/`, and confirm all pass. Record the counts in T078.

---

## Dependencies & Execution Order

### Phase dependencies

- **Setup (Phase 1)**: none. Complete (all `[X]`).
- **Foundational (Phase 2)**: depends on Setup. Blocks all user stories. Its only open task is T017, which is a verification.
- **User stories (Phases 3 to 10)**: depend on Foundational. They are independent of each other except where noted below.
- **Polish (Phase 11)**: depends on the user stories it documents. T079 depends on T028, T039 and T048; T078 to T081 depend on everything else.

### User story dependencies

- **US1 (P1)**: independent after Foundational. MVP.
- **US2 (P1)**: independent after Foundational. Uses `ValueScoreCalculator` and `ProductScorer`, which are implemented in US1 (T025). Start US2 after US1 or in parallel only if the score code is not being changed.
- **US3 (P2)**: uses `ProductScorer` (US1) and product details (US4 page). Compare endpoint is independent.
- **US4 (P2)**: uses `ReviewThemeAnalyzer`; the product page is shared with US3.
- **US5 (P2)**: independent after Foundational (matcher and importer).
- **US6 (P2)**: independent after Foundational (knowledge base and assistant). T062 needs T059.
- **US7 (P3)**: uses the search, product and basket services from US1, US2 and US3.
- **US8 (P3)**: independent after Foundational.

### Within each story

- Tests written for the story come before its remediation tasks.
- Remediation tasks for F1 (T028, T039, T048) edit `AppConfig.java`, so run them one at a time.
- T029 before T030 (the test checks the fix).

### Parallel opportunities

- Setup tasks T003 to T007 were independent (done).
- Foundational T014, T015 and T016 are independent.
- Within US1: tests T018 to T022 are independent; remediation T031 and T032 are independent of each other and of T028 to T030.
- Stories US1, US5, US6 and US8 can be worked in parallel by different people after Foundational.
- Polish T071, T072 and T073 are independent documents and can be written in parallel.

## Parallel example: User Story 1 remediation

```bash
# Different files, no dependency between them:
Task: "T031 Update the unknown-brand edge case in specs/001-product-shopping-assistant/spec.md"
Task: "T032 Add the unknown-brand test in backend/src/test/java/com/shopiqai/search/SearchQueryParserTest.java"

# Sequential, same file set:
Task: "T028 Move ValueScoreCalculator and SearchQueryParser to @Bean in config/AppConfig.java"
Task: "T029 Per-item tolerance in backend/src/main/java/com/shopiqai/search/CandidateBuilder.java"
Task: "T030 Add the malformed-listing test in CandidateBuilderTest.java"
```

## Implementation strategy

### MVP first (User Story 1 only)

1. Setup and Foundational are complete except T017. Finish T017 first.
2. US1 is complete except its remediation (T028 to T032). Finish those; they are required by the constitution (T028) and the spec edge cases (T029, T031).
3. Validate US1 with [quickstart.md](quickstart.md) S1 to S3.
4. Demo the search before starting other stories.

### Incremental delivery

1. Foundation plus US1: search and the score (MVP).
2. Add US2: basket, which is required for the budget guarantee.
3. Add US3 and US4: comparison and review insights.
4. Add US5 and US6: duplicates are already verified; the assistant needs T062 and T064.
5. Add US7 and US8: tools and ingestion verification.
6. Polish: documentation, decisions, success criteria measurements.

## Notes

- `[X]` tasks were verified against the repository on 2026-12-17. Re-run the cited test if the file changes.
- Blocked: T064 needs a provider key and a decision from the user (D1). It does not block any other task.
- No commit is part of these tasks. Commit only when the user asks.
