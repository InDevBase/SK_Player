# SK Player 4.2 — Phase 2 status (paused at owner input)

Branch: `develop/4.2`, base RC1 checkpoint `4dd19c0`, tag `v4.2.0-rc1` (unchanged).
Protected refs unchanged: `main` `2d60862`, `develop/4.1` `6b441ac`, `release/3.5.1-playstore`
`b9f21a2`, `feat/4.1-monetization` `65ad6aa`. No purchase of credits; no credentials read or
exposed; no redesign implemented.

## 1. Emuly — COMPLETED (integration verified; phone stopped after Android 16 testing)

| item | status |
|---|---|
| key file `~/.config/emuly/key` | present, mode 600 (key never shown) |
| device sign-in | approved; fresh code `DGDE-6442`; key stored after approval |
| account (`GET /v1/me`) | GitHub login `InDevBase` |
| free allowance (`GET /v1/usage`) | **120 core-hours/month** allowance; **20.90 used before phone start**, **21.03 used after start**; ~**24.74 wall-hours left at 4 cores** (`hours_left_at_current_rate`); estimate, no purchase |
| phone | existing `phone-vivid-whale` started (stopped → running), `device_preset=generic`, **Android 16 / API 36**, 720×1440 @ 320 dpi |
| state | `running`, `android_state=ready`, idle stop at `2026-12-20T13:23:15Z` (40 min idle timeout) |
| browser link | https://emuly.xyz/app/phones/phone-vivid-whale |
| ADB over Emuly | verified: `/adb` shell, getprop, wm, dumpsys; `emuly.mjs` downloaded and used |
| RC1 APK | installed from `artifacts/4.2/release-rc1/sk-player-4.2-rc.1.apk` via `emuly.mjs install -r` → `stage=succeeded`, `packageId=com.skplayer.app.preview`, versionCode 28, sha256 matches `00b9bcbf…3103` |
| app launch / screenshot / UI tree | verified: opened MainActivity; fresh install shows the Storage access permission screen; screenshot and `/ui` tree saved in `research/4.2-evidence/phase2/emuly/` (Android 16) |
| evidence | `research/4.2-evidence/phase2/emuly/connectivity.txt`, `install-rc1.txt`, `open-app.json`, `01-player-or-library.png`, `01-ui.json` |
| Android 16 regression | **completed** on phone `phone-vivid-whale` (API 36, 720×1440): permissions, library, playback, gestures, all 19 dialogs, PiP auto-enter, background playback + notification actions, share/rename/delete. Full table: `ANDROID16_REGRESSION.md`; evidence in `research/4.2-evidence/phase2/emuly/android16/` |
| phone state after tests | **stopped** (`state=stopped`, `android_state=idle`, `wait.done=true`); final usage **25.80 / 120 core-hours** (~94.2 remaining; no purchase) |

**Exact blocker:** Emuly requires the owner to open the device-approval link on their own
computer and approve it with their GitHub account. The VPS has no interactive browser and no
approved key; the one-time link expired before approval.

**Required owner action:** say when ready for a fresh link, open it on your own computer and
approve; then the agent exchanges the device code for a key and stores it with mode 600. No
password or GitHub token is ever given to the agent.

**Official authentication method:** Emuly device sign-in (RFC 8628):
`POST /v1/agent/device` → user opens `verification_uri_complete` and approves → poll
`POST /v1/agent/device/token` with `device_code` → save `key` in `~/.config/emuly/key`
(folder 700, file 600).

**Minimum setup commands (run only when the owner is ready to approve):**

```bash
# 1. start sign-in; print verification_uri_complete (do not print the device_code/key)
curl -sS -X POST https://emuly.xyz/v1/agent/device
# 2. owner opens the printed link on their own computer and approves it
# 3. exchange the device_code for the key (repeat every interval while pending)
curl -sS -X POST https://emuly.xyz/v1/agent/device/token \
  -H 'content-type: application/json' -d '{"device_code":"<device_code>"}'
# 4. store the returned key privately
mkdir -p ~/.config/emuly && chmod 700 ~/.config/emuly
( umask 077 && printf '%s' '<key>' > ~/.config/emuly/key )
# 5. after a key exists: create/ready a phone via the documented /v1/phones API
```

