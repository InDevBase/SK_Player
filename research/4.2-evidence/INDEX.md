# Evidence index - MX Player 3.7.1 (com.mxtech.videoplayer.ad, versionCode 2001003591)

Captured on a redroid Android 11 arm64 container, 1080x1920 px, 420 dpi
(411 dp wide), status bar hidden by the app in immersive mode.
Every row is a file that exists in this directory. `hierarchy` = full
`dumpsys activity top -a` view tree parsed to absolute bounds;
`a11y` = uiautomator dump.

| # | capture | what it establishes | sha256/16 | hierarchy | a11y |
|---|---|---|---|---|---|
| 1 | `00-first-launch` | captured; see the tree next to it | `d2eba95df6510d8a` | - | - |
| 2 | `01-welcome` | first launch lands on the Folders library, not a welcome wizard | `88c46134a590a7da` | - | yes |
| 3 | `02-folder-list` | video list inside a folder: 78 dp rows, 100x60 dp thumbs | `2d787dd85bf4b4e3` | - | yes |
| 4 | `10-player-portrait` | the system immersive-mode cling, before the player settles | `02273757b274c08c` | - | yes |
| 5 | `11-player-portrait-controls` | player right after opening: chrome not yet drawn in the dump | `dd59e3e1b9ea25ce` | - | yes |
| 6 | `12-player-tap1` | tap on the video, a11y view only (chrome is not exposed) | `8f37a1a7730c2197` | - | yes |
| 7 | `12-player-tap2` | captured; see the tree next to it | `e4c3e4c62fe64b5b` | - | yes |
| 8 | `12-player-tap3` | captured; see the tree next to it | `5d5d7e25e013a54e` | - | yes |
| 9 | `20-portrait-chrome` | chrome frame (superseded by 43: dump caught after auto-hide) | `bd9a155aad9df418` | yes | yes |
| 10 | `21-portrait-paused` | captured; see the tree next to it | `881f08b70b4f9fa0` | yes | yes |
| 11 | `22-portrait-chrome-hidden` | captured; see the tree next to it | `a7b26b3cf77d6a2c` | yes | yes |
| 12 | `23-portrait-overflow` | captured; see the tree next to it | `aca7a2ba331dd00a` | yes | yes |
| 13 | `24-menu-play` | captured; see the tree next to it | `61fcd9b10046f8bb` | yes | yes |
| 14 | `25-menu-display` | captured; see the tree next to it | `6c30bb8f4755ed84` | yes | yes |
| 15 | `25-menu-display-2` | captured; see the tree next to it | `a2d3ab5b91f7815e` | yes | yes |
| 16 | `25b-menu-display` | captured; see the tree next to it | `8d3d2e79cdc8fa63` | yes | yes |
| 17 | `25c-menu-display` | captured; see the tree next to it | `2e96235629fdf9ee` | yes | yes |
| 18 | `25d-menu-display` | captured; see the tree next to it | `25ddcb53cf6a101e` | yes | yes |
| 19 | `26-menu-audio` | captured; see the tree next to it | `11c11b329d63263a` | yes | yes |
| 20 | `27-menu-subtitle` | captured; see the tree next to it | `67466a54cb943be6` | yes | yes |
| 21 | `28-menu-tools` | captured; see the tree next to it | `abd34dfe6df2f4b7` | yes | yes |
| 22 | `29-menu-help` | captured; see the tree next to it | `8b01481d45f39e20` | yes | yes |
| 23 | `30-play-speed` | speed sheet, first attempt (same sheet as P06) | `dc62cebc15a11018` | yes | yes |
| 24 | `31-play-ab` | A-B repeat, first attempt | `32b056f3979e55b4` | yes | yes |
| 25 | `32-display-aspect` | resume prompt captured by accident (see 91) | `e04442e0bfba2120` | yes | yes |
| 26 | `40-library-folders` | library after relaunch | `413ac78f983a023f` | yes | yes |
| 27 | `40b-library-folders` | captured; see the tree next to it | `f824750b27939975` | yes | yes |
| 28 | `41-library-list` | folder contents after rescan (9 videos) | `82bd2cdfc41ac271` | yes | yes |
| 29 | `41b-library-list` | captured; see the tree next to it | `c9e97806f06c5219` | yes | yes |
| 30 | `42-player-open` | captured; see the tree next to it | `163f6dcece86eed1` | yes | yes |
| 31 | `43-portrait-chrome` | portrait chrome with every control measured (table row source) | `228d19bea85684a7` | yes | yes |
| 32 | `45-portrait-paused` | captured; see the tree next to it | `bfa9afe2f2cf7374` | yes | yes |
| 33 | `50-speed-2` | captured; see the tree next to it | `3f1637b474169959` | yes | yes |
| 34 | `50-speed-3` | captured; see the tree next to it | `a899b4e37237d563` | yes | yes |
| 35 | `50-speed-4` | captured; see the tree next to it | `473ddebf574f3830` | yes | yes |
| 36 | `50b-speed` | Play section after re-opening the drawer (last section is remembered) | `4cefedd3adefe32e` | yes | yes |
| 37 | `51-aspect-2` | captured; see the tree next to it | `d5c7eaffa019bb97` | yes | yes |
| 38 | `51-aspect-3` | captured; see the tree next to it | `183eaa90aed65c40` | yes | yes |
| 39 | `52-videzoom` | captured; see the tree next to it | `cc1b299075ee4e9f` | yes | yes |
| 40 | `91-after-reset` | resume prompt: Do you wish to resume ... START OVER / RESUME / Use by default | `2297872f47c283c2` | yes | yes |
| 41 | `92-drawer` | drawer with the 'Select subtitle' row present (7 rows, not 6) | `dcb0d55f903967bd` | yes | yes |
| 42 | `G01-brightness-after` | captured; see the tree next to it | `cbaae2de478cbb8c` | - | - |
| 43 | `G01-brightness-hud` | brightness gesture attempt (HUD not drawn) | `ba336d603f0fcec3` | yes | yes |
| 44 | `G02-volume-after` | captured; see the tree next to it | `8adf4b7e4366dfb2` | - | - |
| 45 | `G02-volume-hud` | volume gesture attempt (HUD not drawn) | `8e1b65afe4af5f38` | yes | yes |
| 46 | `G03-seek-hud` | horizontal drag attempt | `03ac7cb8e3c06d80` | yes | yes |
| 47 | `G04-doubletap-left` | captured; see the tree next to it | `40fc7cd53c4e0a22` | yes | yes |
| 48 | `G05-doubletap-right` | captured; see the tree next to it | `7d813df2dcd500d5` | yes | yes |
| 49 | `G06-longpress-speed` | captured; see the tree next to it | `c2fa3c3a0a4f8751` | yes | yes |
| 50 | `G07-chrome-after-gestures` | captured; see the tree next to it | `ee2a7eadfcebd0be` | yes | yes |
| 51 | `G11-brightness-hud` | brightness swipe with 3 s duration | `951750cea5362c46` | yes | - |
| 52 | `G12-volume-hud` | volume swipe with 3 s duration | `0d07ceda84b5a9c2` | yes | - |
| 53 | `G13-volume-mid` | mid-gesture hierarchy: only the surface is visible, no HUD | `d136fb13e4367870` | yes | yes |
| 54 | `G14-seek-mid` | horizontal drag: chrome becomes visible while dragging | `72c5212e75be69ae` | yes | yes |
| 55 | `L01-landscape-base` | rotation attempt via settings (display did not rotate) | `561846f6c78efaeb` | yes | yes |
| 56 | `L02-landscape-chrome` | 1920x1080 logical display: landscape chrome and control widths | `5f138b33b30449da` | yes | yes |
| 57 | `L03-landscape-hidden` | landscape reference frame, chrome hidden | `52b222a7d7fe4b19` | yes | yes |
| 58 | `L04-landscape-chrome` | landscape chrome frame used for the scrim measurement | `8c74e4c7ea809bdd` | yes | yes |
| 59 | `L05-landscape-paused-hidden` | landscape paused, chrome hidden (static reference) | `8b8f395b46352bfd` | yes | yes |
| 60 | `L06-landscape-paused-chrome` | landscape paused, chrome up (scrim measurement pair) | `dbbeaa4b210f4c90` | yes | yes |
| 61 | `Lib01-folders` | library: folders list | `6f1a3f326119af95` | - | yes |
| 62 | `Lib02-view-menu` | View Menu: View Mode / Layout / Sort / Fields with every sort key | `56987f94ebe4e3f2` | - | yes |
| 63 | `Lib03-grid` | grid attempt (panel still open) | `a490c3ed66324745` | - | yes |
| 64 | `Lib06-grid-verified` | View Menu showing List and Grid both selected | `16daf95414392612` | - | yes |
| 65 | `Lib07-grid-applied` | folder contents after Grid chosen and the panel dismissed | `2f6d45a8319539c1` | - | yes |
| 66 | `Lib08-multiselect` | long-press enters selection mode (iv_selected badge) | `2136b16f1da82e57` | - | yes |
| 67 | `Lib11-root` | library root after backs | `c9b32fed57c03cc2` | - | yes |
| 68 | `Lib12-search` | search field: EditText 'Search media files' | `3f454be62c972905` | - | yes |
| 69 | `Lib13-nav-drawer` | nav drawer attempt (selection mode instead) | `bbe5c29923b84c29` | - | yes |
| 70 | `P01-portrait-chrome` | cold-start chrome (superseded: captured after auto-hide) | `3f746f4b5d7a69dc` | yes | yes |
| 71 | `P02-portrait-chrome-hidden` | one tap on the video hides all chrome | `a432297c85b560ca` | yes | yes |
| 72 | `P03-portrait-paused` | paused: chrome stays up indefinitely | `f8e1b571da63a1de` | yes | yes |
| 73 | `P04-drawer-sections` | overflow drawer: Play / Display / Audio / Subtitle / Tools / Help | `d65e86b40bfaad04` | yes | yes |
| 74 | `P05-play-section` | Play section rows | `579a94f54fa0f1bf` | yes | yes |
| 75 | `P06-speed` | Playback Speed sheet: percentage field, 00:19 / 20:00, HW badge | `fccc0d5ced000d77` | yes | yes |
| 76 | `P07-ab-repeat` | A-B Repeat overlay | `f44b205a62514374` | yes | yes |
| 77 | `P08-display-section` | Display section rows | `676e56d755279339` | yes | yes |
| 78 | `P09-aspect` | Aspect Ratio list: Default, 1:1, 4:3, 16:9, 16:10, 21:9, 64:27, 2.21:1 ... | `5279145c1160b1da` | yes | yes |
| 79 | `P10-video-zoom` | Video zoom list: Fit to screen / Stretch / Crop / 100% / Custom | `1dcac0d06ded2d7d` | yes | yes |
| 80 | `P11-audio-section` | Audio section rows | `c797fcd142544b73` | yes | yes |
| 81 | `P12-audio-track` | audio track picker: #1 English, #2 Tamil, Disable, Use SW audio decoder | `2b0be547820b59cc` | yes | yes |
| 82 | `P13-equalizer` | equalizer: on/off, 60 Hz ... bands, +3 dB labels | `0ddd84985b753ec6` | yes | yes |
| 83 | `P14-subtitle-section` | Subtitle section rows | `dcd325cebaef3c6d` | yes | yes |
| 84 | `P15-subtitle-panel` | subtitle panel: track checkboxes, chrome exposed to a11y here | `4f606c2b7b1047b6` | yes | yes |
| 85 | `P16-tools-section` | Tools section rows | `fb57fe34bf7462dc` | yes | yes |
| 86 | `P17-properties` | Properties dialog: file, location, size | `20f7c9ca5187f862` | yes | yes |
| 87 | `P18-decoder` | decoder chooser: HW / HW+ / SW | `43bfd599d0ddeeb3` | yes | yes |
| 88 | `P19-playlist` | playlist sheet: NOW PLAYING + the folder's files | `8971640666ff6187` | yes | yes |
| 89 | `P20-locked` | screen lock engaged: chrome gone, only the unlock affordance | `37d4d59e11308949` | yes | yes |
| 90 | `P21-locked-tap` | tap while locked | `dad557abd532f9cf` | yes | yes |
| 91 | `R01-portrait-chrome` | audit round: re-verified portrait chrome with every control | `1223dc1c925e3084` | yes | yes |
| 92 | `R02-portrait-paused` | audit round: paused keeps the chrome up | `50f0ded8678ce939` | yes | yes |
| 93 | `R03-drawer` | audit round: re-verified drawer (5 sections + footer) | `0d12452fc73f5c54` | yes | yes |
| 94 | `R04-landscape-chrome` | audit round: landscape on a 1920x1080 logical display | `2d53898450a97f4f` | yes | yes |

