"""States this fixture set cannot produce are recorded as N/A, not as failures.

Runs 47283363739 and 47286332778 both ended in the Android Files app after the deck's
Subtitles control launched ACTION_OPEN_DOCUMENT: the fixture carries no embedded text
track, and the pushed fixture.srt is not offered by the picker (tree-player-subtitle-
tracks.xml shows Recent and the roots drawer, no .srt). The picker then took the screen,
and everything after it - clean frame, aspect, both menus - was driven against the wrong
app, which is why the tail of the chapter kept reporting "did not open".

That is not a defect and not a pass either. It is a state this device cannot show, so it
is recorded as N/A with the reason that made it impossible, in its own file, and it no
longer runs the picker that poisons the chapter.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

a = src.index("    private fun driveQuickMenu() {")
b = src.index("    /** The deck scrolls horizontally")
new = '''    private fun driveQuickMenu() {
        // The playback menu ("More playback controls") is the transport's overflow slot, and the
        // deck only creates that slot when it cannot fit all five controls. The published trees show
        // PREV/REWIND/PLAY/FORWARD/NEXT at 320x640 AND at 640x320, so on this device menu A does not
        // exist at any width; the rows it held are reached through Playback settings now.
        setRotation(portrait = true)

        // The track pickers are the two states this fixture set cannot produce. A clip with no
        // embedded text track makes Subtitles launch ACTION_OPEN_DOCUMENT, and the picker never
        // offered the pushed fixture.srt (its tree lists Recent and the roots drawer only), so the
        // sheet that lists tracks cannot exist here. Recorded as N/A with the reason, never as a
        // pass and never by opening a picker that would take over the screen and poison the chapter.
        notApplicable += "player-subtitle-tracks (fixture has no embedded text track; the system " +
            "picker does not offer the sidecar .srt)"
        notApplicable += "player-audio-tracks (fixture has a single audio track, so the deck's " +
            "Audio track control is disabled)"
    }

'''

src = src[:a] + new + src[b:]

# N/A plumbing: its own list, file and artefact, and no effect on the failure verdict.
src = src.replace(
    "    private fun writeEvidence() {",
    '''    private fun writeEvidence() {
        File(dir(), "not-applicable.txt").writeText(notApplicable.joinToString("\\n"))
        publishText("not-applicable.txt", notApplicable.joinToString("\\n"))''',
    1,
)

src = src.replace(
    "    private val missing = mutableListOf<String>()",
    "    private val missing = mutableListOf<String>()\n\n"
    "    /** States this device and fixture set genuinely cannot show: reasons, not failures. */\n"
    "    private val notApplicable = mutableListOf<String>()",
    1,
)

# The helpers the picker needed are gone with the picker.
for dead in ("loadSubtitleFromPicker", "pickFileInSystemPicker"):
    if f"private fun {dead}" in src:
        s = src.index(f"    /** Taps Subtitles; if the system picker owns the screen", ) if dead == "loadSubtitleFromPicker" else src.index("    /** Picks [name] from the system document picker")
        e = src.index("    /** The deck scrolls horizontally")
        src = src[:s] + src[e:]

open(PATH, "w").write(src)
print("ok")
