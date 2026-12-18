# Feature Specification: Product Shopping Assistant (ShopIQ AI)

**Feature Branch**: none. Spec directory only: `001-product-shopping-assistant`
**Created**: 2026-12-17
**Status**: Draft
**Source**: `prd.md` (the PRD is the source of truth; this spec restates it as testable behaviour and covers what is already built)
**Input**: User description: "Product shopping assistant for any category, with headphones as the sample category: sample catalogue, value scoring, duplicate handling, comparison, review insights, a cited buying assistant, a budget basket, read-only tool access, and knowledge-base ingestion."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Find products that fit a budget and need (Priority: P1)

A shopper describes what they need in plain language and gives a budget in rupees, for example "headphones under ₹5,000 for travel, long battery life and comfort" (headphones is the sample category). The app works out the budget and preferences, shows only products with a listing within budget, and ranks them by a value score. Every price shows where it came from and when it was retrieved. Sample-catalogue prices are always labelled as sample data.

**Why this priority**: This is the core job. Without a ranked, sourced shortlist there is no product to offer.

**Independent Test**: Submit the demo request with a budget and confirm that every result has a listing within budget, is ordered by value score, and shows its source label and retrieval time.

**Acceptance Scenarios**:

1. **Given** the catalogue has products priced above and below ₹5,000, **When** the shopper searches "headphones under ₹5,000", **Then** only products with a listing at or under ₹5,000 are shown, ordered from highest to lowest value score.
2. **Given** a result is shown, **When** the shopper reads its price, **Then** the source label and the retrieval time appear next to it.
3. **Given** the shopper states a budget in the text and leaves the budget field empty, **When** the search runs, **Then** that budget is applied and the app shows back how it understood the request.
4. **Given** the optional live source is configured but unreachable, **When** the search runs, **Then** sample results still appear and a visible warning names the unavailable source.
5. **Given** no product matches the request, **When** the search runs, **Then** the shopper sees a no-match message that suggests a higher budget or fewer requirements.

---

### User Story 2 - Build a basket that never overspends (Priority: P1)

A shopper sets a budget and says what matters most (battery life, comfort, noise cancelling, travel, wireless). The app picks one eligible product within budget and shows the total, the amount left over, and the trade-offs. If nothing fits, it names the constraint that blocks the choice and suggests what to change.

**Why this priority**: The budget is the shopper's hard limit. A basket that overspends breaks the core promise of the product.

**Independent Test**: Request baskets across a range of budgets and preference sets. Confirm that the total never exceeds the budget and that every no-match result names a blocking constraint and a suggestion.

**Acceptance Scenarios**:

1. **Given** a budget of ₹5,000 with battery and comfort preferences, **When** the basket is built, **Then** one item is returned, the total is at or under ₹5,000, the remaining amount equals the budget minus the total, and trade-offs are listed.
2. **Given** a budget of ₹1,000 and no product at that price, **When** the basket is built, **Then** no item is returned, the budget is named as the blocking constraint, and a suggestion is given.
3. **Given** the shopper requires noise cancelling and no eligible product confirms it, **When** the basket is built, **Then** the response names the noise-cancelling requirement as the blocking constraint.
4. **Given** the shopper sets a minimum battery life, **When** an item's battery life is unknown or below the minimum, **Then** that item is excluded.
5. **Given** the chosen item's data comes from sample data or has unverified requirements, **When** the basket is shown, **Then** the trade-offs say so.

---

### User Story 3 - Compare two or three products side by side (Priority: P2)

A shopper selects two or three products and sees their specifications, best prices with sources, and score breakdowns in one view. For each product, every score factor shows its weight, a short explanation, and any missing-data warning.

**Why this priority**: Comparison is how a shopper moves from a list to a decision, and it is the main way the score is explained.

**Independent Test**: Select three products and confirm that the comparison shows every specification row, every price with its source, and every score factor with its weight.

**Acceptance Scenarios**:

1. **Given** two products are selected, **When** the comparison opens, **Then** specifications, the best price with its source, and each score factor with its weight are shown side by side.
2. **Given** three products are selected, **When** the shopper tries to add a fourth, **Then** the selection stays at three and the shopper is told the limit.
3. **Given** a product has no value for a specification, **When** the comparison is shown, **Then** that cell reads "Not listed" rather than being blank, and the score carries a warning about the gap.
4. **Given** a product's score breakdown, **When** the shopper reads the factor weights, **Then** they total 100%.

