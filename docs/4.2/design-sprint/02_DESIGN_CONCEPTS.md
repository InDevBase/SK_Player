# Phase 2 — Three Distinct, Original UI/UX Design Concepts

Every concept below was designed from first principles for **SK Player 4.2** — studying modern media-player ergonomics (Apple TV+, Infuse, IINA, VLC 4, YouTube/Netflix mobile conventions) without copying any proprietary interface.

- **Realistic cinema photography** is used on every screen (zero synthetic colour bars).
- **All 9 required surfaces** are designed and visually represented across **4 high-resolution 16:9 boards per concept (12 boards total)**:
  1. Home & Video Library
  2. Portrait & Landscape Playback
  3. Audio & Subtitle Selection (including persisted Tamil track & disabled subtitles)
  4. Decoder Settings (truthful HW/SW video & audio readback)
  5. Playback Speed & Aspect Ratio
  6. Playlist & Picture-in-Picture (PiP)
  7. Gesture Feedback & Screen Lock
  8. Light & Dark Appearance
  9. Premium Features & Settings
- **Note on AI Concept Renders:** 11 of 12 boards were generated with Nano Banana (`gemini-nano-banana-3`) and Concept 3 Board 1 was rendered programmatically in 2× supersampled Pillow compositing real cinematic film stills after the image model hit its temporary 429 quota. A handful of tiny sub-labels inside multi-phone concept boards contain minor image-model micro-text artifacts; actual Compose implementation will render exact localized Android strings and typography tokens defined in [04_ENGINEERING_FEASIBILITY_AND_DESIGN_SYSTEM.md](./04_ENGINEERING_FEASIBILITY_AND_DESIGN_SYSTEM.md).

---

## Concept 1 — Cinematic Minimal ("Obsidian Cinema")

### Design Philosophy
**Maximum immersion, minimum chrome.** Video occupies >95% of the viewport. Controls live on weightless, borderless edge scrims with razor-sharp typography, generous whitespace, and electric **SK Cyan (`#38BDF8`)** reserved strictly for active state and scrub progress. Zero heavy boxed pill walls, zero floating grey boxes blocking the center of the film.

### Key Experience Innovations
- **Home & Library (Dark + Light):** Deep Obsidian (`#0B0F14`) and crisp Alabaster Light (`#F8FAFC`) parity. Introduces a calm **"Continue Watching"** widescreen cinema hero card above clean 2-column folder cards with subtle count badges (eliminating the giant dark 3-dot blob).
- **Landscape Playback:** Borderless top edge (`←`, Title + quiet `1080p · HEVC · HW` metadata on left; only `PiP`, `Lock`, `⋮` on right); weightless center transport (`-10s`, `Pause`, `+10s`); thin cyan scrubber expanding smoothly on touch; calm borderless single-row bottom strip (`Audio · Tamil`, `Subs · Off`, `1.0×`, `Fit`, `Rotate`) — eliminating the 7-pill wall completely.
- **Portrait Playback:** Centered cinema frame inside a calm obsidian theatre canvas with lower thumb-zone scrubber, soft cyan-glow Play/Pause hero, and minimal 5-action utility row.
- **Panels (Audio, Subtitles, Decoder, Speed, Aspect, Playlist, Settings):** In landscape, a single unified **translucent right-hand side sheet (`320 dp`)** with top tabs (`Audio | Subs | Decoder | Settings` or `Speed | Aspect`) keeps the movie visible and playing on the left while switching Tamil audio, adjusting subtitles, or inspecting HW/SW decoders. In portrait, rounded frosted **bottom sheets** sit cleanly in thumb reach.
- **Gestures & Screen Lock:** Whisper-thin translucent edge Brightness (`72%`) and Volume (`64%`) rails, top-center Seek delta badge (`51:40 / 2:55:00  +0:24`), and an ultra-minimal bottom-left `Unlock` pill when locked.
- **Appearance & Premium:** Uniform-height theme grid (`Ocean Blue`, `Emerald`, `Midnight AMOLED`, `Obsidian Gold` — zero internal `"B2 Blue"`/`"Approved default"` jargon), live cinema player preview, dedicated App Icon picker, and a clean Lifetime Premium screen with visual StreamBoost Pro disk-cache meter (`14 / 64 MiB`) and segmented limit chips (`16 | 32 | 64 | 128 MiB`).

