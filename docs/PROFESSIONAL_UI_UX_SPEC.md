# SK PLAYER 4.0 — PROFESSIONAL UI/UX SPEC

Goal: a user coming from six years of MX Player can use SK Player without
relearning anything, while the visual identity stays unmistakably SK Player.
No MX Player asset, icon, string or colour is used.

## 1. Layout (landscape player)

```
┌──────────────────────────────────────────────────────────────┐
│ ←   logo  Title                         CC   ⚙   ⋮          │  top bar: back, identity, subtitles, settings, overflow
│                                                              │
│                          ▶ / ❚❚                              │  centre: visible only when paused & chrome hidden
│                                                              │
│  00:12 ━━━━━━━━━●━━━━━━━━━━━━━━ 01:47:03   ← seek row         │
│  🔒  ⏮  ↺10   ▶   ↻10  ⏭   ⧉  ⛶          ← transport row      │
└──────────────────────────────────────────────────────────────┘
```

Rules (all inherited from the audited 3.5 implementation):

1. Exactly **one** play/pause is visible at any time. The centre button appears
   only while the transport row is hidden.
2. The transport row is computed from the width actually available:
   - ≥ 456 dp: lock, previous, −10 s, play, +10 s, next, PiP, aspect.
   - 264–455 dp: lock, −10 s, play, +10 s, overflow (prev/next/PiP/aspect).
   - < 264 dp: play + overflow.
   Every target ≥ 48 dp.
3. Top bar: back, SK logo, title (1 line, ellipsis) + metadata, subtitles,
   settings, overflow. Long names never push controls away.
4. Controls sit on a dark gradient so they stay legible on bright and dark video.
5. Subtitles render above the transport row (`bottomPaddingFraction ≈ 0.16`).

## 2. Gesture map (MX-familiar)

| Gesture | Zone | Action | Feedback |
|---|---|---|---|
| Single tap | anywhere | toggle controls | fade in/out |
| Double tap | left third | −10 s (or −5 s preference) | side badge "-10s" |
| Double tap | right third | +10 s | side badge "+10s" |
| Double tap | centre | play / pause | centre button |
| Vertical drag | left third | brightness (up = brighter) | vertical HUD |
| Vertical drag | right third | volume (up = louder) | vertical HUD + mute icon |
| Vertical drag | centre | **inert** (never speed) | none |
| Horizontal drag | anywhere | seek within a bounded ±90 s window | time preview + delta |
| Long press | anywhere | temporary 2× speed, restores on release | "2× speed" badge |
| Pinch | two fingers | zoom 1–4×, pan when zoomed | none |
| Tap while locked | anywhere | reveal unlock | lock button, auto-hides in 4 s |

Constraints: double taps must be within the same zone **and** within 48 dp in
both axes; a long-press release is never treated as a tap; gestures never fire
through a dialog, sheet, menu, lock or error overlay.

## 3. Lock

- Lock hides all chrome and disables every control gesture.
- A single tap shows one 68 dp unlock button; it never disappears instantly.
- System Back does not leave playback while locked.
- Zoom/pan survive locking.

## 4. States

| Element | Default | Pressed | Active | Disabled | Selected |
|---|---|---|---|---|---|
| Icon button | 40 % panel fill | ripple | accent fill | 40 % alpha + no ripple | accent fill + `stateDescription="On"` |
| Pills | outline | ripple | — | — | accent fill + check |
| Rows | panel | ripple | — | — | check icon |

## 5. Visual system

- Palette: navy `#060D18`, panel `#0D1A2B`, blue `#1768F5`, cyan `#43B5FF`,
  text `#F7FBFF`. Contrast ≥ 4.5:1 for text, ≥ 3:1 for icons.
- Typography: system font; 9 sp minimum for control labels; tabular figures for
  time.
- Corner radii: 10/16/24 dp; pills 50 %.
- Elevation via fills, not shadows (matches the current look).

## 6. Accessibility

- Every icon has a content description; every toggle exposes its state.
- Seek bar exposes range plus `setProgress` and 10 s step actions.
- All controls reachable with TalkBack in logical order; the lock screen never
  traps focus.
- Text scales with the system font size; panels scroll.
- No state is communicated by colour alone.

## 7. 4.0 additions (phased)

| Feature | Placement |
|---|---|
| Thumbnail seek preview | above the seek bar, 16:9 bubble |
| A-B repeat | overflow menu + markers on the seek bar |
| Playlist | overflow → queue sheet; next/prev in the deck |
| Subtitle styling | settings sheet → Subtitles |
| Audio equalizer | settings sheet → Audio |
| Audio/subtitle sync | settings sheet steppers (±50 ms … ±5 s) |
| Background playback | explicit toggle when leaving the app |
| MediaSession | system notification / lockscreen, no separate UI |

## 8. Out of scope for the design

Ads, upsells, account prompts, cloud rows, "recommended" content, social
sharing feeds. The player is a tool, not a storefront.

## 9. UX acceptance tests (per release)

1. On a 320 dp wide window, the deck fits and every button is ≥ 48 dp.
2. A six-year MX user can play, pause, seek, change volume/brightness and lock
   without instruction (usability walkthrough).
3. Double tap left then quickly right performs two single seeks, not a
   left-seek at the wrong position.
4. Long-press 2× then release never toggles the controls.
5. With subtitles on, text is never covered by the transport row while visible.
6. TalkBack can play, pause, seek and unlock.
7. Lock + Back never exits playback.
