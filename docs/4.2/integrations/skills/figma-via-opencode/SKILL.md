---
name: figma-via-opencode
description: Delegate scoped Figma MCP read, review, or design-edit tasks from FreePi to the installed OpenCode CLI as a specialist sub-agent, with structured JSON results, while FreePi retains planning, development, design review, testing, and GitHub checkpoints.
---

# Figma via OpenCode delegation

Use OpenCode as a delegated Figma specialist, not as the orchestrator. FreePi keeps ownership of planning, SK Player application development, design review and approvals, testing, and all GitHub checkpoints/commits/pushes.

## Hard boundaries

- Use only the existing configured OpenCode MCP connection and its existing authentication. Never ask OpenCode to print, extract, copy, or transfer credentials, OAuth tokens, cookies, or MCP auth files.
- Use only free models and existing allowances. Do not purchase credits, upgrade Figma/OpenCode plans, or call paid generation tools.
- Design edits are allowed only after owner approval and only on the owner-authorized test/design file. Never point editing tasks at production files.
- OpenCode must not modify SK Player repository files, run tests/gradlew, or commit/push to GitHub. FreePi performs and reviews those steps itself.
- If OpenCode has no connected Figma MCP server, stop and report BLOCKED. Do not substitute unofficial APIs, PAT header hacks, desktop-server workarounds, or another agent's credentials.

## Preflight (run before every delegation)

Check these without printing secrets:

```bash
command -v opencode && opencode --version
opencode mcp list
```

Expected: OpenCode is installed and `opencode mcp list` shows a connected `figma` server. Verified on 2026-12-21: `opencode v2.6.6` reports `✓ figma connected` and `✓ stitch connected` in `/home/ubuntu/.config/opencode/opencode.json` (Figma remote `https://mcp.figma.com/mcp`, official catalog client OAuth; Stitch remote `https://stitch.googleapis.com/mcp` with an API-key header). If `figma` is not connected, real Figma tasks fail closed as BLOCKED — never substitute unofficial APIs or other clients.

Also confirm the owner supplied an authorized Figma Design file URL/key for any read or edit task. Do not guess a file key.

## Verified integration state (2026-12-21)

Evidence: `docs/4.2/integrations/FIGMA_OPENCODE_INTEGRATION.md` on `develop/4.2`, plus JSON envelopes under `docs/4.2/integrations/evidence/`.