Both the local redroid emulator (Android 11) and the Emuly cloud phone (Android 16) are now available; see §3.

## 2. Figma — PENDING owner choice (no authentication retries performed)

Figma integration remains **not connected for FreePi**. As instructed, no further login attempts
were made in this turn; the blocker, owner options and official setup commands are recorded below
unchanged.

| item | status |
|---|---|
| `free-pi-cli mcp list` | `figma` added at `https://mcp.figma.com/mcp` (global `~/.free-pi/agent/mcp.json`), unauthenticated |
| FreePi `mcp login figma` | **failed**: `OAuth dynamic client registration failed with status 403: Forbidden` |
| Claude Code (`claude mcp list`) | Figma shows `✔ Connected` (claude.ai connector), but `claude -p` fails: *Claude Code can't use your Claude subscription … payment is past due … or use an Anthropic API key* |
| Codex CLI (`codex 0.174.0`) | installed, `codex login status`: **Not logged in** |
| Figma PAT / token in env/config | none found; remote MCP does not support PAT authentication (Figma support) |
| network reachability | `https://www.figma.com` 200, `https://mcp.figma.com/mcp` responds (405 on plain GET), `https://api.figma.com/v1/me` 401 without token |
| design files created/modified | none; no redesign implementation |

**Exact blocker:** Figma's remote MCP server only accepts OAuth clients listed in the Figma MCP
catalog; FreePi's dynamic client registration is rejected with 403. The catalog-listed client
already present (Claude Code) has a Figma connector but its Claude subscription is unavailable
for CLI use, and the other listed client (Codex CLI) is not signed in. No Figma personal access
token exists, and PAT auth is not supported by the remote MCP endpoint.

**Required owner action (one of):**
1. Sign in Codex CLI with the existing ChatGPT account and authorize Figma (`codex login`), then
   the agent can use Codex + Figma MCP through the official client; or
2. restore/enable Claude Code access for the existing account (or supply an Anthropic API key
   through a private channel — never in chat/repo); or
3. provide an official supported Figma client session/approval (VS Code / Cursor / Gemini CLI);
   or
4. confirm the fallback: prepare the three design concepts as import-ready SVG/PNG concept
   boards (and optionally Google Stitch projects, which are connected) for later Figma import
   without calling them Figma deliverables until an official client is authorized.

**Official authentication method:** OAuth 2.0 sign-in with the Figma account through a Figma MCP
catalog client (Claude Code, Codex, VS Code, Cursor, Gemini CLI) using the remote server
`https://mcp.figma.com/mcp` and clicking **Allow access**. Figma remote MCP does not support
personal access tokens.

**Minimum setup commands (official supported clients):**

```bash
# Option A — Codex CLI (official Figma catalog client; currently needs login)
codex mcp add figma --url https://mcp.figma.com/mcp
codex login                     # owner signs in with the existing ChatGPT account
codex mcp list                  # verify figma is listed

# Option B — Claude Code (Figma connector already reported connected; billing must allow CLI use)
claude mcp add --scope user --transport http figma https://mcp.figma.com/mcp
# then, inside an interactive Claude Code session: /mcp -> figma -> Authenticate -> Allow access

# For reference only — FreePi attempted and was rejected by Figma:
npx -y free-pi-cli@latest mcp add figma --url https://mcp.figma.com/mcp
npx -y free-pi-cli@latest mcp login figma   # -> 403 dynamic client registration Forbidden
```

No further Figma login attempts will be made while awaiting owner input.

## 3. Local Android emulator verification — PASSED (verified, evidence committed)

Existing redroid emulator (not Emuly) remains connected and is used for RC1 auditing:

