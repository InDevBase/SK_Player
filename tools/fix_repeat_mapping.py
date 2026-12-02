import io

# ---- policy: use Media3's own repeat numbering (0 OFF, 1 ONE, 2 ALL) ----
p = 'app/src/main/java/com/skplayer/app/playback/PlaylistQueue.kt'
s = io.open(p, encoding='utf-8').read()

s = s.replace("""    /** 0 = off, 1 = repeat all, 2 = repeat one (mirrors Player.REPEAT_MODE_*). */
    val repeat: Int = 0,""",
"""    /**
     * The engine's own repeat mode, unchanged: `Player.REPEAT_MODE_OFF` (0),
     * `REPEAT_MODE_ONE` (1), `REPEAT_MODE_ALL` (2). Using Media3's numbering here
     * removes the translation layer that previously made "repeat all" behave like
     * "repeat one" (audit finding).
     */
    val repeat: Int = 0,""")

s = s.replace("""    val hasNext: Boolean get() = items.isNotEmpty() && (repeat != 0 || index < items.lastIndex)
    val hasPrevious: Boolean get() = items.isNotEmpty() && (repeat != 0 || index > 0)""",
"""    val hasNext: Boolean
        get() = items.isNotEmpty() &&
            (repeat == REPEAT_ALL || repeat == REPEAT_ONE || index < items.lastIndex)
    val hasPrevious: Boolean
        get() = items.isNotEmpty() &&
            (repeat == REPEAT_ALL || repeat == REPEAT_ONE || index > 0)""")

s = s.replace("""    fun next(state: QueueState): QueueState = when {
        state.items.isEmpty() -> state
        state.repeat == 2 -> state
        state.index < state.items.lastIndex -> state.copy(index = state.index + 1)
        state.repeat == 1 -> state.copy(index = 0)
        else -> state
    }

    fun previous(state: QueueState): QueueState = when {
        state.items.isEmpty() -> state
        state.repeat == 2 -> state
        state.index > 0 -> state.copy(index = state.index - 1)
        state.repeat == 1 -> state.copy(index = state.items.lastIndex)
        else -> state
    }""",
"""    /** Media3 repeat constants, mirrored here so the policy stays Android-free. */
    const val REPEAT_OFF = 0
    const val REPEAT_ONE = 1
    const val REPEAT_ALL = 2

    fun next(state: QueueState): QueueState = when {
        state.items.isEmpty() -> state
        state.repeat == REPEAT_ONE -> state
        state.index < state.items.lastIndex -> state.copy(index = state.index + 1)
        state.repeat == REPEAT_ALL -> state.copy(index = 0)
        else -> state
    }

    fun previous(state: QueueState): QueueState = when {
        state.items.isEmpty() -> state
        state.repeat == REPEAT_ONE -> state
        state.index > 0 -> state.copy(index = state.index - 1)
        state.repeat == REPEAT_ALL -> state.copy(index = state.items.lastIndex)
        else -> state
    }""")

s = s.replace("""    fun setRepeat(state: QueueState, repeat: Int): QueueState =
        state.copy(repeat = repeat.coerceIn(0, 2))""",
"""    fun setRepeat(state: QueueState, repeat: Int): QueueState =
        state.copy(repeat = repeat.coerceIn(REPEAT_OFF, REPEAT_ALL))""")
io.open(p, 'w', encoding='utf-8').write(s)
print('policy repeat numbering corrected')

# ---- correct the two tests that encoded the old, wrong mapping ----
p2 = 'app/src/test/java/com/skplayer/app/P3LifecycleTest.kt'
t = io.open(p2, encoding='utf-8').read()
t = t.replace("""        val all = state("A", "B", index = 1, repeat = 1)""",
              """        // Media3 numbering: REPEAT_MODE_ALL == 2 (previously mis-mapped to 1)
        val all = state("A", "B", index = 1, repeat = 2)""")
t = t.replace("""        val wrapBack = PlaylistQueuePolicy.previous(state("A", "B", index = 0, repeat = 1))""",
              """        val wrapBack = PlaylistQueuePolicy.previous(state("A", "B", index = 0, repeat = 2))""")
t = t.replace("""        val one = state("A", "B", index = 0, repeat = 2)""",
              """        val one = state("A", "B", index = 0, repeat = 1)""")
t = t.replace("""        assertTrue(PlaylistQueuePolicy.setRepeat(end, 1).hasNext)""",
              """        assertTrue(PlaylistQueuePolicy.setRepeat(end, 2).hasNext)""")
io.open(p2, 'w', encoding='utf-8').write(t)
print('P3LifecycleTest corrected for the real repeat constants')

# ---- and the new audit test's expectations already use Media3 numbering ----
