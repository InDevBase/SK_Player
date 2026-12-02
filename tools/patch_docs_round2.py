import io

p = 'WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()
anchor = "## Session 13 — P3 lifecycle hardening + persistent queue"
block = """## Session 14 — full-program audit round 1 (integration remediation)

Branch `feat/p3-background-playback`. `main` (`2d60862`) and the 3.5 baseline are
untouched; PR #10 and PR #11 remain open and unmerged.

### Remaining-task inventory used for this round

Ordered by risk, from a code read (not from previous reports):
1. service destruction creating a player, 2. private preferences in cloud backup,
3. competing next/previous, 4. queue vs engine timeline divergence, 5. repeat-mode
numbering, 6. stale-event handling, 7. sanitised notification metadata, 8. decoder
selection evidence, 9. ASS/SSA rendering, 10. audio delay clock, 11. thumbnails,
12. performance measurement, 13. dependency CVE scan, 14. signing identity.

Items 1–5 and 7 were actionable **now** and are fixed in this round; 6 was already
covered by the generation/media-id checks from session 13. Items 8–14 stay listed
below with their blockers.

### Defects found and fixed (audit round 1)

| ID | Severity | File / function | Root cause | Fix | Verification |
|---|---|---|---|---|---|
| R2-01 | Critical | `service/PlaybackService.kt` `onDestroy` | called `PlaybackEngineHolder.get(this)`, which **creates a new player while the service is being destroyed** | use `peek()?.release()`; a missing engine is a no-op | build + review |
| R2-02 | High (privacy) | `res/xml/backup_rules.xml`, `data_extraction_rules.xml` | `sk_player_queue` (raw media URIs), `sk_player_sync` and `sk_player_ab_repeat` (per-media keys) were **not excluded from cloud backup / device transfer** | all three excluded in both rule sets | review + manifest check |
| R2-03 | High | `ui/PlayerScreen.kt` More menu | two independent next/previous paths (library callback and queue manager) could both act | single rule `PlaybackNavigation.decide(queueSize, engineSize, hasCallback)`; queue wins whenever the engine timeline holds the queue | 2 tests |
| R2-04 | High | `playback/PlaybackQueueManager.kt` + `replaceMedia` | loading one item directly left a **one-item engine timeline behind a multi-item queue**, so next/previous acted on the wrong list | new `playAt(index)`; every load of a queued video goes through the queue, keeping timeline and queue identical | review + tests |
| R2-05 | High | `playback/PlaylistQueue.kt` | the queue used `1 = repeat all, 2 = repeat one` while Media3 uses `1 = ONE, 2 = ALL`, so **"repeat all" behaved as "repeat one"** | policy now uses Media3's numbering (`REPEAT_OFF/ONE/ALL`), removing the translation layer entirely | 3 tests (one of which failed first, exposing the bug) |
| R2-06 | Medium | `ui/PlayerScreen.kt` settings sheet | repeat labels/order were a third hard-coded copy | labels and order come from `PlaybackNavigation.repeatModes`/`repeatLabel` | tests |
| R2-07 | Medium | `playback/MediaItems.kt` | display titles are the notification metadata; the earlier fallback could surface a content id | pure string derivation (query/fragment/user-info stripped, never the media id) | 1 test |

Two tests had to be corrected because they encoded the wrong repeat numbering
(R2-05). Both were demonstrably incorrect against `Player.REPEAT_MODE_*`, and the
correction is recorded here as required.

### Verification (real output)

- **270 tests, 0 failures** (262 preserved + 8 new `P3AuditRoundTwoTest`).
- lint **0 errors, 0 warnings**.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-audit-round2.log`).
- Debug APK 20,568,451 B `5d31b8e5…`; release unsigned 14,566,512 B `44248481…`;
  androidTest unchanged 1,061,289 B.
- Secret scan clean; no new dependency, no new permission in this round.

### Still open (with the reason, not hidden)

- **ASS/SSA full rendering** — needs libass (native, NDK/ARM64). Not buildable in this
  container; a GitHub Actions NDK job is the documented path, and the licence (ISC) is
  approved in `docs/LICENSE_COMPATIBILITY.md`.
- **Genuine software decoder selection** — `DecoderPolicy.selectionOrder` exists and is
  tested; wiring it into `MediaCodecSelector.PREFER_SOFTWARE` needs a device to prove the
  two-decoder path (checklist B-12).
- **Dependency CVE scan** — no offline advisory database and no scanner in the image; CI
  workflow is the path (`docs/SECURITY_AUDIT.md` §dependencies).
- **Signing identity (BUG18)** — the 3.4 key does not exist; unchanged.
- **Measured performance** — no device/emulator, so no numbers are claimed.
- **All runtime acceptance** — notification, lock screen, screen-off, lip-sync, EQ,
  thumbnails, queue behaviour on device: BLOCKED.

"""
assert anchor in s
s = s.replace(anchor, block + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('WORK_PROGRESS updated')
