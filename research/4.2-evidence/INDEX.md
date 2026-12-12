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
| 33 | `50-speed` | speed attempt that left the app | `6fdfa0bf6be6ad28` | yes | yes |
| 34 | `50-speed-2` | captured; see the tree next to it | `3f1637b474169959` | yes | yes |
| 35 | `50-speed-3` | captured; see the tree next to it | `a899b4e37237d563` | yes | yes |
| 36 | `50-speed-4` | captured; see the tree next to it | `473ddebf574f3830` | yes | yes |
| 37 | `50b-speed` | Play section after re-opening the drawer (last section is remembered) | `4cefedd3adefe32e` | yes | yes |
| 38 | `51-aspect` | captured; see the tree next to it | `6fdfa0bf6be6ad28` | yes | yes |
| 39 | `51-aspect-2` | captured; see the tree next to it | `d5c7eaffa019bb97` | yes | yes |
| 40 | `51-aspect-3` | captured; see the tree next to it | `183eaa90aed65c40` | yes | yes |
| 41 | `52-videzoom` | captured; see the tree next to it | `cc1b299075ee4e9f` | yes | yes |
| 42 | `90-state` | debug frame during the earlier experiment | `2297872f47c283c2` | yes | yes |
| 43 | `91-after-reset` | resume prompt: Do you wish to resume ... START OVER / RESUME / Use by default | `2297872f47c283c2` | yes | yes |
| 44 | `92-drawer` | drawer with the 'Select subtitle' row present (7 rows, not 6) | `dcb0d55f903967bd` | yes | yes |
| 45 | `G01-brightness-after` | captured; see the tree next to it | `cbaae2de478cbb8c` | - | - |
| 46 | `G01-brightness-hud` | brightness gesture attempt (HUD not drawn) | `ba336d603f0fcec3` | yes | yes |
| 47 | `G02-volume-after` | captured; see the tree next to it | `8adf4b7e4366dfb2` | - | - |
| 48 | `G02-volume-hud` | volume gesture attempt (HUD not drawn) | `8e1b65afe4af5f38` | yes | yes |
| 49 | `G03-seek-hud` | horizontal drag attempt | `03ac7cb8e3c06d80` | yes | yes |
| 50 | `G04-doubletap-left` | captured; see the tree next to it | `40fc7cd53c4e0a22` | yes | yes |
| 51 | `G05-doubletap-right` | captured; see the tree next to it | `7d813df2dcd500d5` | yes | yes |
| 52 | `G06-longpress-speed` | captured; see the tree next to it | `c2fa3c3a0a4f8751` | yes | yes |
| 53 | `G07-chrome-after-gestures` | captured; see the tree next to it | `ee2a7eadfcebd0be` | yes | yes |
| 54 | `G11-brightness-hud` | brightness swipe with 3 s duration | `951750cea5362c46` | yes | - |
| 55 | `G12-volume-hud` | volume swipe with 3 s duration | `0d07ceda84b5a9c2` | yes | - |
| 56 | `G13-volume-mid` | mid-gesture hierarchy: only the surface is visible, no HUD | `d136fb13e4367870` | yes | yes |
| 57 | `G14-seek-mid` | horizontal drag: chrome becomes visible while dragging | `72c5212e75be69ae` | yes | yes |
| 58 | `L01-landscape-base` | rotation attempt via settings (display did not rotate) | `561846f6c78efaeb` | yes | yes |
| 59 | `L02-landscape-chrome` | 1920x1080 logical display: landscape chrome and control widths | `5f138b33b30449da` | yes | yes |
| 60 | `L03-landscape-hidden` | landscape reference frame, chrome hidden | `52b222a7d7fe4b19` | yes | yes |
| 61 | `L04-landscape-chrome` | landscape chrome frame used for the scrim measurement | `8c74e4c7ea809bdd` | yes | yes |
| 62 | `L05-landscape-paused-hidden` | landscape paused, chrome hidden (static reference) | `8b8f395b46352bfd` | yes | yes |
| 63 | `L06-landscape-paused-chrome` | landscape paused, chrome up (scrim measurement pair) | `dbbeaa4b210f4c90` | yes | yes |
| 64 | `Lib01-folders` | library: folders list | `6f1a3f326119af95` | - | yes |
| 65 | `Lib02-view-menu` | View Menu: View Mode / Layout / Sort / Fields with every sort key | `56987f94ebe4e3f2` | - | yes |
| 66 | `Lib03-grid` | grid attempt (panel still open) | `a490c3ed66324745` | - | yes |
| 67 | `Lib03-grid-2` | grid attempt | `16daf95414392612` | - | yes |
| 68 | `Lib04-folder-list` | folder contents, list layout | `56987f94ebe4e3f2` | - | yes |
| 69 | `Lib05-folder-grid` | folder contents, grid attempt | `a490c3ed66324745` | - | yes |
| 70 | `Lib06-grid-verified` | View Menu showing List and Grid both selected | `16daf95414392612` | - | yes |
| 71 | `Lib07-grid-applied` | folder contents after Grid chosen and the panel dismissed | `2f6d45a8319539c1` | - | yes |
| 72 | `Lib08-multiselect` | long-press enters selection mode (iv_selected badge) | `2136b16f1da82e57` | - | yes |
| 73 | `Lib09-search` | search attempt from inside a folder | `9da720157738b70b` | - | yes |
| 74 | `Lib10-nav-drawer` | nav drawer attempt from inside a folder | `1cee148ba42a0acf` | - | yes |
| 75 | `Lib11-root` | library root after backs | `c9b32fed57c03cc2` | - | yes |
| 76 | `Lib12-search` | search field: EditText 'Search media files' | `3f454be62c972905` | - | yes |
| 77 | `Lib13-nav-drawer` | nav drawer attempt (selection mode instead) | `bbe5c29923b84c29` | - | yes |
| 78 | `Lib14-resume-marker` | resume marker attempt | `cf638d7de7961447` | - | yes |
| 79 | `P01-portrait-chrome` | cold-start chrome (superseded: captured after auto-hide) | `3f746f4b5d7a69dc` | yes | yes |
| 80 | `P02-portrait-chrome-hidden` | one tap on the video hides all chrome | `a432297c85b560ca` | yes | yes |
| 81 | `P03-portrait-paused` | paused: chrome stays up indefinitely | `f8e1b571da63a1de` | yes | yes |
| 82 | `P04-drawer-sections` | overflow drawer: Play / Display / Audio / Subtitle / Tools / Help | `d65e86b40bfaad04` | yes | yes |
| 83 | `P05-play-section` | Play section rows | `579a94f54fa0f1bf` | yes | yes |
| 84 | `P06-speed` | Playback Speed sheet: percentage field, 00:19 / 20:00, HW badge | `fccc0d5ced000d77` | yes | yes |
| 85 | `P07-ab-repeat` | A-B Repeat overlay | `f44b205a62514374` | yes | yes |
| 86 | `P08-display-section` | Display section rows | `676e56d755279339` | yes | yes |
| 87 | `P09-aspect` | Aspect Ratio list: Default, 1:1, 4:3, 16:9, 16:10, 21:9, 64:27, 2.21:1 ... | `5279145c1160b1da` | yes | yes |
| 88 | `P10-video-zoom` | Video zoom list: Fit to screen / Stretch / Crop / 100% / Custom | `1dcac0d06ded2d7d` | yes | yes |
| 89 | `P11-audio-section` | Audio section rows | `c797fcd142544b73` | yes | yes |
| 90 | `P12-audio-track` | audio track picker: #1 English, #2 Tamil, Disable, Use SW audio decoder | `2b0be547820b59cc` | yes | yes |
| 91 | `P13-equalizer` | equalizer: on/off, 60 Hz ... bands, +3 dB labels | `0ddd84985b753ec6` | yes | yes |
| 92 | `P14-subtitle-section` | Subtitle section rows | `dcd325cebaef3c6d` | yes | yes |
| 93 | `P15-subtitle-panel` | subtitle panel: track checkboxes, chrome exposed to a11y here | `4f606c2b7b1047b6` | yes | yes |
| 94 | `P16-tools-section` | Tools section rows | `fb57fe34bf7462dc` | yes | yes |
| 95 | `P17-properties` | Properties dialog: file, location, size | `20f7c9ca5187f862` | yes | yes |
| 96 | `P18-decoder` | decoder chooser: HW / HW+ / SW | `43bfd599d0ddeeb3` | yes | yes |
| 97 | `P19-playlist` | playlist sheet: NOW PLAYING + the folder's files | `8971640666ff6187` | yes | yes |
| 98 | `P20-locked` | screen lock engaged: chrome gone, only the unlock affordance | `37d4d59e11308949` | yes | yes |
| 99 | `P21-locked-tap` | tap while locked | `dad557abd532f9cf` | yes | yes |

Total captures listed: 99. Missing files: 0.
