---
name: generate-ppt
description: Analyze the codebase, capture live application screenshots, and generate a polished widescreen PowerPoint presentation (.pptx). Use whenever the user asks to create a PPT, slide deck, or presentation from the project.
---

# Generate Codebase Presentation (`.pptx`)

Create a polished, screenshot-backed 16:9 widescreen PowerPoint presentation (`.pptx`) from this repository by analyzing the codebase, capturing live UI screenshots, assembling slides via `scripts/build_deck.py`, and verifying visual output before cleaning up temporary artifacts.

Follow this 4-step workflow strictly in order.

---

## Step 1: Analyze & Outline

1. **Inspect the repository:**
   - Read key project files (`README.md`, `package.json`, `pyproject.toml`, `start.sh`, `docker-compose.yml`, router/page files, and API entry points) to understand the architecture, tech stack, core user flows, and frontend routes.
2. **Plan a 6–10 slide deck:**
   - Structure a crisp narrative arc:
     1. `title` — Project name, value proposition, and tech stack metadata.
     2. `architecture_cards` — High-level system architecture (frontend, backend/AI, data/infra).
     3. `split_screenshot` / `full_screenshot` — Core user flows and live UI states (3–6 slides covering key routes and interactions).
     4. `architecture_cards` — Engineering highlights, testing/observability, or deployment summary.
3. **Enforce strict slide copy rules:**
   - **Maximum 4 bullets per slide** (and max 4 bullets per card on `architecture_cards`).
   - **Maximum 12 words per bullet.** Prefer concise `"Label: clear impact"` phrasing.
   - **Put detailed explanations in Speaker Notes (`notes`)** — include thorough talking points, implementation details, file paths, and architectural rationale in `notes` so slides remain clean and scannable.

---

## Step 2: Auto-Capture Screenshots

1. **Check if the app is already running:**
   - Inspect `start.sh`, `package.json`, `vite.config.*`, or backend config to identify the dev server command and frontend/backend ports.
   - Check whether the target frontend (and required API backend) ports are already listening (e.g. `lsof -i :<port>` or `curl -s -o /dev/null http://localhost:<port>`).
2. **Launch dev server in the background only if not already running:**
   - If not running, start the dev server(s) in the background (redirecting logs to `./.tmp_ppt_assets/server.log`), record the started PIDs (or note if `./start.sh` was used so `./stop.sh` can clean it up), and poll until the frontend URL responds HTTP 200.
   - **Track what you started:** Only stop processes/servers that you launched in this step. Do not terminate pre-existing user servers.
3. **Capture clean Retina PNGs (`1440x900`, `device_scale_factor=2`) into `./.tmp_ppt_assets/`:**
   - Create `./.tmp_ppt_assets/`.
   - **Option A — Playwright (preferred for automated `device_scale_factor=2`):** Write a temporary Python Playwright script (e.g. `./.tmp_ppt_assets/capture.py`) configured with `viewport={"width": 1440, "height": 900}` and `device_scale_factor=2`. Navigate to each key route/state, wait for `networkidle` and loading indicators to settle, trigger representative UI interactions (tabs, sample queries, drawers, modals), and save PNGs into `./.tmp_ppt_assets/`.
   - **Option B — Built-in browser tool:** If Playwright cannot be run directly, use the built-in browser tool/subagent at `1440x900` (with 2x scaling when supported) to navigate key routes/states and save PNG screenshots into `./.tmp_ppt_assets/`.
4. **Stop any background server started during this step:**
   - Once screenshots are saved and verified on disk, stop any background server processes started during Step 2.

---

## Step 3: Assemble Deck

1. **Write `slides.json`:**
   - Follow the schema supported by `.agents/skills/generate-ppt/scripts/build_deck.py`:

