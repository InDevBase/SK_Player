#!/usr/bin/env python3
"""Build INDEX.md: every capture, what it proves, and its content hash.

Nothing is listed that does not exist on disk; a capture without a screenshot
is reported as MISSING rather than quietly dropped.
"""
import hashlib
import os

EV = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# what each capture was taken to establish
WHY = {
    "01-welcome": "first launch lands on the Folders library, not a welcome wizard",
    "02-folder-list": "video list inside a folder: 78 dp rows, 100x60 dp thumbs",
    "10-player-portrait": "the system immersive-mode cling, before the player settles",
    "11-player-portrait-controls": "player right after opening: chrome not yet drawn in the dump",
    "12-player-tap1": "tap on the video, a11y view only (chrome is not exposed)",
    "20-portrait-chrome": "chrome frame (superseded by 43: dump caught after auto-hide)",
    "43-portrait-chrome": "portrait chrome with every control measured (table row source)",
    "P01-portrait-chrome": "cold-start chrome (superseded: captured after auto-hide)",
    "P02-portrait-chrome-hidden": "one tap on the video hides all chrome",
    "P03-portrait-paused": "paused: chrome stays up indefinitely",
    "P04-drawer-sections": "overflow drawer: Play / Display / Audio / Subtitle / Tools / Help",
    "P05-play-section": "Play section rows",
    "P06-speed": "Playback Speed sheet: percentage field, 00:19 / 20:00, HW badge",
    "P07-ab-repeat": "A-B Repeat overlay",
    "P08-display-section": "Display section rows",
    "P09-aspect": "Aspect Ratio list: Default, 1:1, 4:3, 16:9, 16:10, 21:9, 64:27, 2.21:1 ...",
    "P10-video-zoom": "Video zoom list: Fit to screen / Stretch / Crop / 100% / Custom",
    "P11-audio-section": "Audio section rows",
    "P12-audio-track": "audio track picker: #1 English, #2 Tamil, Disable, Use SW audio decoder",
    "P13-equalizer": "equalizer: on/off, 60 Hz ... bands, +3 dB labels",
    "P14-subtitle-section": "Subtitle section rows",
    "P15-subtitle-panel": "subtitle panel: track checkboxes, chrome exposed to a11y here",
    "P16-tools-section": "Tools section rows",
    "P17-properties": "Properties dialog: file, location, size",
    "P18-decoder": "decoder chooser: HW / HW+ / SW",
    "P19-playlist": "playlist sheet: NOW PLAYING + the folder's files",
    "P20-locked": "screen lock engaged: chrome gone, only the unlock affordance",
    "P21-locked-tap": "tap while locked",
    "30-play-speed": "speed sheet, first attempt (same sheet as P06)",
    "31-play-ab": "A-B repeat, first attempt",
    "32-display-aspect": "resume prompt captured by accident (see 91)",
    "40-library-folders": "library after relaunch",
    "41-library-list": "folder contents after rescan (9 videos)",
    "50-speed": "speed attempt that left the app",
    "50b-speed": "Play section after re-opening the drawer (last section is remembered)",
    "91-after-reset": "resume prompt: Do you wish to resume ... START OVER / RESUME / Use by default",
    "92-drawer": "drawer with the 'Select subtitle' row present (7 rows, not 6)",
    "G01-brightness-hud": "brightness gesture attempt (HUD not drawn)",
    "G02-volume-hud": "volume gesture attempt (HUD not drawn)",
    "G03-seek-hud": "horizontal drag attempt",
    "G11-brightness-hud": "brightness swipe with 3 s duration",
    "G12-volume-hud": "volume swipe with 3 s duration",
    "G13-volume-mid": "mid-gesture hierarchy: only the surface is visible, no HUD",
    "G14-seek-mid": "horizontal drag: chrome becomes visible while dragging",
    "L01-landscape-base": "rotation attempt via settings (display did not rotate)",
    "L02-landscape-chrome": "1920x1080 logical display: landscape chrome and control widths",
    "L03-landscape-hidden": "landscape reference frame, chrome hidden",
    "L04-landscape-chrome": "landscape chrome frame used for the scrim measurement",
    "L05-landscape-paused-hidden": "landscape paused, chrome hidden (static reference)",
    "L06-landscape-paused-chrome": "landscape paused, chrome up (scrim measurement pair)",
    "Lib01-folders": "library: folders list",
    "Lib02-view-menu": "View Menu: View Mode / Layout / Sort / Fields with every sort key",
    "Lib03-grid": "grid attempt (panel still open)",
    "Lib03-grid-2": "grid attempt",
    "Lib04-folder-list": "folder contents, list layout",
    "Lib05-folder-grid": "folder contents, grid attempt",
    "Lib06-grid-verified": "View Menu showing List and Grid both selected",
    "Lib07-grid-applied": "folder contents after Grid chosen and the panel dismissed",
    "Lib08-multiselect": "long-press enters selection mode (iv_selected badge)",
    "Lib09-search": "search attempt from inside a folder",
    "Lib10-nav-drawer": "nav drawer attempt from inside a folder",
    "Lib11-root": "library root after backs",
    "Lib12-search": "search field: EditText 'Search media files'",
    "Lib13-nav-drawer": "nav drawer attempt (selection mode instead)",
    "Lib14-resume-marker": "resume marker attempt",
    "R01-portrait-chrome": "audit round: re-verified portrait chrome with every control",
    "R02-portrait-paused": "audit round: paused keeps the chrome up",
    "R03-drawer": "audit round: re-verified drawer (5 sections + footer)",
    "R04-landscape-chrome": "audit round: landscape on a 1920x1080 logical display",
}


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()[:16]


