# FreePi → OpenCode delegated Figma specialist integration

Date: 2026-12-21
Scope: detect OpenCode CLI and its Figma MCP connection, verify non-interactive
FreePi→OpenCode delegation with structured results, create a reusable FreePi
local skill, and verify Figma capabilities on an authorized test file.
Constraint: no SK Player application code changes; no paid plans/credits; no
credential extraction or copying.

## Status

| Gate | Result |
|---|---|
| OpenCode CLI detected | **PASS** — `opencode v2.6.6` at `/home/ubuntu/.opencode/bin/opencode` |
| OpenCode non-interactive structured invocation | **PASS** — `opencode run --format json` exit 0, JSONL events, `cost: 0` |
| FreePi external-agent path prepared and verified | **PASS** — custom `opencode-figma` adapter + skill loaded by FreePi's bundled skill loader; CLI transport exercised with identical argv |
| Figma MCP connection detected in OpenCode | **BLOCKED** — `opencode mcp list` shows only `stitch connected`; no Figma server in merged config |
| Figma read capability verified on authorized file | **NOT VERIFIED / BLOCKED** — no Figma auth in OpenCode and no owner-authorized test file URL/key |
| Figma design-editing capability verified | **NOT VERIFIED / BLOCKED** — same blocker; additionally official docs require a paid Figma plan for canvas writing (`use_figma`) |
| SK Player application code unchanged | **PASS** — no changes under `app/`, Gradle files, or build configuration |

FreePi remains the primary orchestrator for SK Player 4.2. FreePi retains
planning, application development, design review/approval, testing, and all
GitHub checkpoints. OpenCode is only the delegated Figma specialist.

## 1. Detected installations and configuration

- **FreePi CLI**: `free-pi-cli 0.6.41` (`/usr/bin/free-pi-cli` →
  `/usr/lib/node_modules/free-pi-cli/dist/index.js`).
  - Has a built-in `delegate_external_agent` tool that discovers local
    `dsh`, `opencode`, `claude`, and `codex` CLIs plus custom entries in
    `~/.free-pi/external-agents.json`.
  - FreePi has no headless `--print`/non-interactive CLI mode in 0.6.41; its
    external-agent tool runs inside the interactive FreePi session.
- **OpenCode CLI**: `opencode v2.6.6` at `/home/ubuntu/.opencode/bin/opencode`
  (`opencode2` is a wrapper for the same binary).
  - Existing configured model: `opencode-go/deepseek-v4.1-flash` (the only
    model returned by `opencode models`; smoke events report `cost: 0`).
  - `opencode mcp list` → only `✓ stitch  connected` (18 tools).
  - `opencode debug config` config sources: built-in document,
    `/home/ubuntu/.config/opencode/opencode.json` (only `mcp.servers.stitch`),
    `/home/ubuntu/.config/opencode`, `/home/ubuntu/.opencode`.
  - **No Figma MCP server is configured or authenticated in OpenCode.**
- **FreePi MCP state**: `free-pi-cli mcp list` →
  - `rea`: connected (207 tools)
  - `stitch`: connected (18 tools)
  - `figma`: `https://mcp.figma.com/mcp` → **needs sign-in**
- No `~/.config/figma` token and no `FIGMA_*` environment variables were
  present. No credentials were read, extracted, copied, or printed.

## 2. Changes made (outside SK application code)

1. **`~/.free-pi/external-agents.json`** — added custom external agent
   `opencode-figma`:
   - command: `/home/ubuntu/.opencode/bin/opencode`
   - args: `run --format json --model opencode-go/deepseek-v4.1-flash --archived -- {prompt}`
   - `canModify: true` so FreePi asks the user for confirmation before an
     OpenCode run, `timeoutSeconds: 600`.
   - Why a custom entry: FreePi's stock `opencode` built-in adapter invokes
     `opencode run --dir <cwd> -- <prompt>`; OpenCode CLI 2.6.6 rejects
     `--dir` (`exit=1`, prints help). The custom entry lets FreePi spawn
     OpenCode with the tool's `cwd` directly (no `--dir`) and requests
     structured JSONL output.
2. **`~/.free-pi/agent/skills/figma-via-opencode/SKILL.md`** — reusable global
   FreePi local skill for delegating scoped Figma read/review/edit tasks to
   OpenCode, with hard boundaries (FreePi owns code/tests/review/GitHub;
   OpenCode cannot modify SK app code or push; no credential extraction; free
   models/allowances only; fail closed if Figma MCP is absent).
3. **`~/.free-pi/agent/skills/figma-via-opencode/scripts/delegate_figma.py`** —
   deterministic wrapper for strict structured results: checks
   `opencode mcp list`, fails closed unless a Figma MCP is connected (unless
   `--allow-missing-figma` is used for diagnostics only), invokes OpenCode in
   a scratch cwd with `--format json`, parses JSONL events, and prints a single
   JSON envelope (`ok`, `status`, `session_id`, `exit_code`, `duration_ms`,
   `result_json_valid`, `parsed`, `text`, `cost`, `events`, raw path).