---

### User Story 4 - See review themes and how many reviews they rest on (Priority: P2)

A shopper opens a product's review insights and sees themes (battery, comfort, sound, build quality, connectivity) with the share of positive, neutral, and negative mentions. The number of reviews analysed is always shown next to the themes.

**Why this priority**: Review sentiment is 30% of the value score, and a percentage from three reviews means something very different from one from three hundred.

**Independent Test**: Open insights for a product with known reviews and confirm the theme shares and the review count match the sample data.

**Acceptance Scenarios**:

1. **Given** a product has reviews that mention a theme, **When** the insights open, **Then** the theme shows positive, neutral, and negative shares that total 100% and "Based on N reviews" is displayed.
2. **Given** a product has no reviews, **When** the insights open, **Then** the panel says no reviews are available, and its score states that sentiment is unknown rather than treating it silently as neutral.

---

### User Story 5 - Group true duplicates and keep different models apart (Priority: P2)

Listings for the same product from different sellers, often under slightly different titles, are shown as one product with its best price. Listings with similar titles but different models stay separate. Pairs the app is unsure about are flagged for the shopper to see, and are not merged automatically.

**Why this priority**: Wrong merges hide real choices and mislead price comparisons. Missed merges clutter the results.

**Independent Test**: Run the duplicate evaluation set and confirm that true duplicates merge, "similar title, different model" pairs stay separate, and uncertain pairs are flagged.

**Acceptance Scenarios**:

1. **Given** two listings for the same brand and model with similar titles, **When** the search runs, **Then** they appear as one product that shows both listings and the lower price.
2. **Given** two listings with similar titles but different model names, **When** the search runs, **Then** they appear as two separate products.
3. **Given** two listings with the same brand and close model codes but low title similarity, **When** the search runs, **Then** the pair is flagged for review and is not merged.

---

### User Story 6 - Ask buying questions and get answers with citations (Priority: P2)

A shopper asks a buying or specification question in the assistant panel. The answer is drawn from the knowledge base (buying guides, a spec glossary, FAQs) and each claim cites the document it came from. When the knowledge base does not cover the question, the assistant says so. For catalogue facts, the assistant looks them up through the tool interface rather than working them out itself.

**Why this priority**: This is the explanation layer that turns numbers into advice, and the citations are what make it trustworthy.

**Independent Test**: Ask one supported and one unsupported question and confirm the supported answer cites a document and the unsupported answer says the knowledge base does not cover it.

**Acceptance Scenarios**:

1. **Given** the knowledge base covers active noise cancelling, **When** the shopper asks "What does ANC mean for travel?", **Then** the answer cites the buying guide it came from.
2. **Given** the question is outside the knowledge base (for example, about laptops), **When** the assistant answers, **Then** it says the knowledge base does not cover the question and states no unsupported facts.
3. **Given** the assistant looks up catalogue facts, **When** the lookup happens, **Then** the shopper sees an activity indicator naming the lookup.
4. **Given** no language model is configured, **When** the shopper asks a question, **Then** the assistant answers only from matching knowledge-base excerpts, each with its citation, and says it is in offline mode.
5. **Given** the language model fails during an answer, **When** the failure happens, **Then** the panel shows "Assistant unavailable, try again.", keeps the shopper's text in the input box, and the rest of the page still works.
6. **Given** the shopper has reached the session request limit, **When** they send another message, **Then** they are told the limit has been reached and no model call is made.

---

### User Story 7 - Let an AI client use the catalogue through read-only tools (Priority: P3)

An AI client connected to the app can call four read-only tools: search products, get product details, compare products, and build a basket. The results match what the web interface shows for the same input.

**Why this priority**: It demonstrates the product's data and logic as reusable tools. The core shopping experience does not depend on it.

**Independent Test**: Call each of the four tools with the same inputs the web interface uses and confirm the results match.

**Acceptance Scenarios**:

1. **Given** the search tool is called with a request and budget, **When** it returns, **Then** the results match the web search for the same input.
2. **Given** any of the four tools is called, **When** it finishes, **Then** no catalogue, basket, or external state has changed.
3. **Given** a tool is called with an unknown preference, **When** it returns, **Then** the client receives a clear error naming the unknown preference.