Total captures listed: 94. Missing files: 0.

## Removed by the audit round (2026-12-12)

These files existed in the first commit and were **deleted** because they were
either byte-identical to another capture under a different name, or taken while
the launcher - not MX Player - was in front. Each is recoverable from git history
(`git show 145297e:research/4.2-evidence/screens/<name>.png`).

| removed capture | reason | surviving evidence |
|---|---|---|
| `50-speed.png` | launcher was focused (meta says so); not the speed sheet | `P06-speed` |
| `51-aspect.png` | byte-identical to `50-speed`; launcher | `P09-aspect` |
| `Lib04-folder-list.png` | byte-identical to `Lib02-view-menu` (the panel was still open) | `41-library-list` |
| `Lib05-folder-grid.png` | byte-identical to `Lib03-grid` | `41-library-list` |
| `Lib03-grid-2.png` | byte-identical to `Lib06-grid-verified` | `Lib06-grid-verified` |
| `Lib09-search.png` | failed attempt: shows the plain folder list, no search | `Lib12-search` |
| `Lib10-nav-drawer.png` | failed attempt: the drawer never opened | none (drawer not observed) |
| `Lib14-resume-marker.png` | failed attempt: no resume marker visible | `91-after-reset` |
| `90-state.png` | byte-identical to `91-after-reset` | `91-after-reset` |
