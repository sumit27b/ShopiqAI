# ShopIQ AI — Product Requirements (PRD)

> **ShopIQ AI** helps **a budget-conscious shopper buying a product in any category** do **one job: pick the right product within a budget and understand the trade-offs**. Headphones are the sample category. They **type a request in plain language with a budget (for example, "headphones under ₹5,000 for travel, long battery life and comfort")**, the app **finds matching products from a sample catalogue and one optional live source, scores them with deterministic Java logic, summarises review themes, answers buying questions from a cited knowledge base, and builds a basket within budget**, and they get **a ranked shortlist with explanations, citations, and a basket total that never exceeds the budget**. It is done when **the demo scenario in section 6 runs end to end on a fresh clone with the README steps alone**.

**Written for:** the capstone student, as the working scope document to build from.

---

## 1. Problem

Price-comparison tools show the cheapest listing, not the best fit. The same product model appears under slightly different titles on different sellers, spec sheets are hard to compare, and review sentiment is buried in long text. The user wants a decision, not a list.

## 2. Users and happy path

**User:** one shopper, no login, buying a product for one stated use case.

**Happy path:**
1. The user enters a request and budget on the search page.
2. The backend parses the constraints, searches the sample catalogue (and the live source if configured), and groups likely duplicate listings.
3. Results show a value score with a breakdown, source labels, and timestamps.
4. The user compares two or three products and opens review insights with the sample size shown.
5. The user asks a buying question in the assistant panel and gets a cited answer.
6. The user requests a basket. The app returns selected items, total, remaining budget, and trade-offs.

## 3. Functional requirements

| ID | Requirement |
|---|---|
| FR-1 | Search products by free-text query, optional category and optional budget (INR). Results show source label and retrieval time. |
| FR-2 | Load a curated sample catalogue (`data/products.csv`) through a `ProductSourceAdapter`. Sample rows are labelled "Sample data" everywhere they appear. |
| FR-3 | One optional live product source behind an adapter, with timeouts. If it fails, search still returns sample results and shows a warning. |
| FR-4 | Group listings into one canonical product only when brand and model identifiers agree and similarity is above a configurable threshold. Uncertain pairs are flagged for review, never auto-merged. |
| FR-5 | Compare 2–3 products side by side: specifications, price, and score breakdown. |
| FR-6 | Compute a 0–100 value score from specification fit (40%), review sentiment (30%), price competitiveness (20%), and data completeness (10%). Return each factor, its weight, a short explanation, and missing-data warnings. |
| FR-7 | Show review themes (battery, comfort, sound, build quality, connectivity) with positive/negative/neutral proportions and the number of reviews analysed. |
| FR-8 | Assistant answers buying and specification questions from a small knowledge base (buying guides, spec glossary, FAQs) via RAG on pgvector. Every knowledge-base claim carries a citation to its source document. |
| FR-9 | When retrieved evidence is insufficient, the assistant says so instead of guessing. |
| FR-10 | Basket optimiser: given a budget and one product requirement with priorities, pick the best eligible item within budget using a greedy heuristic. Return items, total, remaining budget, and trade-offs. If nothing fits, name the blocking constraint and suggest a cheaper option. |
| FR-11 | Expose four read-only MCP tools: `search_products`, `get_product_details`, `compare_products`, `optimise_basket`. The assistant calls these for catalogue facts; it does not compute scores or prices itself. |
| FR-12 | Ingest knowledge-base documents through `POST /api/admin/ingest` (or a CLI command). |

## 4. Out of scope (Later)

- Payments, checkout, orders, inventory.
- Scraping retailer websites; more than one live source.
- Live price alerts or real-time price guarantees.
- Fake-review or review-authenticity detection.
- Custom model training; multi-agent orchestration.
- User accounts, roles, SSO, multi-tenancy, admin UI.
- Persistent chat history (the assistant keeps a bounded in-session window only).
- Production deployment, scale, or caching infrastructure beyond simple response caching.

## 5. Non-functional requirements and decisions

