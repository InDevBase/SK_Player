"""Every player chapter starts by proving nothing is covering the deck.

Run 47278407109: "player-more-menu (more menu did not open; no visible bounds)". A node
with no visible bounds is covered - not missing - so a sheet from the previous step was
still up when the next chapter began, and the correct diagnosis was in the reason string
but the recovery was missing. resetToPlayerDeck() now closes a known sheet through its
own Close control (or a back, which is safe only while a sheet owns the taps) before it
looks for the deck.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

old = '''    private fun resetToPlayerDeck(): Boolean {
        repeat(3) {
            if (deckVisible()) return true
            if (inPlayer()) {'''

new = '''    private fun resetToPlayerDeck(): Boolean {
        closeAnySheet()
        repeat(3) {
            if (deckVisible()) return true
            if (inPlayer()) {'''

assert old in src
src = src.replace(old, new, 1)

helper = '''    /** Sheet titles that own the screen while they are up: the deck is under them, not gone. */
    private val sheetTitles = arrayOf(
        By.text("Playback settings"),
        By.textContains("Playback speed"),
        By.text("Queue"),
        By.text("Subtitle style"),
        By.text("Audio timing"),
        By.text("Subtitle timing"),
        By.text("Equalizer"),
        By.text("Screenshot"),
    )

    /**
     * Closes a sheet that is still covering the deck. A node with no visible bounds is covered, not
     * missing, and the sheet's own Close control is the only exit that cannot leave the player.
     */
    private fun closeAnySheet(): Boolean {
        var closed = false
        repeat(3) {
            if (awaitAny(500, *sheetTitles) == null) return closed
            if (!tapDesc("Close", 700)) {
                runCatching { device.pressBack() }
                device.waitForIdle(500)
            }
            closed = true
        }
        return closed
    }

'''

anchor = "    private fun deckVisible(): Boolean ="
assert anchor in src
src = src.replace(anchor, helper + anchor, 1)

open(PATH, "w").write(src)
print("ok")