---

### User Story 8 - Load knowledge-base documents (Priority: P3)

The app operator triggers ingestion of the knowledge-base documents from the local machine. The result reports how many documents and passages were loaded. Running it again replaces the earlier content rather than duplicating it.

**Why this priority**: Operators need this to update the guidance. It is not part of the shopper's flow.

**Independent Test**: Trigger ingestion twice and confirm both runs report the same counts and that citations do not duplicate.

**Acceptance Scenarios**:

1. **Given** the knowledge-base documents are present, **When** ingestion is triggered, **Then** the result reports the number of documents and passages loaded.
2. **Given** ingestion has already run, **When** it runs again, **Then** the counts are unchanged and no passage is duplicated in answers.
3. **Given** the operator reads the documentation, **When** they look for the access restriction, **Then** it states that the trigger is for use on the local machine only.

---

### Edge Cases

- A budget is zero, negative, or not a number: the search and basket are not run, and the shopper is asked for a valid amount.
- The budget is lower than the cheapest listing: the search shows no results and suggests a higher budget.
- A request names a brand the catalogue does not carry: the brand word is ignored and the search returns the other matches. If nothing matches, the app shows a general no-results message.
- The live source returns partial or malformed data: the malformed items are ignored, valid items are kept, and a warning is shown.
- Two products share a model name but are from different brands: they are never merged.
- A product is missing specifications (for example, weight or foldability): its completeness factor is lower and the score carries a missing-data warning.
- The shopper's message exceeds the length limit: the message is rejected with a clear limit message.
- The shopper sends a message with no text: nothing is sent.
- The assistant reply is cut off or the stream drops mid-answer: the partial answer is kept, the message is marked as failed, and the shopper can retry.
- The browser has no stored session: a new session is started and the request limit applies to the new session.
- Noise cancelling is required but the catalogue says it is "unknown" for every product: no product is eligible and the blocking constraint is named.

## Requirements *(mandatory)*

### Functional Requirements

**Search and sources**

- **FR-001**: System MUST let a shopper search with a free-text request and an optional budget in Indian rupees. Each result MUST show its source label and retrieval time. (PRD FR-1)
- **FR-002**: System MUST use the budget written in the request text when the budget field is empty, and MUST show the shopper how the request was understood (budget, preferences, brand). (PRD FR-1)
- **FR-003**: System MUST load a curated sample catalogue of product listings. The sample category is headphones. Every sample listing MUST be labelled "Sample data" wherever it appears. (PRD FR-2)
- **FR-004**: System MUST support one optional live product source, off by default. A live source failure or timeout MUST produce a visible warning, and the search MUST still return the remaining results. (PRD FR-3)
- **FR-005**: System MUST group listings into one product only when the brand and model identify the same product and title similarity is at or above a configurable threshold. (PRD FR-4)
- **FR-006**: System MUST flag uncertain listing pairs for review, show the flag to the shopper, and MUST NOT merge them automatically. (PRD FR-4)

**Comparison and scoring**

- **FR-007**: System MUST let a shopper compare two or three products side by side, showing specifications, best price with source, and score breakdown. (PRD FR-5)
- **FR-008**: System MUST limit a comparison to at most three products. (PRD FR-5)
- **FR-009**: System MUST compute a value score from 0 to 100 as a weighted sum of four factors: specification fit (40%), review sentiment (30%), price competitiveness (20%), and data completeness (10%). (PRD FR-6)
- **FR-010**: System MUST return the same value score for the same inputs every time, with no randomness and no model involvement. (PRD FR-6)
- **FR-011**: System MUST show, for each score, every factor with its weight, a one-sentence explanation, and a warning for each missing data item that limits the score. (PRD FR-6)
- **FR-012**: System MUST show review themes (battery, comfort, sound, build quality, connectivity) with the share of positive, neutral, and negative mentions, and MUST show the number of reviews analysed alongside them. (PRD FR-7)

**Buying assistant**