- **Stack:** Java 21, Spring Boot and Spring AI (versions pinned together in `pom.xml` from official compatibility docs on Day 1), Maven; React + TypeScript (strict) + Vite; PostgreSQL with pgvector via Docker Compose; SSE for streamed assistant replies; JUnit 5 + Mockito; Vitest + React Testing Library.
- **Auth:** none. The app is single-user and local.
- **Data storage:** PostgreSQL for products, listings, reviews. pgvector for RAG chunks. Separate tables.
- **Data provenance:** every product carries `source`, `sourceProductId`, and `retrievedAt`. Sample data is never presented as live pricing.
- **Money:** `BigDecimal`, currency stored with every price.
- **Model failure:** show a clear message ("assistant unavailable, try again"), keep the user's text in the input box, and let the rest of the page work.
- **Other provider failures:** a failing product source returns a warning, not a crash.
- **LLM boundary:** the LLM interprets requests, calls tools, and explains results. It never sets prices, scores, or basket totals. The model sits behind one `LLMClient`-style interface so the provider can be swapped in one file.
- **Cost cap:** max tokens per call, a per-session request limit, and a bounded conversation window.
- **Secrets:** read from `.env` only; `.env` is git-ignored; no keys in logs or the client.
- **Personal data:** none collected. The app stores no user information. Logs contain no request text beyond what is needed for debugging.
- **Retention:** local only; data is deleted by resetting the Docker volume.
- **Test suite:** runs offline. No test calls a real model or live provider.
- **Disclaimer:** the UI notes that text is model-generated and that prices come from the listed source and time.

## 6. Acceptance walkthrough (three-minute demo)

Scenario: *"I need headphones under ₹5,000 for travel. Battery life and comfort are important."*

1. **0:00–0:25** Search. Results show sample and live labels with timestamps. Show one live-source failure is tolerated (turn off the source to demonstrate).
2. **0:25–0:45** Duplicate detection: a known duplicate pair is grouped; two different models stay separate.
3. **0:45–1:10** Compare two products. Open the value-score breakdown and explain the factors.
4. **1:10–1:25** Review insights: themes, proportions, and sample size.
5. **1:25–1:50** Assistant answers "what does ANC mean for travel?" with a citation to a buying guide. Ask an unsupported question and show the honest "not covered" response.
6. **1:50–2:20** Assistant calls `search_products` via MCP; the tool activity indicator shows the call.
7. **2:20–2:50** Basket for ₹5,000 with battery and comfort preferences. Total is under budget; trade-offs shown.
8. **2:50–3:00** Show the README setup section and the test run.

## 7. Definition of done

- [x] Fresh clone configures from README with `.env.example`.
- [x] Backend and frontend start; backend connects to PostgreSQL with pgvector.
- [x] Search combines live (Serper) and sample results, prioritizing live server results when available, and caches `live-*` products for details and comparison.
- [x] Duplicate matching has tests, including a "similar title, different model" case that stays separate.
- [x] Comparison and score breakdown work; score is deterministic and unit-tested.
- [x] Review insights show sample size.
- [x] RAG answers cite sources; at least 10 evaluation questions pass.
- [x] Live MCP tool calling verified with Google AI Studio (`gemini-3.1-flash-lite`).
- [x] Basket total never exceeds the budget (tested).
- [x] No secrets in Git (`.env` is git-ignored).
- [x] README covers setup, run, tests, MCP tool list, API summary, and limitations.

## 8. Open decisions

| # | Decision | Status / Resolution |
|---|---|---|
| D1 | LLM provider | **Resolved:** Google AI Studio (`gemini-3.1-flash-lite` via OpenAI-compatible endpoint) configured in `.env`. |
| D2 | Live product source | **Resolved:** Serper Google Shopping API (`LIVE_SOURCE_PROVIDER=serper`) enabled in `.env` for local capstone use; falls back to sample catalogue if unavailable. |
| D3 | Spring Boot / Spring AI versions | **Resolved:** Spring Boot 4.1.4 + Spring AI 2.0 in `backend/pom.xml`. |
| D4 | Knowledge-base content | **Resolved:** Original buying guides, glossary, and FAQs in `data/knowledge/`. |
| D5 | Hook extra (from idea card) | **Resolved:** Debounced live search, `LiveProductCache` for live details/compare, and starter prompt chips in the assistant. |

## 9. Build order

Follow the seven-day plan in the ShopIQ guide. Cut in this order if time runs short: live source → MCP beyond two tools → review-theme detail → basket trade-off text. Do not cut: matching tests, deterministic score, cited RAG, budget enforcement.