4. **`docs/FIGMA_OPENCODE_INTEGRATION.md`** — this evidence record. (Existing
   `docs/FIGMA_CONNECTION_STATUS.md` was left unchanged.)

## 3. Verification evidence

### 3.1 FreePi skill loader recognizes the new skill

Loaded with FreePi's bundled
`@earendil-works/pi-coding-agent/dist/core/skills.js` using
`agentDir=/home/ubuntu/.free-pi/agent`, `cwd=/home/ubuntu/SK`,
`includeDefaults=true`:

```json
{
  "skills": [
    {
      "name": "figma-via-opencode",
      "description": "Delegate scoped Figma MCP read, review, or design-edit tasks from FreePi to the installed OpenCode CLI as a specialist sub-agent, with structured JSON results, while FreePi retains planning, development, design review, testing, and GitHub checkpoints.",
      "filePath": "/home/ubuntu/.free-pi/agent/skills/figma-via-opencode/SKILL.md"
    },
    {
      "name": "frontend-design",
      "filePath": "/home/ubuntu/.free-pi/agent/skills/frontend-design/SKILL.md"
    }
  ],
  "diagnostics": []
}
```

Note: the already-running FreePi TUI session loaded its skill list at startup;
restart FreePi to pick up the new skill.

### 3.2 OpenCode non-interactive structured run (transport smoke)

Command (run from `/home/ubuntu/SK`, scratch-free prompt):

```bash
opencode run --format json --model opencode-go/deepseek-v4.1-flash \
  --title "FreePi-OpenCode delegation smoke test" -- \
  'Do not read, modify, or run anything. Reply with exactly this JSON and nothing else: {"delegation":"ok","role":"figma-specialist"}'
```

Result: `exit=0`, 3 JSONL events (`step_start`, `text`, `step_finish`), session
`ses_d65f7e18effeOCqKoFyxI5kbzr`, final text
`{"delegation":"ok","role":"figma-specialist"}`, `cost: 0`. Raw output saved at
`/tmp/opencode/oc-smoke.jsonl`.

### 3.3 FreePi stock OpenCode adapter incompatibility reproduced

`opencode run --dir /home/ubuntu/SK --format json -- "Reply pong"` →
`exit=1` (OpenCode prints its `run` help; `--dir` is not supported). FreePi's
built-in adapter at `dist/main-0j3w064b.js` (`buildExternalAgentArgv`, case
`"opencode"`) uses exactly `["run", "--dir", cwd, "--", prompt]`. The custom
`opencode-figma` entry avoids this by relying on the spawned process `cwd`.

### 3.4 Wrapper fail-closed check when Figma MCP is absent

```bash
python3 ~/.free-pi/agent/skills/figma-via-opencode/scripts/delegate_figma.py \
  --cwd /tmp/opencode/figma-delegate \
  --task "Do nothing; this should fail closed until Figma MCP is connected."
```

Result: `exit=2`, no OpenCode model call sent, structured JSON includes
`status: "blocked"`, `error: "figma_mcp_not_configured_or_not_connected"`,
`figma_mcp.connected: false`, model `opencode-go/deepseek-v4.1-flash`. Saved
at `/tmp/opencode/figma-delegate-preflight.json`.

### 3.5 Figma-specific task submitted through the wrapper (transport diagnostic)

The wrapper was invoked with `--allow-missing-figma` only to exercise the
delegation transport and get OpenCode's own structured report on its Figma
tool availability (no file writes, scratch cwd `/tmp/opencode/figma-delegate`):

```bash
python3 ~/.free-pi/agent/skills/figma-via-opencode/scripts/delegate_figma.py \
  --cwd /tmp/opencode/figma-delegate --allow-missing-figma --timeout 180 \
  --raw-out /tmp/opencode/figma-delegate-probe.jsonl \
  --task "Capability probe (read-only, no file or design modifications): determine whether a Figma MCP server is configured/connected to this OpenCode session and list any Figma-specific MCP tools available to you. ..."
```

Result: `exit=0`, `duration_ms=16983`, session
`ses_d65f2d60fffeDDrzPUMNE6BRzZ`, 7 JSONL events (2 `tool_use`, 2
`step_start`, 2 `step_finish`, 1 `text`), `cost: 0.0`,
`result_json_valid: true`, parsed result `status: "blocked"`,
`edits_made: false`. OpenCode's own evidence:

- tool-catalog search for `figma` and namespace `figma` returned zero tools;
- `opencode mcp list` output inside the delegated session: `✓ stitch connected`;
- no Figma MCP server is configured or connected; no Figma designs read or
  modified.

