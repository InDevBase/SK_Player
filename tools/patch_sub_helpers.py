import io

# subtitle: route the shift arithmetic through the tested policy helpers
p = 'app/src/main/java/com/skplayer/app/playback/SubtitleSync.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace("        delegate.setPositionUs((positionUs - offsetUs).coerceAtLeast(0L))",
              "        delegate.setPositionUs(SyncOffsetPolicy.decoderPositionUs(positionUs, offsetUs))")
s = s.replace("            inputBuffer.timeUs += offsetUs",
              "            inputBuffer.timeUs = SyncOffsetPolicy.inputTimeUs(inputBuffer.timeUs, offsetUs)")
io.open(p, 'w', encoding='utf-8').write(s)

# policy helpers
p2 = 'app/src/main/java/com/skplayer/app/playback/SyncOffset.kt'
t = io.open(p2, encoding='utf-8').read()
anchor = "    fun key(mediaId: String, target: SyncTarget): String {"
add = '''    /**
     * Where the subtitle decoder must start reading for media position [positionUs]
     * when cues are displayed [offsetUs] later. Clamped at 0 so the first cue of a
     * file is never skipped.
     */
    fun decoderPositionUs(positionUs: Long, offsetUs: Long): Long =
        (positionUs - offsetUs).coerceAtLeast(0L)

    /** The time stamp a parsed chunk must carry so its cues land [offsetUs] later. */
    fun inputTimeUs(timeUs: Long, offsetUs: Long): Long = timeUs + offsetUs

'''
if anchor not in t:
    raise SystemExit('anchor missing')
t = t.replace(anchor, add + anchor, 1)
io.open(p2, 'w', encoding='utf-8').write(t)
print('subtitle shift uses tested helpers')
