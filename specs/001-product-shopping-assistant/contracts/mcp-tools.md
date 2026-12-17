# Contract: MCP tools

> **Superseded in part by [category-model.md](category-model.md) (amendment 1, 2026-12-17).** Where this file names headphone-only parameters (`preferences`, `requireAnc`, `minBatteryHours`, `specs`), use the category-based names in that contract.

**Server**: name `shopiqai-catalog`, version `0.1.0`
**Transport**: streamable HTTP at `http://localhost:8080/mcp` (`PORT` overrides the port)
**Capabilities**: tools only. No resources, prompts, or write operations.
**Safety**: every tool is read-only (FR-027). The tools call the same services as the web API and return the same data.

## Tools

### search_products

Search the headphone catalogue.

| Parameter | Type | Required | Description |
|---|---|---|---|
| `query` | string | no | Free-text request, e.g. "headphones for travel with long battery" |
| `budgetInr` | decimal | no | Maximum price in INR |

Returns a `SearchResponse` (same shape as `GET /api/search`).

### get_product_details

| Parameter | Type | Required | Description |
|---|---|---|---|
| `productId` | string | yes | Product id as returned by `search_products` |
| `preferences` | list of strings | no | Any of `battery`, `comfort`, `anc`, `travel`, `wireless` |

Returns `ProductDetails` (`product` and `insights`), same as `GET /api/products/{id}`.

### compare_products

| Parameter | Type | Required | Description |
|---|---|---|---|
| `productIds` | list of strings | yes | Two or three product ids |
| `budgetInr` | decimal | no | Optional budget |
| `preferences` | list of strings | no | Optional preferences |

Returns `Comparison` (`products`, `missingIds`). Invalid counts produce a tool error naming the allowed range.

### optimise_basket

| Parameter | Type | Required | Description |
|---|---|---|---|
| `budgetInr` | decimal | yes | Budget in INR; the basket total never exceeds it |
| `preferences` | list of strings | no | Ranking only |
| `requireAnc` | boolean | no | Only items confirmed to have noise cancelling |
| `minBatteryHours` | integer | no | Only items with at least this many hours |

Returns `BasketResult` (`status`, `items`, `total`, `remaining`, `tradeOffs`, or `blockingConstraint` and `suggestion`).

## Errors

An unknown preference or invalid argument produces a tool error whose message names the value
(for example "Unknown preference: foo. Use battery, comfort, anc, travel or wireless."). The server does not expose stack traces.

## Usage by the assistant

The assistant uses the same four tools through its own tool callbacks. Each use appears as a `tool` event in the assistant
stream (see [assistant-stream.md](assistant-stream.md)). The language model is not allowed to produce a price, score, or total
that did not come from one of these results.
