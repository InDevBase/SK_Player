import io

# holder delegates owner bookkeeping to the pure, unit-tested registry
p = 'app/src/main/java/com/skplayer/app/playback/PlaybackEngineHolder.kt'
s = io.open(p, encoding='utf-8').read()
old_start = s.index('    private val owners: MutableSet<Any> = java.util.Collections.newSetFromMap(')
old_end = s.index('    /** True while a MediaSessionService holds this engine. */')
s = s[:old_start] + '''    private val owners = OwnerRegistry()

''' + s[old_end:]
s = s.replace('''    /** Marks [key] as an owner. Returns true when this call was the one that attached it. */
    fun attach(key: Any): Boolean = owners.add(key)

    /** Removes [key] as an owner. Returns true when it really was attached. */
    fun detach(key: Any): Boolean = owners.remove(key)

    fun ownerCount(): Int = owners.size

    /** True when [key] is currently an owner of this engine. */
    fun isOwner(key: Any): Boolean = owners.contains(key)''',
'''    /** Marks [key] as an owner. Returns true when this call was the one that attached it. */
    fun attach(key: Any): Boolean = owners.attach(key)

    /** Removes [key] as an owner. Returns true when it really was attached. */
    fun detach(key: Any): Boolean = owners.detach(key)

    fun ownerCount(): Int = owners.size

    /** True when [key] is currently an owner of this engine. */
    fun isOwner(key: Any): Boolean = owners.contains(key)''')
io.open(p, 'w', encoding='utf-8').write(s)
print("holder uses OwnerRegistry")
