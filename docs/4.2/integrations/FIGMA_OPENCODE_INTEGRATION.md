# FreePi → OpenCode → Figma / Stitch MCP integration (verified)

Date: 2026-12-21
Branch: `develop/4.2` (SK Player 4.2 development paused)
Scope: verify the existing OpenCode-authenticated Figma and Stitch MCP connections through FreePi's delegation path, inspect real Figma tools and Free-plan permissions, check read access, and determine whether design creation/editing is supported.
Constraints honored: FreePi remains the orchestrator; no application code changes; no UI redesign; no paid plans or credits; no credential extraction or printing; no unofficial auth.

## Status summary

| Gate | Result |
|---|---|
| OpenCode CLI + global MCP config | **PASS** — `opencode v2.6.6`; `opencode mcp list` → `✓ figma connected`, `✓ stitch connected` |
| FreePi → OpenCode delegation transport | **PASS** — wrapper + free model `opencode-go/deepseek-v4.1-flash`, `cost: 0.0` on both probes, structured JSON valid |
| Figma MCP authentication / identity | **PASS** — `whoami` returned the existing Figma account (handle `Karishan`), plan `YouTube Karish's team` (`team::1716917068337034834`), **tier `starter`, seat `View`**, role `admin` |
| Figma tool inventory | **PASS (read-only probe)** — 60 Figma MCP tools exposed through FreePi → OpenCode; no credential or auth files touched |
| Figma read access on an actual design file | **NOT VERIFIED — owner file URL required** — no authorized Figma file URL exists on this host and no MCP tool lists accessible files; read tools exist (`get_design_context`, `get_metadata`, `get_screenshot`, `get_comments`, `get_variable_defs`, …) |
| Figma design creation / editing on this account | **NOT SUPPORTED on Free plan** — write/create tools are advertised (`use_figma`, `create_new_file`, `generate_figma_design`, `send_code_to_figma`, `html_to_figma`, …) but Figma's official docs restrict *Write to canvas* to Professional, Education, Organization, and Enterprise plans plus edit access. Account is Starter/View. None of these tools were called. |
| Stitch MCP delegation | **BLOCKED at authentication** — 18 Stitch tools exposed and connected at the tool layer, but the backend read call `list_projects` returned **HTTP 401 "API key not valid. Please pass a valid API key."** No design creation/editing was attempted. |
| SK Player application code | **PASS** — unchanged (documentation only) |

Figma remains **read-only** on the existing Free account. The only candidate for free design creation is **Stitch**, whose OpenCode credential must be fixed by the owner before it can be verified/used.

## 1. Environment and delegation path

- FreePi CLI 0.6.41 (orchestrator) with reusable skill `figma-via-opencode`
  (`/home/ubuntu/.free-pi/agent/skills/figma-via-opencode/SKILL.md`).