### Visual Boards (Concept 1)

**Board 1.1 — Home, Video Library, Light & Dark Appearance, Theme Studio & Premium**
![Concept 1 — Home, Library, Light & Dark Themes, Premium](./mockups/concept-1-cinematic-minimal/01-home-library-themes-premium.jpg)

**Board 1.2 — Landscape Playback, Portrait Theatre Mode & Android 14 PiP**
![Concept 1 — Landscape, Portrait & PiP](./mockups/concept-1-cinematic-minimal/02-playback-portrait-landscape-pip.jpg)

**Board 1.3 — Audio Tracks (Tamil Persisted), Subtitles, Decoder & Player Settings**
![Concept 1 — Audio, Subtitles, Decoder & Settings](./mockups/concept-1-cinematic-minimal/03-audio-subtitles-decoder-settings.jpg)

**Board 1.4 — Gesture HUDs, Screen Lock, Playback Speed, Aspect Ratio & Playlist**
![Concept 1 — Gestures, Lock, Speed, Aspect & Playlist](./mockups/concept-1-cinematic-minimal/04-gestures-lock-speed-aspect-playlist.jpg)

---

## Concept 2 — Premium Modern ("Aurora Glass Islands")

### Design Philosophy
**Sculpted, tactile, unmistakable ergonomics.** Inspired by modern frosted-glass spatial UIs and Material Expressive depth, controls float inside **translucent glass capsules ("islands")** comfortably inset from display cutouts, curved edges, and gesture navigation bars, using a signature **Sapphire-to-Cyan (`#3B82F6 → #22D3EE`)** gradient for primary actions.

### Key Experience Innovations
- **Home & Library (Dark + Light):** Deep Slate (`#0B111E`) and Airy Frost White (`#F4F7FB`) with elevated glass Continue Watching hero (`Resume` CTA pill), rounded cinema folder cards, and a floating glass bottom navigation pill (`Home`, `Network`, `Settings`).
- **Landscape Playback:** Two inset top glass capsules (Left: `←`, Title, queue counter; Right: tappable `HW` badge, `PiP`, `Settings`); frosted circular center transport with sapphire-cyan halo; floating rounded bottom glass dock separating actions into **3 balanced functional clusters** — Playback (`Lock`, `1×`) · Tracks (highlighted `Tamil` chip, `Subs`) · Display (`Queue`, `Fit`, `Rotate`).
- **Portrait Playback:** Floating top header capsule + two-tier frosted glass control card right inside the natural thumb arc (timeline, filled cyan Pause hero pill, segmented quick dock).
- **Panels (Audio, Subtitles, Decoder, Speed, Aspect, Playlist, Settings):** Tactile frosted glass **bottom sheets** in portrait and **right-anchored floating glass cards** in landscape — card-style selectable audio rows (`Tamil · 5.1`, `"Remembered for this video"`), segmented `Auto · HW | Software` decoder toggle, visual aspect-ratio tiles, and grouped glass settings cards.
- **Gestures & Screen Lock:** Glowing sapphire-cyan vertical Brightness/Volume glass pills, radial double-tap `+10s` ripple, floating Seek preview pill, and frosted `Unlock Screen` capsule.
- **Network & Premium:** Visual StreamBoost Pro cache ring/meter inside a frosted Network card and a flagship Lifetime Premium showcase featuring a 2×2 visual benefit card grid (`StreamBoost Pro`, `6 Studio Themes`, `Pro Gestures & EQ`, `Custom App Icons`).

### Visual Boards (Concept 2)

**Board 2.1 — Home, Video Library, Light & Dark Mode, Network StreamBoost & Premium**
![Concept 2 — Home, Library, Light & Dark, Network & Premium](./mockups/concept-2-premium-modern/01-home-library-themes-premium.jpg)

**Board 2.2 — Landscape Floating Islands, Portrait Thumb Card & Android 14 PiP**
![Concept 2 — Landscape, Portrait & PiP](./mockups/concept-2-premium-modern/02-playback-portrait-landscape-pip.jpg)

**Board 2.3 — Audio Tracks, Subtitles, Decoder Engine & Playback Settings**
![Concept 2 — Audio, Subtitles, Decoder & Settings](./mockups/concept-2-premium-modern/03-audio-subtitles-decoder-settings.jpg)