- **FR-013**: System MUST answer buying and specification questions from the knowledge base (buying guides, spec glossary, FAQs), and every knowledge-base claim in an answer MUST cite its source document. (PRD FR-8)
- **FR-014**: System MUST say when the knowledge base does not cover a question, and MUST NOT state unsupported facts. (PRD FR-9)
- **FR-015**: Assistant MUST obtain catalogue facts (products, prices, scores, basket totals) through the tool interface, and MUST NOT calculate or change prices, scores, or basket totals itself. (PRD FR-11, Section 5)
- **FR-016**: System MUST show the shopper when a catalogue lookup is in progress and when it has finished. (PRD Section 6)
- **FR-017**: System MUST run the assistant in offline mode, answering only from matching knowledge-base excerpts with citations, when no language model is configured. (PRD Section 5)
- **FR-018**: When the language model fails, System MUST show "Assistant unavailable, try again.", keep the shopper's text in the input box, and keep the rest of the page working. (PRD Section 5)
- **FR-019**: System MUST limit the assistant's reply length, the number of assistant requests per session, and the number of earlier messages it uses as context. (PRD Section 5)
- **FR-020**: System MUST NOT store a persistent chat history. The assistant keeps only a bounded in-session window. (PRD Section 4)

**Basket**

- **FR-021**: System MUST build a basket of one eligible product within the shopper's budget, choosing by a documented greedy rule, and MUST return the item, the total, the remaining amount, and the trade-offs. (PRD FR-10)
- **FR-022**: System MUST ensure the basket total is at or below the budget in every result. (PRD FR-10, Section 7)
- **FR-023**: System MUST exclude items that do not confirm noise cancelling when the shopper requires it, and items whose battery life is unknown or below the minimum when a minimum is set. (PRD FR-10)
- **FR-024**: When no item fits, System MUST name the blocking constraint (budget, noise cancelling, or battery minimum) and MUST give a suggestion. (PRD FR-10)
- **FR-025**: Trade-offs MUST disclose weak score factors, unverified requirements, and any unspent remainder. (PRD FR-10)

**Tool interface**

- **FR-026**: System MUST expose four read-only tools: search products, get product details, compare products, and build a basket. (PRD FR-11)
- **FR-027**: Tools MUST NOT change catalogue data, basket state, or any external service. (PRD FR-11, Section 5)

**Knowledge base and operations**

- **FR-028**: System MUST let an operator trigger knowledge-base ingestion, and MUST report the number of documents and passages loaded. Repeated ingestion MUST replace earlier content rather than duplicate it. (PRD FR-12)
- **FR-029**: The ingestion trigger MUST be documented as intended for use on the local machine only. (PRD FR-12, Section 5)

**Privacy, secrets, and data**

- **FR-030**: System MUST NOT require an account, login, or any personal information. (PRD Section 5)
- **FR-031**: System MUST read secrets only from local configuration that is excluded from version control. Secrets MUST NOT appear in logs, in responses, or in the shopper's interface. (PRD Section 5)
- **FR-032**: Every price MUST show its currency, source, and retrieval time. Sample data MUST NOT be presented as live pricing. (PRD Section 5)
- **FR-033**: The interface MUST state that assistant text is model-generated and that prices come from the listed source at the time shown. (PRD Section 5)
- **FR-034**: All local data MUST be removable by resetting the local database. (PRD Section 5)

**Setup and verification**

- **FR-035**: A fresh copy of the project MUST be configurable and runnable by following the README and the example configuration file alone. (PRD Section 7)
- **FR-036**: The automated test suite MUST run without network access and without a language model or live source. (PRD Section 5)
- **FR-037**: The README MUST cover setup, running, tests, the tool list, a summary of the interface, and known limitations. (PRD Section 7)

### Key Entities *(include if feature involves data)*