```json
{
  "title": "Project Name",
  "footer": "Project Name • Architecture & Product Walkthrough",
  "theme": "dark",
  "slides": [
    {
      "layout": "title",
      "eyebrow": "Architecture & Live Walkthrough",
      "title": "Project Name",
      "subtitle": "Concise one-line value proposition.",
      "metadata": ["Stack Item 1", "Stack Item 2", "2026"],
      "notes": "Opening talking points and context for the presenter."
    },
    {
      "layout": "architecture_cards",
      "eyebrow": "System Design",
      "title": "Three-Tier Architecture",
      "subtitle": "Optional concise one-line subtitle.",
      "cards": [
        {
          "tag": "Frontend",
          "title": "Interactive Client",
          "bullets": [
            "React + TypeScript: Modular UI component shell",
            "State Sync: Real-time streaming updates"
          ],
          "footer": "Port 5173"
        },
        {
          "tag": "Backend",
          "title": "API & Orchestration",
          "bullets": [
            "FastAPI Services: Async REST and SSE endpoints",
            "Agent Layer: Tool-augmented inference pipeline"
          ],
          "footer": "Port 8000"
        },
        {
          "tag": "Data",
          "title": "Storage & Retrieval",
          "bullets": [
            "Structured Store: Persistent domain entities",
            "Vector Index: Fast semantic catalog search"
          ],
          "footer": "Local / Docker"
        }
      ],
      "notes": "Detailed architectural explanation, data flow, and design trade-offs."
    },
    {
      "layout": "split_screenshot",
      "eyebrow": "Core Experience",
      "title": "Primary Workspace View",
      "lead": "Optional short highlight above bullets",
      "bullets": [
        "Unified Layout: Navigation, canvas, and live inspector",
        "Instant Feedback: Streaming state updates without reloads"
      ],
      "screenshot": "./.tmp_ppt_assets/home.png",
      "caption": "Main application view at 1440x900 (2x Retina)",
      "notes": "Walk through the main user journey and component hierarchy."
    },
    {
      "layout": "full_screenshot",
      "eyebrow": "Live Feature",
      "title": "Detailed Feature Showcase",
      "subtitle": "Optional short one-line summary under title.",
      "screenshot": "./.tmp_ppt_assets/feature.png",
      "caption": "End-to-end interactive workflow",
      "notes": "Explain edge cases, state transitions, and backend endpoints powering this view."
    }
  ]
}
```

   - **Theme options:** `"dark"` (default) or `"light"`, plus optional `"accent_color": "#HEX"`.
   - **Layouts:** `title`, `split_screenshot`, `full_screenshot`, `architecture_cards`.
   - Verify every bullet satisfies `<= 4` bullets per slide/card and `<= 12` words per bullet before assembling.

2. **Build the `.pptx` file:**
   - Run:
     ```bash
     python .agents/skills/generate-ppt/scripts/build_deck.py slides.json <output_name>.pptx
     ```
     (Use `python3` if `python` is not symlinked in PATH.)

---

## Step 4: Verify & Clean Up

1. **Visual verification (when tools are available):**
   - Check if `soffice` and `pdftoppm` are installed (`command -v soffice && command -v pdftoppm`).
   - If both are installed:
     - Convert `<output_name>.pptx` to PDF via `soffice --headless --convert-to pdf <output_name>.pptx --outdir ./.tmp_ppt_assets/render`
     - Convert PDF pages to PNGs via `pdftoppm -png -r 150 ./.tmp_ppt_assets/render/<output_name>.pdf ./.tmp_ppt_assets/render/slide`
     - Visually inspect each rendered slide PNG to catch any text overflow, bullet wrapping, overlapping shapes, or clipped images.
     - If any issue is found, tighten the copy in `slides.json` or adjust layout spacing and re-run Step 3 until clean.
   - If `soffice` or `pdftoppm` is not installed, verify the generated `.pptx` programmatically (slide count, `13.333 x 7.5` inch dimensions, embedded images, and speaker notes) using Python.
2. **Clean up temporary files:**
   - Delete `./.tmp_ppt_assets/`, `slides.json`, and any temporary capture scripts so only the final `<output_name>.pptx` remains in the workspace.
   - Report the generated `<output_name>.pptx` path and slide summary to the user.