Structured envelope: `/tmp/opencode/figma-delegate-probe.json`; raw JSONL:
`/tmp/opencode/figma-delegate-probe.jsonl`.

Custom agent config was also validated against FreePi's external-agent schema
(valid id, absolute executable command, argv-only args with `{prompt}`, no
`--dir`, `canModify` boolean, timeout in range); the wrapper invocation above
used the same OpenCode argv shape as `opencode-figma`.

## 4. Figma capabilities and limitations

### Verified locally

- **No Figma capability (read or edit) is verified through OpenCode**, because
  OpenCode has no Figma MCP configured/authenticated and no owner-authorized
  test file URL/key exists on this host. The delegated OpenCode session
  confirmed zero Figma tools.
- Available design MCP in OpenCode is Google Stitch (18 tools), not Figma; it
  was not substituted for Figma.
- No credential extraction/copying, no unofficial auth, no paid purchases.

### Documented Figma remote MCP surface (official docs checked 2026-12-21; not verified locally)

- Figma MCP catalog lists **OpenCode** as a supported client (remote and local
  servers; read and write access). Remote endpoint:
  `https://mcp.figma.com/mcp`, OAuth sign-in with the existing Figma account.
- Read tools include `whoami`, `get_design_context`, `get_metadata`,
  `get_screenshot`, `get_variable_defs`, `get_comments`, `download_assets`,
  `search_design_system`, etc.
- Write tools include `use_figma` (create/edit/delete/inspect Figma Design,
  FigJam, Slides content), `create_new_file`, `upload_assets`,
  `save_file_version`, etc.
- **Plan limits**:
  - Starter (Free) / View / Collab seats: up to **20 reading MCP tool calls
    per month**.
  - Canvas writing (`use_figma`) requires a **Professional, Education,
    Organization, or Enterprise plan**, edit access to the file, and a
    supported MCP client. On the existing Figma Free (Starter) account,
    design-editing via MCP is therefore expected to be unavailable; no plan
    change or purchase was attempted.
  - Some tools consume Figma AI credits (`generate_image`,
    `generate_vector_illustration`, Figma Make prompts); existing allowance
    only — no credits purchased.
  - Tool responses are capped (up to 48,000 UTF-8 bytes per call), fonts must
    be uploaded to the Figma account, and `use_figma` cannot add new images
    directly (use `upload_assets`/`generate_image`).
- Sources:
  - https://www.figma.com/mcp-catalog (OpenCode listed, read/write)
  - https://developers.figma.com/docs/figma-mcp-server/remote-server-installation/
  - https://developers.figma.com/docs/figma-mcp-server/tools-and-prompts/
  - https://developers.figma.com/docs/figma-mcp-server/write-to-canvas/
  - https://developers.figma.com/docs/figma-mcp-server/rate-limits-access/

## 5. Blockers and owner action required

1. **No existing Figma MCP connection was found in OpenCode to reuse.** Owner
   must connect/authorize Figma MCP in OpenCode using official catalog OAuth
   with the existing Figma Free account (or point to the existing
   authenticated connection if one exists elsewhere). After authorization,
   `opencode mcp list` must show `figma` connected. No credentials should be
   pasted into chat or repo.
2. **Authorized test file missing.** Provide the URL/key of one Figma Design
   file in the account authorized for verification (prefer a duplicate/
   disposable file for any write test). Read test plan once connected:
   `whoami`, `get_metadata`/`get_screenshot` on that file. Edit test plan:
   only if the account's plan permits `use_figma` and only after explicit
   owner approval on an authorized test file.
3. **Free-plan canvas-edit limitation.** Official docs require a paid plan for
   `use_figma`; the Free Starter account can only expect up to 20 read calls/
   month. No purchase/upgrade is authorized; owner must decide whether
   read-only Figma review is sufficient or explicitly approve any plan change.
4. **Restart FreePi** to load the new global skill, then use
   `figma-via-opencode` / `delegate_external_agent(agent="opencode-figma", ...)`.

No design phase work has started. Awaiting owner approval and Figma MCP
authorization/test-file details.

## Addendum — OpenCode Figma MCP added (owner-directed, 2026-12-21)

- Ran `opencode mcp add figma --url https://mcp.figma.com/mcp --global`.
  Result: `MCP server "figma" added to /home/ubuntu/.config/opencode/opencode.json`.
  Existing `stitch` server config was preserved by the CLI.
- `opencode mcp list` now reports:
  - `⚠ figma   needs authentication`
  - `✓ stitch  connected`
- Official OAuth flow (`opencode mcp auth figma`) was started; Figma issued an
  authorization URL (no HTTP 403), confirming OpenCode's catalog-client OAuth
  start works. Completion requires owner approval in a browser that can reach
  the VPS localhost callback (or SSH port forwarding). No credentials were
  copied or printed.
- Until authentication completes, the `figma-via-opencode` wrapper and skill
  remain fail-closed on `figma needs authentication`.