- Custom external-agent entry `opencode-figma` in `/home/ubuntu/.free-pi/external-agents.json`
  (avoids FreePi's stock `--dir` incompatibility with OpenCode 2.6.6).
- Deterministic wrapper `scripts/delegate_figma.py`: checks `opencode mcp list`,
  fails closed unless Figma is connected, runs
  `opencode run --format json --model opencode-go/deepseek-v4.1-flash --archived -- <prompt>`
  in scratch cwd `/tmp/opencode/figma-delegate`, parses JSONL and prints one JSON envelope.
- OpenCode global config `/home/ubuntu/.config/opencode/opencode.json`:
  `figma` remote `https://mcp.figma.com/mcp` (OAuth, existing credential);
  `stitch` remote `https://stitch.googleapis.com/mcp` (header key, browser `oauth:false`).
  OpenCode is listed in Figma's official MCP catalog, so its OAuth connection is an officially supported client.

Preflight (2026-12-21):

```
$ opencode --version
opencode v2.6.6
$ opencode mcp list
✓ figma   connected
✓ stitch  connected
```

Prior milestones from earlier today remain valid and are kept as evidence: transport smoke
(`cost: 0`), wrapper fail-closed when Figma was not yet authenticated, and the stale prior
narrative at `FIGMA_OPENCODE_INTEGRATION_PRIOR_DRAFT.md`.

## 2. Figma capability probe (FreePi → OpenCode → Figma MCP)

Command: `python3 .../delegate_figma.py --cwd /tmp/opencode/figma-delegate --task-file /tmp/opencode/figma-task-probe.txt --timeout 300`

Envelope: `status: completed`, `ok: true`, `result_json_valid: true`, `duration_ms: 95651`,
`session_id: ses_d65dfb124ffeWS74lAEU5sdS0D`, `model: opencode-go/deepseek-v4.1-flash`, `cost: 0.0`,
`figma_mcp_connected: true`.

### 2.1 Authenticated identity and plan (`whoami`)

- handle `Karishan`, user_id `1716917066561341623`, email `tbkarish@gmail.com`
- plan `YouTube Karish's team`, key `team::1716917068337034834`
- **seat `View`, tier `starter`, role `admin`**
- `specs_enabled: true`, `code_layers_enabled: true`
- response referenced `https://developers.figma.com/docs/figma-mcp-server/rate-limits-access/`

### 2.2 Actual Figma MCP tool surface (60 tools)

- Read/inspect: `whoami`, `get_design_context`, `get_metadata`, `get_screenshot`, `get_comments`,
  `get_variable_defs`, `get_code_connect_map`, `get_code_connect_suggestions`,
  `get_context_for_code_connect`, `get_figjam`, `get_interaction_context`, `get_libraries`,
  `get_library_guidelines`, `get_motion_context`, `get_generative_plugin`, `get_shader`,
  `list_file_shaders`, `list_generative_plugins`, `list_library_guidelines`, `list_shaders`,
  `search_design_system`, `download_assets`, `weave_*` read tools.
- Write/create (present in catalog, plan-gated): `use_figma`, `create_new_file`,
  `generate_figma_design`, `html_to_figma`, `send_code_to_figma`, `create_branch`,
  `upload_assets`, `save_file_version`, `add_code_connect_map`, `send_code_connect_mappings`,
  `generate_image`, `generate_vector_illustration`, `generate_diagram`, `create_shader`,
  `update_shader`, `create_generative_plugin`, `update_generative_plugin`,
  `create_custom_skill`, `edit_custom_skill`, `update_library_guidelines`,
  `set_comment_resolved_state`, `send_feedback`, `weave_*` run/write tools.
- No delete-specific Figma tool was listed (some tools are described as destructive in annotations).
- Protocol annotations from cached MCP schemas: read tools `readOnlyHint: true`; `use_figma`,
  `generate_figma_design`, `send_code_to_figma` are `destructiveHint: true`.
- Full names + annotations are in `evidence/figma-capability-probe.json`.

### 2.3 Free-plan permissions and read/write determination

Official rules (checked 2026-12-21):
- `https://developers.figma.com/docs/figma-mcp-server/rate-limits-access/` — Starter plan (and
  View/Collab seats on any plan): **up to 20 read MCP tool calls per month**. `whoami` and write
  tools are listed as exempt from read rate limits.
- `https://developers.figma.com/docs/figma-mcp-server/write-to-canvas/` — *Who can use this
  feature: Professional, Education, Organization, and Enterprise plans*; requires edit access to
  the file and a supported MCP client. `use_figma` is the canvas-writing tool.
- `https://www.figma.com/mcp-catalog` — OpenCode listed with remote+local server and read/write support.

Conclusions for this account (tier `starter`, seat `View`):
1. **Read is the supported capability.** Connection and identity are verified. Reading a design
   file requires an owner-supplied Figma Design URL (`get_metadata` / `get_design_context`);
   budget matters: each read tool call draws from the 20-call monthly Starter allowance.
2. **Design creation/editing via Figma MCP is not supported on this Free account.** The tools
   exist in the server's catalog, but canvas writing is plan-gated to paid plans with edit access.
   The probe called no write/create/delete tool, so no rejection error was generated and no Figma
   content was changed. `create_new_file` creates files in the user's drafts when permitted, but
   it was not exercised on this View seat.
3. Basic `whoami` does not consume the read allowance (listed exempt), so the probe left the
   20-call monthly read quota intact.

## 3. Stitch delegation probe

Command: same wrapper, Stitch read-only task (`/tmp/opencode/stitch-task-probe.txt`).

Envelope: `status: completed`, `ok: true`, `result_json_valid: true`, `duration_ms: 100736`,
`session_id: ses_d65dd6a78ffeUb6msaGJ50uT72`, `cost: 0.0`.

- 18 Stitch tools exposed: `create_project`, `get_project`, `update_project`, `delete_project`,
  `list_projects`, `list_screens`, `get_screen`, `update_screen`, `download_file`,
  `generate_screen_from_text`, `edit_screens`, `generate_variants`, `upload_design_md`,
  `create_design_system`, `create_design_system_from_design_md`, `update_design_system`,
  `list_design_systems`, `apply_design_system`.
- Single backend call `list_projects` → **HTTP 401**:
  `MCP tool "list_projects" on server "stitch" failed: Error POSTing to endpoint: ... {"text":"API key not valid. Please pass a valid API key.","type":"text"} (HTTP 401)`
- No quota/plan message returned; no create/generate/edit/upload/download/delete tool called.
- FreePi's own Stitch MCP entries (`mcp__stitch__*`) likewise report `MCP server "stitch" requires sign-in`,
  so FreePi cannot bypass the issue either.
- **Verdict: Stitch delegation path works (tool layer + wrapper), but Stitch content access is
  BLOCKED until the owner fixes the OpenCode Stitch credential** (official Stitch OAuth sign-in in
  OpenCode or a valid Google API key with Stitch API enabled; not pasted into chat/repo).
- When fixed, Stitch is the viable **free design creation** candidate (project/screen generation,
  variants, design systems). Creation still needs owner approval and its own free-quota check.

## 4. Evidence files (committed here)

- `evidence/figma-capability-probe.json` — full wrapper envelope for the Figma probe (60 tools, whoami, annotations, 0 edits).
- `evidence/stitch-capability-probe.json` — full wrapper envelope for the Stitch probe (18 tools, HTTP 401 evidence).
- `evidence/oc-transport-smoke.jsonl` — earlier OpenCode non-interactive transport smoke (`cost: 0`).
- `evidence/figma-wrapper-failclosed.json` — earlier fail-closed check before Figma was connected.
- `evidence/figma-pre-auth-probe.json` — earlier pre-auth probe showing fail-closed behavior.
- `FIGMA_CONNECTION_STATUS.md` — earlier 2026-12-21 investigation of the FreePi-native HTTP 403 blocker (superseded by this document for the OpenCode path).
- `FIGMA_OPENCODE_INTEGRATION_PRIOR_DRAFT.md` — prior pre-connection draft kept for history.
- Reusable skill snapshot: `skills/figma-via-opencode/SKILL.md` (canonical live file remains `~/.free-pi/agent/skills/figma-via-opencode/SKILL.md`).

No secrets, tokens, cookies, or auth files were printed, copied, or committed. Secret-shape scans
of every committed evidence file returned 0 matches.

## 5. What remains / owner decisions

1. **Authorized Figma design file URL** for read verification (expected cost: 1–2 of the 20 monthly
   Starter read calls via `get_metadata`, optionally `get_screenshot`/`get_design_context`).
2. **Stitch credential fix** in OpenCode global config (official OAuth sign-in or valid API key);
   then one read-only `list_projects` call to confirm, and later a single small `generate_screen_from_text`
   only after owner approval and quota confirmation.
3. **Design phase decision**: Figma Free supports reading only; free design creation would have to
   use Stitch once authenticated, or stay with local/frontend design work. No paid upgrade or
   credits were purchased or proposed as automatic next step.
4. **FreePi restart** (or session reload) to pick up the updated `figma-via-opencode` skill text in
   new sessions.

Awaiting owner approval before any file read verification, Stitch call, or UI/design work.