- **Product**: One product model in a category, identified by brand and model. It groups one or more listings and has a value score, specifications, and review insights.
- **Listing**: One seller's offer for a product. It carries a price, currency, source label, source product identifier, and retrieval time.
- **Specifications**: The product's attributes (type, wireless, noise cancelling, battery life, weight, foldability, Bluetooth version). Each may be unknown.
- **Review**: A customer rating (1 to 5) with text. Reviews are grouped into themes for insights.
- **Value Score**: A 0 to 100 total, with four factors, each carrying a weight, a score, an explanation, and warnings.
- **Review Flag**: A pair of listings the app is unsure about, with the reason, shown to the shopper.
- **Search Request**: The shopper's text, the budget, and the preferences and brand the app understood from them.
- **Basket Request and Basket Result**: The budget, preferences, and requirements, and the chosen item, total, remaining amount, trade-offs, or the blocking constraint and suggestion.
- **Knowledge Document and Passage**: A guidance document (buying guide, glossary, FAQ) and the passages it is split into for retrieval.
- **Citation**: A numbered reference from an answer to the document and section it came from.
- **Assistant Session**: A browser-scoped conversation with a bounded message window and a request limit. It is not stored after the session ends.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: For the demo request, a shopper sees a ranked list with sources and times in under 3 seconds for 95% of searches on the sample catalogue.
- **SC-002**: 100% of search results show a source label and a retrieval time, and 100% of sample results are labelled as sample data.
- **SC-003**: The same inputs produce the same value score in 100% of repeated runs.
- **SC-004**: 100% of basket results across the tested budget range have a total at or below the budget, and 100% of no-match results name a blocking constraint and give a suggestion.
- **SC-005**: At least 10 of 13 supported buying questions in the evaluation set return an answer with a citation to the correct document, and 100% of the 3 unsupported questions are answered with "not covered" and no invented facts.
- **SC-006**: 100% of pairs in the duplicate evaluation set are handled correctly: true duplicates are grouped, "similar title, different model" pairs stay separate, and uncertain pairs are flagged and not merged.
- **SC-007**: When the live source is made unavailable, 100% of searches still return the sample results together with a visible warning.
- **SC-008**: A first-time shopper can complete the three-minute demo (search, compare, ask the assistant, build a basket) without assistance.
- **SC-009**: A fresh copy of the project reaches a running state from the README in under 15 minutes, without contacting the project's maintainer.
- **SC-010**: The automated test suite passes with no network connection and no language model configured.

## Assumptions

- The product is category-agnostic. Categories are data (`data/categories.json`), and headphones is the sample category. Adding a category needs no code change (see Amendment 1).
- The shopper is a single local user. No login, roles, or multi-tenant use (PRD Section 5).
- The sample catalogue provides baseline products, while the live source (`serper`) is prioritized at the top of search results when enabled and returning listings; if unavailable, search falls back to the sample catalogue with a warning (PRD decision D2).
- No live price guarantee or price alert is offered. Prices are the listed value at the time shown (PRD Section 4).
- The assistant works without a language model in offline mode. When a model is configured, it is chosen through configuration and must not be hard-wired into the product (PRD decision D1, Section 5).
- Knowledge-base content is written for this product, or reused only where its licence permits reproduction (PRD decision D4).
- Score weights and the greedy basket rule are fixed business rules for this release. Changing them is a product decision and must be documented (PRD FR-6, FR-10).
- Review authenticity is not checked. Reviews are taken as given, and the sample size is shown so the shopper can judge them (PRD Section 4).
- Local data retention is manual: the shopper or operator resets the local database to delete it (PRD Section 5).
- Build order if time runs short: live source first, then tools beyond two, then detailed review themes, then basket trade-off wording. Matching tests, the deterministic score, cited answers, and budget enforcement are never cut (PRD Section 9).

## Amendment 1: category-agnostic catalogue (2026-12-17)

**Decision**: the product is no longer headphone-only. Headphones remain the sample category. The full model, API and
data rules are in [contracts/category-model.md](contracts/category-model.md).

- **FR-038**: Categories MUST be defined as data (`data/categories.json`). Adding a category MUST NOT require a code change.
- **FR-039**: Each product MUST belong to one category and carry that category's attributes. Search, value scoring,
  comparison, the basket and the assistant MUST work for any defined category.
- **FR-040**: A shopper MUST be able to name priorities and basket requirements using the category's own keys. An unknown
  key MUST be rejected with the list of valid keys.
- **FR-041**: Knowledge-base guides MUST be organised by category. Retrieval for a given category MUST return that
  category's guides plus the guides marked general, and MUST NOT return another category's guides.
- **FR-042**: The sample catalogue MUST ship with the headphones category, so the demo and the quickstart still run.
- **FR-043**: The UI MUST derive its category, priority, requirement and attribute fields from the category definitions
  and MUST NOT hard-code headphone attribute names.

Success criteria SC-001 to SC-010 are unchanged in target. The quickstart headphone checks (S1 to S10) remain the
regression baseline for the sample category.
