---
name: sk-touch-and-gesture-review
description: "Verify touch targets, hit routing, gesture semantics and chrome animation timing in the SK Player prototype, including the library re-entry path and the opt-in landscape seek pair. Use for interaction quality checks before a build is shown to the owner."
license: Project-internal, original SK Player 4.2 work.
compatibility: ADB container, prototype debug bridge, harness/apk_hit_test.sh.
metadata:
  version: "1.0"
---

# Touch and gesture review

## Method

1. Run `research/4.2-evidence/harness/apk_hit_test.sh`. It uses press-release taps
   (`input swipe x y x y 80`), primes the first touch, and asserts through `SKSTATE` before/after
   values — a pass means the state changed as expected, not that a pixel moved.
2. Add a case for every interaction you touch: play toggle, lock, unlock, seek pair hidden and
   opt-in, seek forward, overflow, chrome toggle, back to library, re-entry, portrait sanity.
3. Measure gesture latency when it matters: `adb shell dumpsys gfxinfo com.skplayer.demo42`
   before/after a tap run, and compare `Janky frames` as a relative signal.

## Acceptance

- Every control ≥ 48 x 48 dp of touch area (transport slots are 56.8 x 46 dp inside a 46 dp band;
  horizontal size is the binding constraint — do not shrink below 44 dp).
- A tap in an empty part of a band must not toggle the chrome accidentally.
- Gestures keep their axis once decided; a second finger cancels a one-finger gesture.
- Chrome fade: 220 ms; verify mid-flight by capturing at ~90 ms and ~200 ms and comparing band
  brightness against the settled and hidden states.
- Re-entry: Back → library → open a clip → tap play must toggle. A dead surface here is a P0.