| check | result |
|---|---|
| `adb devices -l` | `emulator-5554` and `localhost:5555` — `device`, `redroid11_arm64` (same device) |
| Android | 11 / API 30, 1080×1920 (420 dpi), `wm size` override landscape 1920×1080 works |
| RC1 APK install | `adb install -r artifacts/4.2/release-rc1/sk-player-4.2-rc.1.apk` → **Success** |
| package | `com.skplayer.app.preview`, versionName `4.1.0-preview`, versionCode 28 |
| screenshots | `adb exec-out screencap -p` works; Phase 2 captures in `research/4.2-evidence/phase2/library/screens/` |
| UI testing | real taps/typing/uiautomator trees work; `harness/phase2_ux_audit.sh` drives real UI |

## 4. RC1 Home & Library UI/UX audit — COMPLETED (findings awaiting owner approval)

Full report: `docs/4.2/PHASE2_UX_AUDIT.md` (verified findings F1–F12, evidence references).
Investigation of the resume-store mismatch and 61.36 % scrolling jank:
`docs/4.2/PHASE2_JANK_RESUME_INVESTIGATION.md` (reproducible probes, measurements, proposed
fixes; no app code changes applied). Expanded evidence: 18 local screenshots + 17 local UI trees
(`research/4.2-evidence/phase2/library/`), 34 Android 16 screenshots/UI JSON (`.../emuly/android16/`),
jank probe TSVs (`research/4.2-evidence/phase2/jank/`), resume mismatch evidence
(`research/4.2-evidence/phase2/resume-mismatch/`). No redesign implemented; waiting for owner
approval.

Evidence: `research/4.2-evidence/phase2/library/screens/` (18 PNG) and `.../trees/` (UI trees),
`harness/phase2_ux_audit.sh`.

Verified so far (device tree + source):

1. **Resume history split between 4.2 player and Library.** 4.2 playback writes
   `sk_player_p4.xml` keys (`pos:<uri>`, `dur:<uri>`), while the Library reads
   `PlaybackHistory`/`sk_positions.xml` (hashed `h_<sha256>` keys). After playing a file in the
   4.2 player, the Library shows no Continue-watching rail, no progress/“left” overlay, and no
   “Play from beginning” option (`sk_positions.xml` absent; `sk_player_p4.xml` has the position;
   home tree has no Continue watching). **Fix not applied** (pending owner direction / keep as
   Phase 2 fix candidate).
2. **Header subtitle truncation.** At 1080×1920 / 420 dpi the subtitle
   `3 folders · 25 videos · Newest first` renders ellipsized (`New…` visible) in screenshot
   `01-home-portrait.png`; the sort state is therefore unreadable in the header.
3. **Wrong version labelled in RC1.** Library Settings > About and Privacy dialog show
   `Version 4.1.0` (`Legal.VERSION = "4.1.0"`) although the preview/RC1 build is 4.2 line /
   versionName `4.1.0-preview`.
4. **Sub-48 dp touch target (source).** `ClipboardLinkCard` dismiss `IconButton` is explicitly
   `32.dp` in `LibraryScreen.kt` (below the 48 dp floor).
5. **Folder view hides sort/search/network actions.** In a folder the top bar keeps only Back +
   Settings, so the sort mode cannot be changed inside a folder despite the list honouring it.
6. **Settings sheet / About affordance.** On first open the About card is clipped at the bottom
   and the sheet has no visible drag handle (visual observation; sequential screenshots captured
   in `09-settings-sheet.png`, `09b-settings-bottom.png`); long-press hide is also undiscoverable
   (only via Folder options menu).
7. **Library large-scroll jank baseline: 61.36 %** (RC1 Phase 1 300-file stress). Source
   investigation points to per-row `PlaybackHistory.resumePoint()` SHA-256/SharedPreferences work
   on the composition thread (`VideoRow`, `ContinueWatchingCard`) plus unbounded per-row
   `VideoThumbnail` decode coroutines during fast flings (`LibraryScreen.kt`,
   `VideoThumbnail.kt`). **Fix not applied yet**; no design changes made.

All findings above are reported as audit results, not implemented. Three premium Home/Library
design concepts have **not** been created in Figma because the Figma integration is blocked; no
redesign implementation has started and owner approval will be required first.

## 5. Current branch state

No app code was changed in Phase 2 so far. Only Phase 2 audit harness/evidence and this status
document are committed to `develop/4.2`; `v4.2.0-rc1` and all stable branches are untouched.
