# Contract: Assistant stream (Server-Sent Events)

**Endpoint**: `POST /api/assistant/messages` (see [http-api.md](http-api.md))
**Media type**: `text/event-stream`. Each event is `event: <name>` followed by `data: <JSON>` and a blank line.

## Event sequence

A normal reply:

```text
event: citations   → { "citations": [ Citation ] }          (0 or 1 time, before any text)
event: tool        → { "tool": "search_products", "state": "started" }
event: tool        → { "tool": "search_products", "state": "finished" }
event: token       → { "text": "..." }                       (many times)
event: done        → {}                                      (last)
```

Offline reply (no model configured):

```text
event: citations   → { "citations": [ ... ] }                (only when excerpts matched)
event: error       → { "message": "The language model is not configured, so the assistant is in offline mode." }
event: token       → { "text": "[1] Title (path): excerpt ..." }
event: done        → {}
```

Unsupported question:

```text
event: token       → { "text": "The knowledge base does not cover this question." }
event: done        → {}
```

Failure during a model call:

```text
event: error       → { "message": "Assistant unavailable, try again." }
```

Session over its limit:

```text
event: error       → { "message": "This session has reached its request limit. Start a new session to continue." }
```

## Payload types

| Event | Data |
|---|---|
| `citations` | `{ citations: Citation[] }`; `Citation` = `{ number, docTitle, section, sourcePath, excerpt }` |
| `tool` | `{ tool: string, state: "started" \| "finished" \| "failed" }`. Tool names: `search_products`, `get_product_details`, `compare_products`, `optimise_basket` |
| `token` | `{ text: string }`. Concatenate in order. |
| `error` | `{ message: string }`. Safe to show. Never contains stack traces or keys. |
| `done` | `{}`. Ends the reply. |

Any other event name is ignored by the client. Events are emitted in the order shown; `done` is always last on success.

## Rules the stream must satisfy

- Every factual claim from the knowledge base has a `[n]` marker that matches a `citations` entry.
- If retrieval finds nothing above the similarity threshold, the reply says the knowledge base does not cover the question
  and makes no other factual claim.
- Catalogue facts (prices, scores, totals) should appear only after a `tool` event for the tool that produced them. This is
  enforced by the system prompt and by the tool design, not by a code check on the reply text. Add such a check if the
  requirement must be verified automatically.
- A failed model call emits `error` with the generic message; the exception type is logged, not the text.
