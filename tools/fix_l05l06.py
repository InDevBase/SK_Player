import io

# ---------- L05/L06-1: stop the service BEFORE releasing its player ----------
p = 'app/src/main/java/com/skplayer/app/playback/MediaItems.kt'
s = io.open(p, encoding='utf-8').read()
old = """    fun enter(
        context: Context,
        to: EngineOwner,
        startService: (Context) -> Unit,
        stopService: (Context) -> Unit,
    ): PlaybackOwnershipPolicy.Transition {
        val transition = PlaybackOwnershipPolicy.next(owner, to)
        if (transition.releasePrevious || transition.stopService) {
            // Stop the previous engine first: never two live engines (P3-02).
            PlaybackEngineHolder.releaseIfCreated()
        }
        if (transition.stopService) runCatching { stopService(context) }
        if (transition.startService) runCatching { startService(context) }
        owner = to
        return transition
    }"""
new = """    fun reconcile(
        context: Context,
        to: EngineOwner,
        startService: (Context) -> Unit,
        stopService: (Context) -> Unit,
    ): PlaybackOwnershipPolicy.Transition {
        val transition = PlaybackOwnershipPolicy.next(owner, to)
        // Order matters (L05/L06 audit): the service holds a MediaSession over the
        // engine's player. Releasing the engine first leaves that session with a
        // released player, which Media3 does not support. Stop the service, then
        // release; never the other way round.
        if (transition.stopService) runCatching { stopService(context) }
        if (transition.releasePrevious || transition.stopService) {
            PlaybackEngineHolder.releaseIfCreated()
        }
        if (transition.startService) runCatching { startService(context) }
        owner = to
        return transition
    }"""
if old not in s:
    raise SystemExit('enter() block missing')
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('L05/L06-1 fixed: stop service before releasing the engine')

# ---------- L05/L06-2: ownership side effects leave the composition phase ----------
p2 = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
t = io.open(p2, encoding='utf-8').read()
old2 = """    val engineHolder = remember {
        PlaybackOwnership.enter(
            context = context,
            to = PlaybackOwnershipPolicy.desiredOwner(useBackgroundEngine),
            startService = { ctx ->
                // Started on READY (see below), not here: a foreground service that
                // never begins playback would hit the platform's start deadline.
            },
            stopService = { ctx ->
                runCatching { ctx.stopService(Intent(ctx, PlaybackService::class.java)) }
            },
        )
        if (useBackgroundEngine) PlaybackEngineHolder.get(context) else null
    }"""
new2 = """    val desiredOwner = remember {
        PlaybackOwnershipPolicy.desiredOwner(useBackgroundEngine)
    }
    // Creating the holder is a plain object lookup; the *transition* (stopping the
    // service, releasing a previous engine) is a side effect and therefore runs in a
    // LaunchedEffect, never during composition.
    val engineHolder = remember {
        if (useBackgroundEngine) PlaybackEngineHolder.get(context) else null
    }
    LaunchedEffect(Unit) {
        PlaybackOwnership.reconcile(
            context = context,
            to = desiredOwner,
            startService = { /* started on READY, see ensureBackgroundService() */ },
            stopService = { ctx ->
                runCatching { ctx.stopService(Intent(ctx, PlaybackService::class.java)) }
            },
        )
    }"""
if old2 not in t:
    raise SystemExit('player ownership block missing')
t = t.replace(old2, new2, 1)
io.open(p2, 'w', encoding='utf-8').write(t)
print('L05/L06-2 fixed: ownership transition in LaunchedEffect')
