# ShopIQ AI: frontend

React 19 and TypeScript web app for ShopIQ AI, a product shopping assistant for any category. It has search, product
detail, comparison, a budget basket and an assistant panel. It talks to the backend over HTTP and server-sent events.

The UI is built from the categories the backend describes. Nothing in the components or pages names a product type or
its attributes, so a new category appears without a frontend change. Headphones is the sample category.

For the whole-product view, start at the [root README](../README.md). The category model is in
[the contract](../specs/001-product-shopping-assistant/contracts/category-model.md).

## Prerequisites

- Node.js 20.19 or later, with npm
- The backend running (see [backend/README.md](../backend/README.md))

## Start the development server

```bash
cd frontend
npm install
VITE_BACKEND_URL=http://localhost:8080 npm run dev
```

Open <http://localhost:5173>.

In development, Vite proxies `/api` requests to the backend, so the browser talks only to the Vite server and no CORS
setup is needed.

## Environment variables

Anything prefixed `VITE_` is shipped to the browser, so do not put secrets here.

| Variable | Default | Read by | Purpose |
| --- | --- | --- | --- |
| `VITE_BACKEND_URL` | `http://localhost:8080` | `vite.config.ts`, from the shell environment | Dev-server proxy target for `/api`. Set it in the shell. Values in `.env` files are not read for the proxy. |
| `VITE_API_BASE_URL` | empty | The app, through `import.meta.env` (shell or `frontend/.env*`) | Optional. If set, the app calls this origin directly instead of the proxy. The backend must then allow the app's origin in CORS. |

## Product categories

At startup the app loads `GET /api/categories` once. Every product-facing control is built from that list:

| Where | What the category drives |
| --- | --- |
| Search | A category selector, shown only when there is more than one category. The first category is selected by default. A search from the form sends the selected category and keeps it in the URL. An unknown category in the URL is ignored. |
| Basket | The same category selector. The priority checkboxes come from the category's priorities and start ticked with its defaults. The requirement fields come from its attributes (see below). |
| Assistant | An optional "Category for questions" selector, shown with more than one category. "Any category" sends no category. |
| Search result cards | The first four attributes that have a value, as key specifications. |
| Product page | The specifications table: one row per attribute, in the category's order. |
| Comparison | The specification rows, in the same way. Products from different categories can be compared in one table. |

### How values are shown

| Attribute kind | Shown as |
| --- | --- |
| `FLAG` | Yes or No |
| `NUMBER` | The value followed by its unit, such as `40 h`. Without a unit, the bare number. |
| `TEXT` | The text as it is |
| No value | Not provided |

### Basket requirements

- A `FLAG` attribute gets a checkbox labelled "<label> (must have)". A ticked flag excludes products that do not confirm
  the feature.
- A `NUMBER` attribute gets a field labelled "<label>, minimum (<unit>)". It must be a number above zero. The backend
  treats it as a minimum, even for attributes where a lower value is better, such as weight. The label says "minimum"
  for those too.
- A `TEXT` attribute is never a requirement and gets no input.

### Adding a category

No frontend change is needed. Add the category to the backend's category data (`data/categories.json`, as the contract
describes) and provide its products. Then reload the page, because the category list loads when the app starts. The
category appears in the selectors, the priority checkboxes, the requirement fields and the specification tables.

## Scripts

| Command | What it does |
| --- | --- |
| `npm run dev` | Starts the Vite dev server on port 5173 |
| `npm run build` | Strict TypeScript check, then the production build into `dist/` |
| `npm run preview` | Serves the production build locally |
| `npm run typecheck` | TypeScript check only, with no output files |
| `npm run lint` | Same as `typecheck`. The project uses the TypeScript compiler as its linter. |
| `npm test` | Runs the Vitest suite once |
| `npm run test:watch` | Runs Vitest in watch mode |

The TypeScript configuration is strict. It enables `noUncheckedIndexedAccess`, `noUnusedLocals`,
`noUnusedParameters` and `verbatimModuleSyntax`.

## Structure

```
src/
  api/          HTTP client, typed API functions (the category list is requested once), SSE reader, response types
  components/
    ui/         Reusable primitives: Button, Card, Badge, Alert, TextField, SelectField, ProgressBar, Spinner, EmptyState, ...
    layout/     AppShell (header, navigation, compare badge, assistant side panel) and CategoriesLoader
    search/     Search form, interpreted-query summary, source status, review-flag notice
    product/    Product card, score breakdown, review insights, comparison table, listings
    basket/     Basket form (category-driven fields) and result view
    assistant/  Assistant panel, message bubbles, citations, tool activity
  hooks/        Categories (context and useCategories), compare selection (context, up to three products), async-state hook
  lib/          Category lookups and requirement rules, attribute formatting and specification rows,
                formatting (INR, dates), session id, assistant state reducer
  pages/        Search, product, compare, basket and not-found pages
  test/         Test setup and shared fixtures (the sample category and a second test-only category)
```

Pages only compose components. Components that call the API receive data through props or a hook, so the `ui/`
primitives and feature components stay reusable and easy to test.

`CategoriesLoader` wraps the routes in `App.tsx`. Pages and forms read the category list from context, so none of them
renders against a guessed catalogue.

## Routes

| Path | Page |
| --- | --- |
| `/` | Search (URL-driven: `?q=`, `&budget=` and `&category=`, so a shared link reproduces the same results) |
| `/products/:id` | Product detail with score breakdown and review themes |
| `/compare` | Side-by-side comparison of the selected products |
| `/basket` | Budget basket |
| `*` | Not found |

## Tests

```bash
cd frontend
npm test
```

Tests use Vitest with jsdom and Testing Library. They mock the API module, so they need no backend and no network.
The test fixtures include a second category, "Speakers", which has no attributes in common with the sample. The tests
cover:

- the SSE reader and the assistant state reducer
- the API layer: the category list is requested once and retried after a failure; search sends the category
- attribute formatting (Yes or No, units, Not provided) and specification rows, including mixed categories
- the search form, including the category selector shown only with several categories
- the basket form, including requirement fields generated for a FLAG and a NUMBER, and the category switch
- the product card, the assistant panel (including the optional category), the search page and the compare page

## Limitations

- Prices are labelled with their source (`Sample data` or `Live: ...`). Live prices appear when the backend's live source is enabled; the search input debounces (500 ms) for live queries of 2+ characters.
- The app waits for the category list before it renders any page. If the backend is unreachable, the page shows an error
  until the backend is up and the page is reloaded.
- The search form always sends its selected category, which starts as the first category. With several categories, the
  backend's detection of a category from the request text therefore does not apply to searches from the UI. The
  selector has no "any category" option yet.
- The comparison does not send a budget, so it never filters by price.
- The assistant panel shows whatever the backend streams. Offline mode returns knowledge-base excerpts, not a generated
  answer.
