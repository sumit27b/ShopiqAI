# ShopIQ AI

A shopping assistant for any product category. Search a catalogue within a budget, see a transparent value score,
compare up to three products, build a basket that fits a budget, and ask a buying assistant questions. The assistant
answers from a knowledge base and cites its sources.

The catalogue is sample data. Every price is labelled `Sample data` with a timestamp. Live store prices are off by default.

## What it does

- **Search**: a free-text request with an optional INR budget. Results are ranked by a value score with its
  weights shown: specification fit 40, review sentiment 30, price 20, data completeness 10.
- **Product detail**: specifications, listings, the score breakdown and review themes.
- **Compare**: two or three products side by side.
- **Basket**: the best single product within a budget, with optional requirements. The total never exceeds the budget.
- **Categories are data**: each category is defined in `data/categories.json`. Headphones is the sample category. A new category needs no code change.
- **Buying assistant**: streams its answer and cites the knowledge-base passages it uses. If the guides do not cover a
  question, it says so rather than guessing. It works offline, with no API key.
- **MCP tools**: four read-only tools at `/mcp` for AI clients: `search_products`, `get_product_details`,
  `compare_products`, `optimise_basket`.

## Stack

| Part | Technology |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1, Spring AI 2.0, Spring MVC (SSE), Spring Data JPA, Flyway |
| Database | PostgreSQL 17 with pgvector (Docker Compose) |
| Frontend | React 19, TypeScript (strict), Vite 7, Tailwind CSS 4, React Router 7 |
| Tests | JUnit 5, Mockito, AssertJ (backend); Vitest, Testing Library (frontend) |

## Repository layout

```
backend/              Spring Boot API, MCP server, ingestion and tests   -> backend/README.md
frontend/             React web app and tests                             -> frontend/README.md
data/                 sample products, reviews and knowledge-base guides
specs/                Spec Kit feature specification, plan, tasks, contracts
docker-compose.yml    PostgreSQL 17 with pgvector
prd.md                product requirements
```

## Prerequisites

- Java 21 (JDK) and Maven 3.9 or later
- Node.js 20.19 or later, with npm
- Docker with Compose, for PostgreSQL

## Start the application

The commands below are for a Unix-like shell (bash or zsh).

**1. Create the local configuration.**

```bash
cp .env.example .env
```

Edit `.env` and set `DB_PASSWORD`. If port 5432 is already in use on your machine, set `DB_PORT` to a free port such as
`5433`. `.env` is git-ignored. Never commit it.

**2. Start the database.**

```bash
docker compose up -d db
docker compose ps        # wait until the db service shows "healthy"
```

**3. Start the backend** (terminal 1).

```bash
cd backend
set -a && source ../.env && set +a   # the backend does not read .env itself
mvn spring-boot:run
```

The backend applies the database migrations, loads the sample catalogue and ingests the knowledge base at startup. It
listens on port 8080. If that port is taken, set `PORT=8081` before the command. Check it with
`curl http://localhost:8080/actuator/health`, which should report `"status":"UP"`.

**4. Start the frontend** (terminal 2).

```bash
cd frontend
npm install
VITE_BACKEND_URL=http://localhost:8080 npm run dev
```

Open <http://localhost:5173>. Set `VITE_BACKEND_URL` to the port the backend is on.

## Live search and AI assistant

- **Live search**: When `LIVE_SOURCE_ENABLED=true` and `LIVE_SOURCE_PROVIDER=serper`, the main search queries the Serper Google Shopping API, extracts key headphone attributes (`anc`, `wireless`, `foldable`, `battery_hours`) from product titles, prioritizes live results ahead of sample catalogue items, and caches `live-*` items in memory (`LiveProductCache`) so product details and comparisons work for live listings. In the UI, typing 2+ characters triggers a 500 ms debounced live search.
- **AI assistant**: Configured via `AI_CHAT_PROVIDER=openai` and `OPENAI_BASE_URL=https://generativelanguage.googleapis.com/v1beta/openai` with `AI_CHAT_MODEL=gemini-3.1-flash-lite` (Google AI Studio). Verified with live tool calling (`search_products`, `get_product_details`, `compare_products`, `optimise_basket`), `1200` max output tokens, auto-scrolling chat, and starter prompt chips. With `AI_CHAT_PROVIDER=none`, the assistant falls back to offline mode using matching knowledge-base excerpts.

## Tests

```bash
cd backend && mvn test        # unit, slice and retrieval-evaluation tests
cd frontend && npm test       # component, page and lib tests
cd frontend && npm run build  # strict type-check, then production build
```

The tests do not need a database, a network connection or a model key. They have been run with the network disabled.

## Documentation

- [backend/README.md](backend/README.md): configuration, API and MCP summary, backend structure, limitations
- [frontend/README.md](frontend/README.md): scripts, structure, environment variables, limitations
- [prd.md](prd.md): product requirements
- [specs/001-product-shopping-assistant/](specs/001-product-shopping-assistant/): specification, plan, tasks, contracts
  and the quickstart verification log

## Known limitations

- Serper live results are intended for local/capstone use only; if `LIVE_SOURCE_ENABLED=false` or the live source fails, search falls back to the sample catalogue with a warning.
- `POST /api/admin/ingest` is meant for local use. The code does not restrict it, so keep the backend port private.
- A search that names a brand not in the catalogue ignores that word. It does not return "no results match that brand".