**Board 2.4 — Gesture HUDs, Screen Lock, Speed & Aspect Ratio, and Playlist**
![Concept 2 — Gestures, Lock, Speed, Aspect & Playlist](./mockups/concept-2-premium-modern/04-gestures-lock-speed-aspect-playlist.jpg)

---

## Concept 3 — Professional Power Player ("Studio Pro Deck")

### Design Philosophy
**Cinema-monitor precision meets calm negative space.** Crafted for serious local-media collectors and multilingual viewers who regularly switch Tamil/English/Hindi tracks, inspect codecs, tweak A/V sync or A-B repeat, and manage playlists. Matte architectural dark graphite (`#0D1015`) + Daylight Studio Light (`#F5F6F8`) with crisp hairline dividers, WCAG AAA-leaning contrast, and zero decorative bloat.

### Key Experience Innovations
- **Home & Library (Dark + Light):** Filterable library strip (`All | Recent | 4K | Multi-Audio | Folders`), compact **Resume Playback** card with inline format badges (`TA · 5.1`, `HW`, `HEVC · 1080p`), and crisp collection cards showing real technical badges (`4K · MULTI`, `TA · SRT`). Unifies Playback Defaults directly inside App Settings (`Default Decoder`, `Seek Step`, `Auto-Orientation`, `Audio Persistence`, `Background Audio`).
- **Landscape Playback:** Editorial top header with **directly tappable telemetry chips** right beside the title (`TA · 5.1` → Audio Tracks, `HW · 1080p` → Decoder) and clean right-hand icons (`PiP`, `Queue`, `Settings`); uncluttered center frame; full-width scrubber with floating scrub timecode bubble; **wide split bottom rail** (`Lock · 1.0× · Fit` left | generous open center | `Audio · Subs · Rotate` right).
- **Portrait Playback (Signature Split-Ergonomic Portrait Deck):** For `16:9` horizontal videos held in portrait, the cinema video plays completely unobstructed in the upper frame while the dark graphite deck below hosts Title, tappable chips (`TA · 5.1`, `Subs: Off`, `HW`, `PiP`), scrubber, transport, and a spacious `2×3` quick-action tile strip comfortably inside one-thumb reach (smoothly collapsing into a minimal transparent overlay for vertical `9:16` videos).
- **Panels (Audio, Subtitles, Decoder, Speed/A-B, Playlist, Settings):** Matte dark graphite **architectural side inspector** with thin left divider and tabbed header (`Audio | Subs | Decoder | Settings`): Audio panel includes an inline **Sound Boost** slider; Subs includes inline Size/Color/Lift/Timing; Decoder presents a clean spec table + Auto/SW priority cards; Speed integrates **A-B Repeat** (`Set A | Set B | Clear`) alongside Aspect/Zoom; Queue supports Loop One / Loop All / Shuffle and codec badges.
- **Gestures & Screen Lock:** Precision graduated Brightness/Volume telemetry gauges, compact top-center Seek timecode + `2× Hold Speed` badge, and a clean bottom-left `Unlock` pill.

### Visual Boards (Concept 3)

**Board 3.1 — Dark Power Library, Daylight Light Mode, StreamBoost Pro Telemetry & Unified Settings**
![Concept 3 — Home, Library, Light & Dark, Network & Unified Settings](./mockups/concept-3-power-player/01-home-library-themes-premium.png)

**Board 3.2 — Landscape Cinema Monitor, Split-Ergonomic Portrait Deck & Android 14 PiP**
![Concept 3 — Landscape, Split Portrait & PiP](./mockups/concept-3-power-player/02-playback-portrait-landscape-pip.jpg)

**Board 3.3 — Architectural Side Inspector (Audio, Subtitles, Decoder) & Settings Sheet**
![Concept 3 — Side Inspector & Settings](./mockups/concept-3-power-player/03-audio-subtitles-decoder-settings.jpg)

**Board 3.4 — Gesture Telemetry HUDs, Screen Lock, Speed/A-B/Aspect & Queue Inspector**
![Concept 3 — Gestures, Lock, Speed/A-B/Aspect & Queue](./mockups/concept-3-power-player/04-gestures-lock-speed-aspect-playlist.jpg)
