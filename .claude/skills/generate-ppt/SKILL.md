---
name: generate-ppt
description: Analyze codebase, capture live screenshots via Playwright, and generate a polished widescreen PowerPoint (.pptx)
disable-model-invocation: true
---

# Generate Codebase Presentation (`.pptx`)

Create a polished, screenshot-backed 16:9 widescreen PowerPoint presentation (`.pptx`) from this repository by analyzing the codebase, capturing live UI screenshots with Playwright, assembling slides via `scripts/build_deck.py`, and verifying visual output before cleaning up temporary artifacts.

Follow this 4-step workflow strictly in order.

---

## Step 1: Analyze & Outline

1. **Inspect the repository:**
   - Read key project files (`README.md`, `package.json`, `pyproject.toml`, `start.sh`, `docker-compose.yml`, router/page files, and API entry points) to understand the architecture, tech stack, core user flows, and frontend routes.
2. **Plan a 6–10 slide deck:**
   - Choose a clean narrative arc:
     1. `title` — Project name, value proposition, and tech stack metadata.
     2. `architecture_cards` — High-level system architecture (frontend, backend/AI, data/infra).
     3. `split_screenshot` / `full_screenshot` — Core user flows and live UI states (3–6 slides covering key routes/interactions).
     4. `architecture_cards` — Engineering highlights, testing/observability, or roadmap/deployment summary.
3. **Enforce strict slide copy rules:**
   - **Maximum 4 bullets per slide** (and max 4 bullets per card on `architecture_cards`).
   - **Maximum 12 words per bullet.** Prefer crisp `"Label: concise impact"` phrasing.
   - **Put detailed explanations in Speaker Notes (`notes`)** — include rich talking points, implementation details, file references, and architecture rationale in `notes` so the slide canvas stays clean and scannable.

---

## Step 2: Auto-Capture Screenshots

1. **Check if the app is already running:**
   - Inspect `start.sh`, `package.json`, `vite.config.*`, or backend config to identify the dev server command and frontend/backend ports.
   - Check whether the target frontend (and required API backend) ports are already listening (e.g. `lsof -i :<port>` or `curl -s -o /dev/null http://localhost:<port>`).
2. **Launch dev server in the background only if not already running:**
   - If not running, start the dev server(s) in the background (redirecting logs to `./.tmp_ppt_assets/server.log`), record the started PIDs (or note if `./start.sh` was used so `./stop.sh` can clean it up), and poll until the frontend URL responds HTTP 200.
   - **Track what you started:** Only stop processes/servers that you started in this step. Do not kill pre-existing user servers.
3. **Capture clean Retina PNGs with Playwright:**
   - Create `./.tmp_ppt_assets/`.
   - Write a temporary Python Playwright script (e.g. `./.tmp_ppt_assets/capture.py`) using:
     - `viewport={"width": 1440, "height": 900}`
     - `device_scale_factor=2`
   - Navigate to each key route/state, wait for `networkidle` and any loading spinners to settle, trigger meaningful UI states if needed (tabs, modals, sample queries, drawers), and save clean PNGs into `./.tmp_ppt_assets/` (e.g. `./.tmp_ppt_assets/home.png`, `./.tmp_ppt_assets/workspace.png`).
   - Close the browser cleanly when done.
4. **Stop any background server started during this step:**
   - As soon as screenshots are captured and verified on disk, stop any background server processes launched in this step (e.g., `kill <pid>` or project stop script if you launched via start script).

---

## Step 3: Assemble Deck

1. **Write `slides.json`:**
   - Use the schema supported by `.claude/skills/generate-ppt/scripts/build_deck.py`:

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
   - Verify every bullet satisfies `<= 4` bullets per slide/card and `<= 12` words per bullet before building.

2. **Build the `.pptx` file:**
   - Run:
     ```bash
     python .claude/skills/generate-ppt/scripts/build_deck.py slides.json <output_name>.pptx
     ```
     (Use `python3` if `python` is not available in PATH.)

---

## Step 4: Verify & Clean Up

1. **Visual verification (when tools are available):**
   - Check if `soffice` and `pdftoppm` are installed (`command -v soffice && command -v pdftoppm`).
   - If both are installed:
     - Convert `<output_name>.pptx` to PDF via `soffice --headless --convert-to pdf <output_name>.pptx --outdir ./.tmp_ppt_assets/render`
     - Convert PDF pages to PNGs via `pdftoppm -png -r 150 ./.tmp_ppt_assets/render/<output_name>.pdf ./.tmp_ppt_assets/render/slide`
     - Visually inspect each rendered slide PNG to check for text overflow, bullet wrapping, overlapping shapes, or clipped images.
     - If any issue is found, adjust `slides.json` (shorten copy) or `build_deck.py` and re-run Step 3 until clean.
   - If `soffice` or `pdftoppm` is not installed, verify the generated `.pptx` programmatically (slide count, dimensions `13.333 x 7.5` inches, embedded images, and speaker notes) using Python.
2. **Clean up temporary files:**
   - Delete `./.tmp_ppt_assets/`, `slides.json`, and any temporary Playwright capture scripts so only the final `<output_name>.pptx` remains in the workspace.
   - Report the generated `<output_name>.pptx` path and slide summary to the user.
