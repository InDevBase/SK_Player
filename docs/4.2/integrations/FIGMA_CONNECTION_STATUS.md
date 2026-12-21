# Figma ↔ FreePi Connection Status (SK Player 4.2 paused)

Date: 2026-12-21
Scope: connect Figma (existing Free account) to the FreePi environment using official methods only.
No application code changed; SK Player 4.2 development paused.

## 1. Root cause of the earlier HTTP 403

Reproduced 2026-12-21 against the endpoint advertised by Figma's OAuth discovery
(`~/.free-pi/agent/mcp-auth.json` → `https://api.figma.com/v1/oauth/mcp/register`):

```
POST https://api.figma.com/v1/oauth/mcp/register  → HTTP 403 Forbidden
```

Official docs (https://developers.figma.com/docs/figma-mcp-server/remote-server-installation/):

> Only clients listed in the Figma MCP catalog, such as VS Code, Cursor, and Claude Code,
> can connect to the Figma MCP server. If you're a developer who wants to connect a new MCP
> client, join the waitlist.

FreePi (`free-pi-cli`, OAuth client name sent during dynamic client registration) is not in
the catalog, so Figma rejects its dynamic client registration with 403. This is a Figma
client allowlist decision, not a FreePi bug and not a missing token.

## 2. Official authentication methods checked

| Method | Official? | Works for Free plan? | Works for FreePi? |
|---|---|---|---|
| Remote MCP server `https://mcp.figma.com/mcp` + OAuth | Yes | Yes (Starter seat: up to 20 MCP tool calls/month) | **No** — only MCP-catalog clients may connect; FreePi is not listed |
| Remote MCP with personal access token (PAT) in header | **No** — Figma Support states MCP does not accept PATs; probing `/mcp` with no/invalid auth returns 401 `WWW-Authenticate: Bearer` | — | No (and would be a bypass) |
| Desktop MCP server `http://127.0.0.1:3845/mcp` | Yes | **No** — requires Figma desktop app + Dev/Full seat on Professional/Education/Organization/Government/Enterprise plan; no canvas writes | No (no desktop app on VPS; paid plan not allowed) |
| REST API + Personal Access Token (`X-Figma-Token`) | Yes — recommended by Figma docs for scripts/local tooling on your own account | **Yes** | **Yes** — FreePi can call `https://api.figma.com/v1/...` directly |
| REST API + own OAuth app (`figma.com/developers/apps`) | Yes (for the REST API; draft/private apps usable on own account) | Yes, but requires client id/secret and a callback endpoint | Possible fallback, more setup than PAT |
| Plan access token | Yes | No | No (Organization/Enterprise plans only) |

Sources:
- Remote MCP setup / catalog rule: https://developers.figma.com/docs/figma-mcp-server/remote-server-installation/
- Desktop server requirements: https://developers.figma.com/docs/figma-mcp-server/local-server-installation/
- Plans, access, rate limits: https://developers.figma.com/docs/figma-mcp-server/rate-limits-access/
- REST auth: https://developers.figma.com/docs/rest-api/authentication/
- Personal access tokens: https://developers.figma.com/docs/rest-api/personal-access-tokens/
- Scopes: https://developers.figma.com/docs/rest-api/scopes/
- MCP catalog: https://www.figma.com/mcp-catalog
- New-client waitlist (from docs): https://form.asana.com/?k=kBG-ejRQTdY8x_H6a4vM3Q&d=10497086658021

Supported remote-MCP OAuth clients (Figma catalog): Claude, Claude Code, ChatGPT, Codex by
OpenAI, Cursor, Xcode, VS Code, Kiro, Grok, Google Antigravity, GitHub Copilot CLI, Notion,
Slack, Devin, Replit, Warp, Factory, Augment, OpenCode, Amp, Mistral, Linear, ClickUp,
Android Studio, and others. **FreePi is not among them.**

Local client state on this VPS:
- Claude Code 2.1.334: has a `claude.ai Figma` connector marked connected, but the CLI is
  blocked by Anthropic subscription billing and uses Anthropic's proxy, so it cannot be used.
- Codex CLI 0.174.0: official catalog client, installed, `codex mcp list` → "No MCP servers
  configured yet", not logged in. Connecting it would give Figma access to Codex, not to
  FreePi; using it as a bridge was not attempted (would also require explicit owner request).
- FreePi MCP entry `figma` in `~/.free-pi/agent/mcp.json` remains `needs sign-in`.

## 3. Current status: BLOCKED — owner action required

No Figma credentials exist on this host (no `FIGMA_*` env vars, no token files). The Figma
REST API is reachable (`GET https://api.figma.com/v1/me` without credentials → 401
`Missing credentials`), so the only missing piece is an owner-issued credential.

### Official owner steps (Figma Free account, no purchase)

1. Sign in to the existing Figma Free account and open:
   **https://www.figma.com/settings** → **Security** tab → **Personal access tokens** →
   **Generate new token**.
   (Docs: https://developers.figma.com/docs/rest-api/personal-access-tokens/)
2. Scopes to grant (least privilege for verification):
   - `current_user:read`
   - `file_content:read`
   - `file_comments:read`
   - `file_comments:write`
   - `file_dev_resources:read`
   - `file_dev_resources:write`
3. Copy the token once and save it on this VPS **outside the repository** and outside chat:

   ```bash
   mkdir -p ~/.config/figma && chmod 700 ~/.config/figma
   umask 077 && cat > ~/.config/figma/token    # paste token, press Ctrl-D
   ```

   (Alternative: `export FIGMA_PAT=...` in your own shell.)
4. Provide the URL of one Figma Design file in the account that should be used for the
   verification read/write test (format `https://www.figma.com/design/<file_key>/...`).

### Verification plan once the token + file URL exist (will be run on owner approval)

- `GET /v1/me` — confirms the token belongs to the Free account.
- `GET /v1/files/:key?depth=1` (or `/nodes`) — confirms read access to the authorized design file.
- `GET /v1/files/:key/comments` — confirms comment read.
- `POST /v1/files/:key/comments` then `DELETE /v1/files/:key/comments/:id` — confirms write to canvas-adjacent data (comment) without leaving residue.
- `GET /v1/files/:key/dev_resources` (and optionally a create/delete pair) — confirms dev-resource write.

Expected read/write limits on the Free plan via REST: file content/comments/dev-resources
read and comments/dev-resources write are available; variables read/write (`file_variables:*`)
require Enterprise, and team/library/analytics write scopes are not available on Free.

## 4. Not done / explicitly out of bounds

- No unofficial authentication bypass attempted (no borrowed OAuth client IDs, no extracted
  tokens from other clients, no unofficial third-party Figma MCP servers).
- No paid plan, subscription, or credit purchase.
- No SK Player 4.2 changes, no UI redesign, no application code modifications.