- **Delegation transport**: FreePi → `opencode-figma` / `delegate_figma.py` → OpenCode 2.6.6 `run --format json`, model `opencode-go/deepseek-v4.1-flash`, `cost: 0.0`, `result_json_valid: true`. Scratch cwd `/tmp/opencode/figma-delegate`.
- **Figma account/plan (`whoami`)**: handle `Karishan`; plan `YouTube Karish's team` (`team::1716917068337034834`); **tier `starter`, seat `View`, role `admin`** (the Free plan).
- **Figma tool surface**: 60 Figma MCP tools exposed through OpenCode. Read/inspect: `whoami`, `get_design_context`, `get_metadata`, `get_screenshot`, `get_comments`, `get_variable_defs`, `get_figjam`, `search_design_system`, `get_libraries`, `download_assets`, etc. Write/create tools exist in the catalog (`use_figma`, `create_new_file`, `generate_figma_design`, `html_to_figma`, `send_code_to_figma`, `add_code_connect_map`, `generate_image`, …), annotated `destructiveHint: true` where applicable.
- **Free-plan permissions**: *Read* is supported. Starter / View seats get **up to 20 read MCP tool calls per month** (Figma docs, rate-limits-access); `whoami` and write tools are listed exempt. *Write to canvas* (`use_figma`) officially requires Professional, Education, Organization, or Enterprise plans plus edit access — **design creation/editing via Figma MCP is NOT supported on this Free account**. Do not call `use_figma`, `create_new_file`, `generate_figma_design`, `html_to_figma`, `upload_assets`, or other mutating tools on it; treat any such request as BLOCKED (plan limitation), unless the owner changes the plan or the seat in writing.
- **Read verification**: identity/connection verified via `whoami`. File-level read is **NOT YET VERIFIED** because no owner-authorized Figma Design file URL exists on this host (no MCP tool lists accessible files). Do not guess keys. Each file read call consumes part of the 20-call monthly allowance, so use `get_metadata` first.
- **Stitch**: 18 tools exposed (`create_project`, `generate_screen_from_text`, `edit_screens`, `generate_variants`, `download_file`, `upload_design_md`, design-system tools, …). Tool layer says connected, but the backend read call `list_projects` returned **HTTP 401 "API key not valid. Please pass a valid API key."** on 2026-12-21. Stitch content work is **BLOCKED** until the owner fixes the OpenCode Stitch credential (official OAuth sign-in or a valid Google API key with Stitch API enabled). FreePi's own Stitch server also reports `requires sign-in`.
- FreePi's own native `figma` MCP entry remains `needs sign-in`; the supported FreePi path to Figma is delegation through OpenCode, not FreePi's direct MCP client (Figma's MCP catalog allowlist).


## Delegate with FreePi's external-agent tool

FreePi 0.6.41 has built-in `delegate_external_agent` support for OpenCode, but its stock `opencode` entry passes `--dir`, which OpenCode CLI 2.6.6 rejects. Use the custom entry `opencode-figma` in `~/.free-pi/external-agents.json` instead. It runs OpenCode in the tool-provided `cwd` without `--dir` and requests `--format json`.

Call `delegate_external_agent` with:

- `agent`: `opencode-figma`
- `cwd`: `/tmp/opencode/figma-delegate` (scratch directory, keeps OpenCode away from SK Player application code)
- `timeout_seconds`: `600` (or less)
- `task`: a self-contained Figma task prompt using the template below.

FreePi will ask for interactive confirmation before running this modifying external agent; approve only tasks within the owner's current authorization.

## Deterministic CLI fallback (preferred for strict structured results)

FreePi can run the bundled wrapper via its bash tool:

```bash
python3 ~/.free-pi/agent/skills/figma-via-opencode/scripts/delegate_figma.py \
  --cwd /tmp/opencode/figma-delegate \
  --task-file /tmp/opencode/figma-task.txt
```

The wrapper:

1. Fails closed with exit code `2` and a structured JSON blocker unless `opencode mcp list` shows a connected Figma server.
2. Invokes `opencode run --format json --model opencode-go/deepseek-v4.1-flash --archived -- <prompt>` non-interactively (no `--dir`, `shell=False`, scratch cwd).
3. Parses OpenCode's JSONL events and prints one JSON envelope with `ok`, `status`, `session_id`, `exit_code`, `duration_ms`, `result_json_valid`, `parsed`, `text`, `cost`, `events`, and raw output path.

Diagnostics only (never for real Figma tasks): append `--allow-missing-figma` to test the delegation transport while Figma is unauthenticated.

Notes from the 2026-12-21 verification:
- The wrapper's preflight is Figma-specific (`figma` must show connected). With Figma connected, the same wrapper also successfully ran the read-only Stitch probe (`--task-file` with a Stitch task); the envelope's `role` field still says `figma-specialist`. For a pure Stitch task you may also use `delegate_external_agent` with `agent: opencode-figma`.
- Both probes used `--timeout 300` and returned `cost: 0.0`. Raw OpenCode JSONL is saved under `/tmp/opencode/opencode-figma-runs/` and is mode 600; review before copying anywhere.

## Task prompt template

```text
You are the delegated Figma specialist for SK Player 4.2, invoked by FreePi.

Task: <one scoped Figma task>
Authorized file: <Figma Design file URL or file key supplied by owner; or "none — read-only capability probe">
Mode: <read | review | edit-after-owner-approval>

Rules:
- Use only the Figma MCP tools available in this OpenCode session and the existing MCP authentication.
- Do not modify local repository files, do not use shell commands to alter SK Player, do not commit/push, and do not buy credits or change plans.
- Never print or copy credentials/tokens. Do not use unofficial methods.
- For edits: only on the authorized file, minimal and reversible; list every change. If the task is not authorized, stop.
- If Figma MCP is missing/not connected or the file is inaccessible, return status "blocked" with the exact evidence.

Return ONLY one JSON object with keys:
status ("completed"|"blocked"|"error"), summary, figma_file (url/key or null),
capabilities_verified (array), operations (array), edits_made (boolean),
evidence (array), limitations (array), requires_owner_approval (boolean).
```

Example task prompt for a capability check after connection:

```text
Task: Verify Figma MCP read capability on the authorized file. Call create_session for the file, then get_metadata on the page (and get_design_context only if needed). Report plan/seat limits and tool result. Do not edit.
Authorized file: <owner-supplied URL>
Mode: read
```

Stitch read-only delegation template (use once the owner fixes the Stitch credential):

```text
Task: Read-only Stitch MCP probe. List the exact Stitch tool names, then call list_projects once and report the count and names. Do not create, generate, edit, upload, download, or delete anything.
Mode: read
```

Stitch creation (only after owner approval and a successful read-only probe):

```text
Task: Create one <screen description> screen in a new Stitch project using generate_screen_from_text. Report project id, screen id, and any quota message. Do not edit existing projects or download files unless asked.
Mode: edit-after-owner-approval
```

For an edit-capability check, first require owner approval and a disposable/authorized test file:

```text
Task: Verify design-editing capability by making the smallest reversible edit on the authorized test file only, then report the exact node/operation and whether the plan permits use_figma. Do not touch any other file.
Authorized file: <owner-supplied authorized test file URL>
Mode: edit-after-owner-approval
```

## FreePi review rules

1. Parse and validate the wrapper envelope. Require `result_json_valid: true` and `parsed.status`; re-prompt or report malformed output if invalid.
2. Accept `completed` only when operations/evidence match the authorized file and scope. Treat missing Figma MCP, auth errors, or plan limitations as BLOCKED, not as success.
3. Review every proposed/actual design edit yourself before approval or follow-up. Never let OpenCode approve its own design changes.
4. FreePi—not OpenCode—implements code changes, runs tests, records evidence, and creates GitHub checkpoints after its own verification.
5. Report exact session ID, model, cost/call limits, raw output path, and unresolved blockers to the owner. Wait for owner approval before starting the design phase.
6. Budget Figma Free read calls: Starter/View has 20 read calls/month; `whoami` is exempt. Avoid speculative file reads; `get_metadata` before `get_design_context`/`get_screenshot`.
7. Never call Figma write/create tools on the Free account (plan-gated to Professional+); if the owner later authorizes an edit capability test, first confirm the plan/seat via `whoami` or an owner-provided plan change.
8. For Stitch, always run a read-only probe (`list_projects`) before any generation call; if it returns 401, report BLOCKED and ask the owner to fix the OpenCode Stitch credential. Do not rotate, inspect, or print the API key.
