# DeepSeek development report — SK Player 4.2 feature round

Dev model: **`deepseek-v4.1-flash`** through provider `free-pi` (owner's free allowance; no paid
model was used, and no automatic fallback to a different provider was made).
Reviewer model candidate: `glm-5.2-highspeed` — resolvable by id, but the SDK prompt failed with
`No API key found for undefined`; see `GLM_AUDIT_FINDINGS.md` for the fallback that was used.

## What this model actually did

1. Read the existing prototype source (16 Kotlin files) and the production app layout, and mapped
   every missing feature area to a concrete file change before writing code.
2. Implemented the four owner-named gaps: **Picture-in-Picture**, **Sound Boost** (real
   `LoudnessEnhancer`), the **equalizer**, and honest menu entries.
3. Found and fixed five real defects that would have made the features look present but do nothing
   (see `AUTONOMOUS_WORK_PROGRESS.md` §"Defects found and fixed"), the most serious being the audio
   session id never being attached, which silently disabled both audio features.
4. Extracted the pure rules into testable objects (`PipPolicy`, `SuperBoost`, equalizer range) and
   added five unit tests on top of the thirteen existing ones.
5. Produced device evidence for every new feature instead of relying on "it compiles":
   screenshots, a log excerpt with the effect's read-back value, and two videos.

## Decisions and why

| decision | alternative rejected | reason |
|---|---|---|
| `android.media.audiofx.LoudnessEnhancer` on the player session | re-encode or pre-amplify the media | the platform effect is the only way to amplify *live* playback without touching the file or lying about the value |
| cap at **+6 dB**, warn at **+4 dB**, opt-in required | free 0–20 dB slider | a 20 dB boost clips on almost any content; a warning is not enough for a destructive default |
| equalizer bound to the real session, presets read from the device | a fixed list of preset names | the device decides which presets exist; hard-coded names can be wrong |
| PiP policy as a pure object | inline conditionals in the activity | the rule ("playing, in the player, not locked") is testable and cannot drift from the code |
| unsupported rows say **why** | keep a spec panel that looks like a control | the owner explicitly rejected controls that do nothing |
| keep the demo library as a launcher | rebuild the library inside the prototype | the approved library design must not change |

## Honest limits of this report

- No physical device: PiP lifecycle, Doze, BT routing and real decode pacing are unverified.
- Two-finger pinch cannot be injected over adb; it is exercised through debug commands only.
- `look_at_image` returned HTTP 403 in this environment, so no screenshot was judged by eye;
  every visual claim here is a measured bound, band mean or pixel delta.
- The GLM reviewer could not run as an automated step; the audit trail is the local protocol in
  `GLM_AUDIT_FINDINGS.md`, not a second model's output.

## Numbers

| metric | before this round | after |
|---|---|---|
| prototype unit tests | 13 | **18** |
| device hit tests | 12/12 | **12/12** |
| portrait audit | 29/29 | **29/29** |
| landscape audit | 14/14 | pending re-run after the build |
| working feature rows | 30 | **38** |
| rows that pretend to work | 3 | **0** |
