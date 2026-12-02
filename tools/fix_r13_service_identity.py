import io

# ---------------- holder: service ownership becomes instance-keyed ----------------
p = 'app/src/main/java/com/skplayer/app/playback/PlaybackEngineHolder.kt'
s = io.open(p, encoding='utf-8').read()

old = '''    /** True while a MediaSessionService holds this engine. */
    @Volatile
    var serviceActive: Boolean = false
        private set'''
new = '''    /**
     * Services currently serving this engine, keyed by service instance (audit R13-01).
     *
     * A single boolean could not tell two service instances apart: when an old instance was
     * destroyed late, its `setServiceActive(false)` cleared the flag of the instance that had
     * already replaced it, and the policy then treated a live service as gone.
     */
    private val serviceOwners = OwnerRegistry()

    /** True while any MediaSessionService instance holds this engine. */
    val serviceActive: Boolean
        get() = !serviceOwners.isEmpty()'''
assert old in s
s = s.replace(old, new, 1)

old = '''    fun setServiceActive(active: Boolean) {
        serviceActive = active
    }'''
new = '''    /** @return true when this call was the one that registered [key] as a service owner. */
    fun attachService(key: Any): Boolean = serviceOwners.attach(key)

    /** @return true when [key] really was a service owner and is now removed. */
    fun detachService(key: Any): Boolean = serviceOwners.detach(key)

    fun isServiceOwner(key: Any): Boolean = serviceOwners.contains(key)'''
assert old in s
s = s.replace(old, new, 1)

if 'serviceOwners.clear()' not in s:
    s = s.replace('        owners.clear()', '        owners.clear()\n        serviceOwners.clear()', 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- service: use its own instance key for the service role ----------------
p = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace('''        holder.attach(serviceOwnerKey)
        holder.setServiceActive(true)''', '''        holder.attach(serviceOwnerKey)
        holder.attachService(serviceOwnerKey)''', 1)
s = s.replace('''        holder.detach(serviceOwnerKey)
        holder.setServiceActive(false)''', '''        holder.detach(serviceOwnerKey)
        holder.detachService(serviceOwnerKey)''', 1)
s = s.replace('''                serviceActive = holder.isOwner(serviceOwnerKey),''',
              '''                serviceActive = holder.isServiceOwner(serviceOwnerKey),''', 1)
io.open(p, 'w', encoding='utf-8').write(s)
print("service ownership is now instance-keyed; a stale destroy cannot clear a newer service")