def main():
    screens = sorted(os.path.splitext(f)[0] for f in os.listdir(os.path.join(EV, "screens")))
    rows = []
    missing = []
    for name in screens:
        png = os.path.join(EV, "screens", name + ".png")
        meta = os.path.join(EV, "notes", name + ".meta")
        view = os.path.exists(os.path.join(EV, "trees", name + ".view.txt"))
        a11y = os.path.exists(os.path.join(EV, "trees", name + ".a11y.xml")) or \
               os.path.exists(os.path.join(EV, "trees", name + ".xml"))
        if not os.path.exists(png):
            missing.append(name)
            continue
        rows.append((name, WHY.get(name, "captured; see the tree next to it"), sha(png),
                     "yes" if view else "-", "yes" if a11y else "-"))
    out = ["# Evidence index - MX Player 3.7.1 (com.mxtech.videoplayer.ad, versionCode 2001003591)",
           "",
           "Captured on a redroid Android 11 arm64 container, 1080x1920 px, 420 dpi",
           "(411 dp wide), status bar hidden by the app in immersive mode.",
           "Every row is a file that exists in this directory. `hierarchy` = full",
           "`dumpsys activity top -a` view tree parsed to absolute bounds;",
           "`a11y` = uiautomator dump.",
           "",
           "| # | capture | what it establishes | sha256/16 | hierarchy | a11y |",
           "|---|---|---|---|---|---|"]
    for i, r in enumerate(rows, 1):
        out.append("| %d | `%s` | %s | `%s` | %s | %s |" % (i, r[0], r[1], r[2], r[3], r[4]))
    out.append("")
    out.append("Total captures listed: %d. Missing files: %d." % (len(rows), len(missing)))
    out.append("")
    out.append("## Removed by the audit round (2026-12-12)")
    out.append("")
    out.append("These files existed in the first commit and were **deleted** because they were")
    out.append("either byte-identical to another capture under a different name, or taken while")
    out.append("the launcher - not MX Player - was in front. Each is recoverable from git history")
    out.append("(`git show 145297e:research/4.2-evidence/screens/<name>.png`).")
    out.append("")
    out.append("| removed capture | reason | surviving evidence |")
    out.append("|---|---|---|")
    out.append("| `50-speed.png` | launcher was focused (meta says so); not the speed sheet | `P06-speed` |")
    out.append("| `51-aspect.png` | byte-identical to `50-speed`; launcher | `P09-aspect` |")
    out.append("| `Lib04-folder-list.png` | byte-identical to `Lib02-view-menu` (the panel was still open) | `41-library-list` |")
    out.append("| `Lib05-folder-grid.png` | byte-identical to `Lib03-grid` | `41-library-list` |")
    out.append("| `Lib03-grid-2.png` | byte-identical to `Lib06-grid-verified` | `Lib06-grid-verified` |")
    out.append("| `Lib09-search.png` | failed attempt: shows the plain folder list, no search | `Lib12-search` |")
    out.append("| `Lib10-nav-drawer.png` | failed attempt: the drawer never opened | none (drawer not observed) |")
    out.append("| `Lib14-resume-marker.png` | failed attempt: no resume marker visible | `91-after-reset` |")
    out.append("| `90-state.png` | byte-identical to `91-after-reset` | `91-after-reset` |")
    open(os.path.join(EV, "INDEX.md"), "w").write("\n".join(out) + "\n")
    print("\n".join(out[:12]))
    print("...")
    print(out[-2])


if __name__ == "__main__":
    main()
