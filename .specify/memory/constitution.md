# ShopIQ AI Constitution

## Core Principles

### I. Deterministic, Explainable Value Scoring
The value score (0 to 100) MUST be computed by fixed rules with no model involvement and MUST be
the same for the same inputs. Its four factors and their weights (spec fit 40, review sentiment 30,
price 20, data completeness 10) MUST appear in the score breakdown shown to the user and in the
README. Every factor MUST be unit-tested. A change to a weight or to a factor definition is a
MINOR amendment of the affected behaviour and MUST update the tests and the documentation in the
same change. Where data is missing, the score MUST say so (a warning) rather than silently assume
a neutral value.

**Why:** users act on the number, so they must be able to see and check why it is what it is.

### II. Honest Data Provenance
Every listing MUST carry its source, source product id, currency, and `retrievedAt` timestamp.
Money MUST be `BigDecimal` with its currency; floating-point money types are not permitted.
Sample catalogue data MUST be labelled as sample data in every API response and in the UI. No code
path MAY label sample data as live pricing. When a product source fails, the response MUST include
a warning naming that source and MUST still return the results from the other sources; a failing
source MUST NOT fail the request.

**Why:** prices are only useful when their origin and age are known.

### III. Grounded Assistant: Cite or Say "Not Covered"
Every factual statement the assistant makes about buying guidance or the catalogue MUST cite a
numbered source from retrieved knowledge-base chunks. When retrieval finds no supporting evidence,
the assistant MUST say that the knowledge base does not cover the question and MUST NOT guess.
The language model MUST NOT calculate or set prices, value scores, or basket totals; it reads them
through tools and explains them. The model MUST sit behind one provider interface (`LlmClient`), so
that changing provider touches one file. Cost controls are mandatory: a maximum output-token limit
per call, a per-session request limit, and a bounded conversation window. When no model is
configured, the assistant MUST run in offline mode, answering only from retrieved excerpts with
citations. When the model fails, the UI MUST show "Assistant unavailable, try again.", keep the
user's text in the input box, and leave the rest of the page working.

**Why:** a buying assistant that invents a spec or a price causes real harm; an honest "not covered"
is the correct answer when the sources do not say.

### IV. Budget-Safe Basket
The basket total MUST never exceed the requested budget. This is an invariant and MUST be tested
across a range of budgets. When no item fits, the response MUST name the blocking constraint
(budget, noise-cancelling requirement, or battery minimum) and MUST give a suggestion; it MUST NOT
return an item that breaks the budget. The selection is a documented greedy heuristic, so every
result MUST disclose its trade-offs: weak factors, unverified requirements, and any unspent
remainder.

**Why:** the budget is the user's hard limit; a basket that overspends fails the core promise.

### V. Secrets, Privacy and Read-Only Integration
Secrets MUST be read only from environment variables, supplied through a `.env` file that is
git-ignored. `.env.example` MUST contain placeholders only. No key, password, or token MAY appear in
Git history, logs, API responses, or the client bundle. MCP tools are read-only: they MUST NOT write
to the catalogue, to basket state, or to any external service. The app is single-user and local,
with no accounts and no personal data collected; logs MUST NOT record request or model text beyond
what debugging strictly requires. Administrative endpoints (knowledge ingestion) are for localhost
use only, and the README MUST say so.

**Why:** the repository is shared and the tools are reachable by AI clients, so the blast radius of
a leak or a write must be zero by design.

### VI. Clean Boundaries and Pinned Stack
The backend is Java 21 with Spring Boot and Spring AI. Their versions MUST be one pinned pair taken
from the official compatibility documentation, recorded in `pom.xml`. Pure domain logic (value
scoring, duplicate matching, basket optimisation, review analysis, query parsing, and chunking) MUST
be plain Java with no Spring, JPA, or HTTP imports, and MUST be testable without a container.
Spring wiring, persistence, and HTTP live in their own packages (`config`, `catalog`, `web`,
`assistant`, `mcp`). The frontend is React with strict TypeScript and Tailwind CSS. Reusable UI
primitives MUST live in `components/ui` and be reused, not restyled per page.

**Why:** pure logic that is free of framework imports can be verified exactly, and a pinned stack
prevents the silent version conflicts the project brief warned about.

## Technology Constraints

- Backend: Java 21, Spring Boot, Spring AI (pinned pair), Maven, JUnit 5, Mockito.
- Frontend: React, TypeScript (strict mode), Vite, Tailwind CSS, Vitest, React Testing Library.
- Data: PostgreSQL with pgvector, run by Docker Compose. Schema changes MUST go through Flyway
  migrations; JPA `ddl-auto` MUST remain `validate`.
- Streaming: assistant replies use Server-Sent Events.
- Authentication: none. The app is single-user and local (see Principle V).
- Tests run offline. No test MAY call a real language model or a live product source.

## Quality Gates and Workflow

- `mvn test` (backend) and `npm test` (frontend) MUST pass before a change is merged.
- A change to scoring, matching, basket selection, grounding, or MCP tools MUST add or update
  unit tests for that behaviour.
- Retrieval evaluation: at least 10 of the 13 answerable evaluation questions MUST cite correct
  evidence, and the 3 unsupported questions MUST return no evidence. Changing the similarity
  threshold, chunking, or embedding dimensions MUST re-run this evaluation, and the result MUST be
  recorded in the change.
- The definition of done in prd.md section 7 is the release checklist. A change that breaks one of
  its items MUST NOT be merged.
- Before every commit, no `.env` file or other ignored secret file MAY be staged.

## Governance

This constitution supersedes other practices where they conflict. The PRD (`prd.md`) defines scope;
the README files in the repository root, `backend/`, and `frontend/` define how to run and use the
project. Where they conflict with this constitution, the constitution wins until it is amended.

**Amendment procedure:** a proposed change MUST be made to this file, with an updated Sync Impact
Report, a version bump, and a stated rationale. The project maintainer approves it. The change MUST
update any affected tests, README sections, and `prd.md` references in the same change.

**Versioning policy** (semantic versioning):
- MAJOR: a principle is removed or its meaning is redefined in a way that breaks existing work.
- MINOR: a principle or section is added, or existing guidance is materially expanded.
- PATCH: wording, typo, or clarification changes that do not alter what is required.

**Compliance review:** every change MUST be checked against the principles above before merge. Any
added complexity beyond the PRD MUST be justified in writing in the change description, and the
reviewer MUST be able to point to the requirement it serves.

**Version**: 1.0.0 | **Ratified**: 2026-12-17 | **Last Amended**: 2026-12-17
