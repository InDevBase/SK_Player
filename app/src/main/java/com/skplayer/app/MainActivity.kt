package com.skplayer.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.net.Uri
import android.app.PictureInPictureParams
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.skplayer.app.data.ItemAvailability
import com.skplayer.app.data.PlaybackSession
import com.skplayer.app.data.SessionItem
import com.skplayer.app.data.SessionRestore
import androidx.media3.common.util.UnstableApi
import com.skplayer.app.playback.PlaybackEngineHolder
import com.skplayer.app.playback.PlaybackOwnershipPolicy
import com.skplayer.app.data.SessionStore
import com.skplayer.app.data.SessionSummary
import com.skplayer.app.data.SessionWriter
import com.skplayer.app.data.UriSafety
import com.skplayer.app.data.VideoItem
import com.skplayer.app.ui.LibraryScreen
import com.skplayer.app.ui.NetworkStreamScreen
import com.skplayer.app.ui.PlayerScreen
import com.skplayer.app.ui.player4.Player4MediaPolicy
import com.skplayer.app.ui.nextRepeatIndex
import com.skplayer.app.ui.pipRatio
import com.skplayer.app.ui.SKLogo
import com.skplayer.app.ui.theme.SKPlayerTheme
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : ComponentActivity() {

    private var externalUri by mutableStateOf<Uri?>(null)

    /**
     * A file another app shared with us, waiting for storage access (preview build only).
     *
     * On a fresh install the READ_MEDIA/READ_EXTERNAL permission has not been granted yet, and
     * opening the player first showed "this file could not be opened" instead of asking.
     */
    private var pendingExternalUri: Uri? = null
    private var pickedUri by mutableStateOf<Uri?>(null)
    private var permissionGranted by mutableStateOf(false)
    private var networkOpen by mutableStateOf(false)
    private var networkInitialUrl by mutableStateOf<String?>(null)
    private var streamUrl by mutableStateOf<String?>(null)
    private var resumeTick by mutableIntStateOf(0)
    private var playbackActive = false
    private var pipVideoWidth = 0
    private var pipVideoHeight = 0
    private var pipActive by mutableStateOf(false)
    private var hasResumedOnce = false
    private var permissionDenied by mutableStateOf(false)
    // True when the activity was started by another app's VIEW intent, so Back
    // should leave the app instead of returning to the library.
    private var launchedExternally = false
    // R07: the local playback session is activity state so it can be written to
    // the saved instance state and restored after process death.
    private var selectedVideo by mutableStateOf<VideoItem?>(null)
    private var playQueue by mutableStateOf<List<VideoItem>>(emptyList())
    private var queueIndex by mutableIntStateOf(-1)
    private var startOverNext by mutableStateOf(false)

    // Final release gate (Task 2): everything below is part of the durable
    // playback session and is snapshotted from the player.
    private val sessionStore by lazy { SessionStore(this) }
    // Issue #6: serialisation and the preference write happen on a writer thread.
    private val sessionWriter by lazy { SessionWriter(sessionStore) }
    private var sessionPositionMs = 0L
    private var sessionPlaying = false
    private var sessionSpeed = 1f
    private var sessionSubtitle: String? = null
    private var sessionAspect: String? = null
    private var restorePositionMs: Long? = null
    private var restorePlaying: Boolean? = null
    private var restoreSpeed: Float? = null
    private var restoreAspect: String? = null
    private var restoreSubtitle: String? = null
    private var restorePending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launchedExternally = intent?.action == Intent.ACTION_VIEW
        // P2-014/P2-015: survive process death and Activity recreation.
        savedInstanceState?.let { state ->
            state.getString(STATE_EXTERNAL)?.let { externalUri = it.toUri() }
            state.getString(STATE_PICKED)?.let { pickedUri = it.toUri() }
            state.getString(STATE_STREAM)?.let { streamUrl = it }
            networkInitialUrl = state.getString(STATE_NETWORK_INITIAL)
            networkOpen = state.getBoolean(STATE_NETWORK_OPEN, false)
            // Task 2: the saved instance state carries only the compact
            // summary (index/position/state/speed/settings). The queue comes
            // from the durable record, which keeps the Bundle small.
            val summary = SessionSummary.decode(state.getString(STATE_SESSION))
            val durable = runCatching { sessionStore.load() }.getOrNull()
            SessionSummary.merge(summary, durable)?.let { session ->
                // G19-01: the preview build never restores into the legacy 4.1 screen.
                if (!isPreviewBuild) applySession(session)
            }
        }
        externalUri = externalUri ?: extractVideoUri(intent)
        // Preview: anything handed to the app opens in the integrated 4.2 player, which reads the
        // real URI. The 4.1 activity keeps its own path untouched in every other build type.
        var previewExternalHandled = false
        if (isPreviewBuild) {
            externalUri?.let { uri ->
                previewExternalHandled = true
                externalUri = null
                // G19-02: a content:// share carries its own read grant and plays at once; only a
                // URI that still needs storage access (a bare file:// on a fresh install) waits.
                val granted = (intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
                if (Player4MediaPolicy.externalOpensImmediately(uri.scheme, granted, hasVideoPermission(this))) {
                    launchPlayer4(
                        listOf(com.skplayer.app.ui.player4.MediaEntry.ofUri(this, uri, playerTitle(uri))),
                        0,
                    )
                } else {
                    // No storage access yet: remember the file and let the permission screen
                    // below ask. Granting it opens this file in the 4.2 player; ComponentActivity's
                    // onRequestPermissionsResult is final, so the composed launcher is the hook.
                    pendingExternalUri = uri
                }
            }
        }
        // G19-03: restore a saved pending share only when there really is one. Assigning the
        // null result unconditionally wiped the share that had just been parked above.
        savedInstanceState?.getString(STATE_PENDING_EXTERNAL)?.let { pendingExternalUri = Uri.parse(it) }
        permissionGranted = hasVideoPermission(this)
        // A durable restore only happens on a genuine cold start; a rotation, an
        // external VIEW intent (handled or parked) or another explicit target must not
        // overwrite what the user is doing.
        if (Player4MediaPolicy.shouldRestoreDurableSession(
                savedStateIsNull = savedInstanceState == null,
                externalHandled = previewExternalHandled,
                pendingExternal = pendingExternalUri != null,
                hasStream = streamUrl != null,
                hasPicked = pickedUri != null,
            )
        ) {
            restoreDurably()
        }
        setContent {
            SKPlayerTheme {
                val context = this@MainActivity

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    permissionGranted = hasVideoPermission(context)
                    permissionDenied = !permissionGranted
                    if (isPreviewBuild) openPendingExternal(permissionGranted)
                }

                val videoPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { picked ->
                    if (picked != null) {
                        // G19-05: a picker URI without a lasting grant would break the next cold
                        // start, so say so instead of failing later with "could not be opened".
                        val kept = runCatching {
                            context.contentResolver.takePersistableUriPermission(
                                picked,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }.isSuccess
                        if (!kept) {
                            android.widget.Toast.makeText(
                                context,
                                "This file is only readable until the app closes",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                        if (isPreviewBuild) {
                            // Route the system file picker to the integrated 4.2 player, exactly
                            // like a library tap or an external share.
                            launchPlayer4(
                                listOf(
                                    com.skplayer.app.ui.player4.MediaEntry.ofUri(
                                        context, picked,
                                        picked.lastPathSegment?.substringAfterLast('/') ?: "Video",
                                    ),
                                ),
                                0,
                            )
                        } else {
                            pickedUri = picked
                        }
                    }
                }

                val external = externalUri
                val picked = pickedUri
                val stream = streamUrl
                val preview = isPreviewBuild
                val libraryState = rememberSaveableStateHolder()

                when {
                    !preview && external != null -> PlayerScreen(
                        uri = external,
                        title = playerTitle(external),
                        onBack = {
                            externalUri = null
                            // A video handed to us by another app returns to
                            // that app; a video opened while we were already
                            // running returns to the library instead of closing.
                            if (launchedExternally) finish()
                        },
                        pipActive = pipActive,
                        // BUG13: external intents get the same insecure warning.
                        insecureLink = StreamLinks.isInsecure(external.toString()),
                        onPlaybackActiveChanged = { playbackActive = it },
                        onVideoDimensionsChanged = { width, height ->
                            pipVideoWidth = width
                            pipVideoHeight = height
                        },
                    )

                    !preview && picked != null -> PlayerScreen(
                        uri = picked,
                        title = picked.lastPathSegment?.substringAfterLast('/') ?: "Video",
                        onBack = { pickedUri = null },
                        pipActive = pipActive,
                        onPlaybackActiveChanged = { playbackActive = it },
                        onVideoDimensionsChanged = { width, height ->
                            pipVideoWidth = width
                            pipVideoHeight = height
                        },
                    )

                    !preview && stream != null -> PlayerScreen(
                        uri = stream.toUri(),
                        title = streamTitle(stream),
                        onBack = {
                            streamUrl = null
                            networkInitialUrl = stream
                            networkOpen = true
                        },
                        pipActive = pipActive,
                        insecureLink = StreamLinks.isInsecure(stream),
                        onPlaybackActiveChanged = { playbackActive = it },
                        onVideoDimensionsChanged = { width, height ->
                            pipVideoWidth = width
                            pipVideoHeight = height
                        },
                    )

                    networkOpen -> NetworkStreamScreen(
                        initialUrl = networkInitialUrl,
                        onPlay = { url ->
                            if (preview) {
                                // Network links also open in the 4.2 player on the preview build.
                                networkOpen = false
                                launchPlayer4(
                                    listOf(
                                        com.skplayer.app.ui.player4.MediaEntry.ofUri(
                                            this@MainActivity, url.toUri(), streamTitle(url),
                                        ),
                                    ),
                                    0,
                                )
                            } else {
                                streamUrl = url
                                networkInitialUrl = url
                                networkOpen = false
                            }
                        },
                        onBack = {
                            networkOpen = false
                            networkInitialUrl = null
                        }
                    )

                    !permissionGranted -> PermissionScreen(
                        denied = permissionDenied,
                        onGrant = {
                            permissionDenied = false
                            permissionLauncher.launch(requiredPermissions())
                        },
                        onChooseFile = { videoPicker.launch(arrayOf("video/*")) },
                        onSettings = { openAppSettings() },
                        onPlayLink = {
                            networkInitialUrl = null
                            networkOpen = true
                        }
                    )

                    else -> {
                        // Final B2 native UI in the preview build; every other build keeps the
                        // shipped 4.1 screen and playback path untouched.
                        if (preview) {
                            com.skplayer.app.ui.b2.B2App(
                                onPlayLocal = { item, list, fromStart, sidecars ->
                                    val entries = list.map {
                                        com.skplayer.app.ui.player4.MediaEntry.of(it, sidecars[it.id])
                                    }
                                    val index = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                    launchPlayer4(entries, index, if (fromStart) 0L else -1L)
                                },
                                onPlayStream = { url, title ->
                                    launchPlayer4(
                                        listOf(
                                            com.skplayer.app.ui.player4.MediaEntry.ofUri(
                                                this@MainActivity,
                                                url.toUri(),
                                                title,
                                            )
                                        ),
                                        0,
                                    )
                                },
                                onPreviewPlayerStyle = { style ->
                                    startActivity(
                                        com.skplayer.app.ui.player4.Player4Activity.intentForPreview(
                                            this@MainActivity,
                                            style,
                                        )
                                    )
                                },
                            )
                        } else {
                        val current = selectedVideo
                        if (current == null) {
                            libraryState.SaveableStateProvider("library") {
                                LibraryScreen(
                                    onOpen = { item, list, fromStart ->
                                        // Preview build: the real library opens the integrated 4.2
                                        // player with the whole folder as its queue, resuming from
                                        // the same position the shipped player would.
                                        if (isPreviewBuild) {
                                            val sidecars =
                                                com.skplayer.app.data.SubtitleSidecars.load(this@MainActivity)
                                            val entries = list.map {
                                                com.skplayer.app.ui.player4.MediaEntry.of(
                                                    it,
                                                    sidecars.sidecarFor(it),
                                                )
                                            }
                                            val index = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                            launchPlayer4(entries, index, if (fromStart) 0L else -1L)
                                        } else {
                                        playQueue = list
                                        queueIndex = list.indexOfFirst { it.id == item.id }
                                        // The persistent queue is the single source of
                                        // order for the player, the library and the
                                        // service; opening a folder replaces it.
                                        com.skplayer.app.playback.PlaylistQueues.replace(
                                            context = this@MainActivity,
                                            items = list.map { video ->
                                                com.skplayer.app.playback.QueueItem(
                                                    uri = video.uri.toString(),
                                                    title = video.name,
                                                )
                                            },
                                            index = queueIndex.coerceAtLeast(0),
                                        )
                                        startOverNext = fromStart
                                        selectedVideo = item
                                        sessionPositionMs = 0L
                                        sessionPlaying = true
                                        sessionSubtitle = null
                                        restorePending = false
                                        persistSession()
                                        }
                                    },
                                    onPickFile = { videoPicker.launch(arrayOf("video/*")) },
                                    onOpenNetwork = { url ->
                                        networkInitialUrl = url
                                        networkOpen = true
                                    },
                                    clipboardTick = resumeTick,
                                    // Tapping the now-playing bar reopens the player for
                                    // the item that is already loaded: PlayerScreen
                                    // attaches instead of re-preparing, so playback is
                                    // not restarted (audit round 4).
                                    onResumePlayback = {
                                        val playing = com.skplayer.app.playback
                                            .PlaylistQueues.current(this@MainActivity)
                                        val match = playing?.let { item ->
                                            playQueue.firstOrNull { it.uri.toString() == item.uri }
                                        }
                                        if (match != null) {
                                            queueIndex = playQueue.indexOf(match)
                                            selectedVideo = match
                                            restorePending = false
                                            persistSession()
                                        }
                                    },
                                )
                            }
                        } else {
                            PlayerScreen(
                                uri = current.uri,
                                title = current.name,
                                onBack = {
                                    selectedVideo = null
                                    playQueue = emptyList()
                                    queueIndex = -1
                                    startOverNext = false
                                    restorePending = false
                                    restorePositionMs = null
                                    restorePlaying = null
                                    restoreSubtitle = null
                                    sessionWriter.clear()
                                },
                                startFromBeginning = startOverNext,
                                restorePositionMs = if (restorePending) restorePositionMs else null,
                                restorePlaying = if (restorePending) restorePlaying else null,
                                restoreSpeed = if (restorePending) restoreSpeed else null,
                                restoreAspectMode = if (restorePending) restoreAspect else null,
                                restoreSubtitleUri = if (restorePending) restoreSubtitle else null,
                                onSessionSnapshot = { position, playing, speed, subtitle, aspect ->
                                    sessionPositionMs = position
                                    sessionPlaying = playing
                                    sessionSpeed = speed
                                    sessionSubtitle = subtitle
                                    sessionAspect = aspect
                                    persistSession()
                                },
                                onRestoreConsumed = {
                                    restorePending = false
                                    restorePositionMs = null
                                    restorePlaying = null
                                    restoreSpeed = null
                                    restoreAspect = null
                                    restoreSubtitle = null
                                },
                                hasNext = playQueue.getOrNull(queueIndex + 1) != null,
                                onPlayNext = {
                                    val next = playQueue.getOrNull(queueIndex + 1)
                                    if (next != null) {
                                        queueIndex += 1
                                        startOverNext = false
                                        sessionPositionMs = 0L
                                        sessionPlaying = true
                                        sessionSubtitle = null
                                        selectedVideo = next
                                        persistSession()
                                    }
                                },
                                hasPrev = queueIndex > 0,
                                onRepeatAdvance = nextRepeatIndex(queueIndex, playQueue.size)?.let { index ->
                                    {
                                        queueIndex = index
                                        startOverNext = true
                                        sessionPositionMs = 0L
                                        sessionPlaying = true
                                        sessionSubtitle = null
                                        selectedVideo = playQueue[index]
                                        persistSession()
                                    }
                                },
                                onPlayPrev = {
                                    val prev = playQueue.getOrNull(queueIndex - 1)
                                    if (prev != null) {
                                        queueIndex -= 1
                                        startOverNext = false
                                        sessionPositionMs = 0L
                                        sessionPlaying = true
                                        sessionSubtitle = null
                                        selectedVideo = prev
                                        persistSession()
                                    }
                                },
                                pipActive = pipActive,
                                onPlaybackActiveChanged = { playbackActive = it },
                                onVideoDimensionsChanged = { width, height ->
                                    pipVideoWidth = width
                                    pipVideoHeight = height
                                },
                            )
                        }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingExternalUri?.let { outState.putString(STATE_PENDING_EXTERNAL, it.toString()) }
        externalUri?.let { outState.putString(STATE_EXTERNAL, it.toString()) }
        pickedUri?.let { outState.putString(STATE_PICKED, it.toString()) }
        streamUrl?.let { outState.putString(STATE_STREAM, it) }
        networkInitialUrl?.let { outState.putString(STATE_NETWORK_INITIAL, it) }
        outState.putBoolean(STATE_NETWORK_OPEN, networkOpen)
        // Write the durable record first, then store a few hundred bytes of
        // volatile state. Never the whole queue: a 500-item session in a
        // Bundle risks TransactionTooLargeException.
        persistSessionNow()
        currentSession()?.let { session ->
            outState.putString(STATE_SESSION, SessionSummary.from(session).encode())
        }
    }

    /**
     * Identity used to claim ownership of the process engine (audit R8-01). The activity
     * records the **instance** it attached rather than re-resolving `peek()` later: the
     * engine may be created after `onStart`, or replaced while the activity lives, and a
     * detach must never hit a holder it never attached to.
     */
    private val engineOwnerKey = Any()

    /** The exact engine instance this activity attached, or null when it owns nothing. */
    private var attachedHolder: PlaybackEngineHolder? = null

    /** Claims ownership of [holder] and records it; idempotent and instance-exact. */
    private fun claimEngine(holder: PlaybackEngineHolder?) {
        if (holder == null) return
        holder.attach(engineOwnerKey)
        attachedHolder = holder
    }

    private fun releaseEngineClaim() {
        val holder = attachedHolder ?: return
        attachedHolder = null
        if (!holder.isClosed()) holder.detach(engineOwnerKey)
    }

    override fun onStart() {
        super.onStart()
        // Audit round 7/8: the activity is an explicit owner of the process engine, so the
        // service can no longer destroy a paused or buffering player that is still on screen.
        claimEngine(PlaybackEngineHolder.peek())
    }

    override fun onStop() {
        super.onStop()
        // Release only if this was the last owner. Deliberately no pause here: leaving the
        // screen must keep the historical playback behaviour. The detach is resolved through
        // the recorded instance, so an engine created after onStart is handled too.
        val holder = attachedHolder
        releaseEngineClaim()
        if (holder != null && !holder.isClosed()) {
            val decision = PlaybackOwnershipPolicy.decide(
                serviceActive = holder.serviceActive,
                activitiesAttached = holder.ownerCount(),
                isPlaying = holder.isPlaying(),
            )
            if (decision == PlaybackOwnershipPolicy.Release.RELEASE) holder.release()
        }
        // A checkpoint may have arrived since the last write; make the durable
        // record match what the user saw when the app left the screen.
        persistSessionNow()
    }

    private fun currentSession(): PlaybackSession? {
        val video = selectedVideo ?: return null
        val items = if (playQueue.isEmpty()) {
            listOf(SessionItem.from(video))
        } else {
            playQueue.map(SessionItem::from)
        }
        if (items.isEmpty()) return null
        val index = when {
            queueIndex in items.indices -> queueIndex
            else -> items.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
        }
        return PlaybackSession(
            items = items,
            index = index,
            positionMs = sessionPositionMs,
            playing = sessionPlaying,
            speed = sessionSpeed,
            subtitleUri = sessionSubtitle,
            aspectMode = sessionAspect,
        )
    }

    private fun persistSession() {
        sessionWriter.schedule(currentSession())
    }

    /** Used where the process may die before a queued write runs (latest-write-wins off-main). */
    private fun persistSessionNow() {
        sessionWriter.scheduleNowAsync(currentSession())
    }

    private fun applySession(session: PlaybackSession) {
        val items = session.items.mapNotNull { item ->
            runCatching { item.toVideoItem() }.getOrNull()
        }
        if (items.isEmpty()) return
        playQueue = items
        queueIndex = session.index.coerceIn(0, items.lastIndex)
        selectedVideo = items[queueIndex]
        sessionPositionMs = session.positionMs
        sessionPlaying = session.playing
        sessionSpeed = session.speed
        sessionSubtitle = session.subtitleUri
        sessionAspect = session.aspectMode
        restorePositionMs = session.positionMs
        restorePlaying = session.playing
        restoreSpeed = session.speed
        restoreAspect = session.aspectMode
        restoreSubtitle = session.subtitleUri
        restorePending = true
    }

    /**
     * Cold-start restoration. Every candidate is probed on the IO dispatcher so
     * a deleted file, a revoked permission or unavailable storage never blocks
     * the UI thread and never reopens a broken entry.
     */
    private fun restoreDurably() {
        lifecycleScope.launch {
            val stored = withContext(Dispatchers.IO) {
                runCatching { sessionStore.load() }.getOrNull()
            } ?: return@launch
            val plan = withContext(Dispatchers.IO) {
                SessionRestore.plan(stored) { probeAvailability(it) }
            }
            plan.message()?.let { message ->
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
            }
            val restored = plan.session
            // S-17 / issue #3: the probe runs off the main thread. If the user
            // already opened something, their choice wins and a late restore
            // must never replace what is on screen — nor delete the record that
            // was written for it.
            val userAlreadyActed = selectedVideo != null || externalUri != null ||
                pickedUri != null || streamUrl != null || pendingExternalUri != null
            if (restored == null) {
                if (!userAlreadyActed) {
                    val current = withContext(Dispatchers.IO) {
                        runCatching { sessionStore.load() }.getOrNull()
                    }
                    // Only remove the exact payload that was probed.
                    if (SessionRestore.mayClearStored(stored, current)) sessionWriter.clear()
                }
                return@launch
            }
            if (userAlreadyActed) return@launch
            if (isPreviewBuild) {
                // G19-01: a stored session in the preview build opens the 4.2 player at the saved
                // index and position instead of the legacy 4.1 screen.
                val items = restored.items.mapNotNull { runCatching { it.toVideoItem() }.getOrNull() }
                if (items.isNotEmpty()) {
                    val sidecars = com.skplayer.app.data.SubtitleSidecars.load(this@MainActivity)
                    launchPlayer4(
                        items.map {
                            com.skplayer.app.ui.player4.MediaEntry.of(it, sidecars.sidecarFor(it))
                        },
                        restored.index.coerceIn(0, items.lastIndex),
                        restored.positionMs,
                    )
                }
            } else {
                applySession(restored)
            }
        }
    }

    private fun probeAvailability(uriString: String): ItemAvailability {
        val uri = runCatching { uriString.toUri() }.getOrNull()
            ?: return ItemAvailability.MISSING
        return when (uri.scheme?.lowercase()) {
            "http", "https", "rtsp", "rtmp", "udp" -> ItemAvailability.AVAILABLE
            "content" -> runCatching {
                contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
            }.fold(
                onSuccess = { open ->
                    if (open) ItemAvailability.AVAILABLE else ItemAvailability.MISSING
                },
                onFailure = { error ->
                    when (error) {
                        is SecurityException -> ItemAvailability.PERMISSION_DENIED
                        is FileNotFoundException -> ItemAvailability.MISSING
                        is IOException -> ItemAvailability.STORAGE_UNAVAILABLE
                        else -> ItemAvailability.STORAGE_UNAVAILABLE
                    }
                },
            )
            "file", null -> {
                val path = uri.path ?: return ItemAvailability.MISSING
                val file = File(path)
                when {
                    !file.exists() -> ItemAvailability.MISSING
                    !file.canRead() -> ItemAvailability.PERMISSION_DENIED
                    else -> ItemAvailability.AVAILABLE
                }
            }
            else -> ItemAvailability.AVAILABLE
        }
    }

    override fun onResume() {
        super.onResume()
        com.skplayer.app.monetization.Premium.refresh()
        permissionGranted = hasVideoPermission(this)
        if (hasResumedOnce) resumeTick++
        hasResumedOnce = true
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipActive = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!playbackActive || isInPictureInPictureMode) return
        // Android 12+ uses setAutoEnterEnabled; older releases enter PiP here.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        enterPipFromActivity()
    }

    private fun enterPipFromActivity() {
        val builder = PictureInPictureParams.Builder()
        pipRatio(pipVideoWidth, pipVideoHeight)?.let { (w, h) ->
            builder.setAspectRatio(Rational(w, h))
        }
        val rect = Rect()
        if (window.decorView.getGlobalVisibleRect(rect)) {
            runCatching { builder.setSourceRectHint(rect) }
        }
        runCatching { enterPictureInPictureMode(builder.build()) }
    }

    /** Opens a shared file in the 4.2 player once storage access is granted. */
    private fun openPendingExternal(granted: Boolean) {
        val uri = pendingExternalUri ?: return
        if (!granted) return
        pendingExternalUri = null
        launchPlayer4(
            listOf(com.skplayer.app.ui.player4.MediaEntry.ofUri(this, uri, playerTitle(uri))),
            0,
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractVideoUri(intent)?.let { uri ->
            if (isPreviewBuild) {
                val granted = (intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
                if (!Player4MediaPolicy.externalOpensImmediately(uri.scheme, granted, hasVideoPermission(this))) {
                    pendingExternalUri = uri
                    return
                }
                launchPlayer4(listOf(com.skplayer.app.ui.player4.MediaEntry.ofUri(this, uri, playerTitle(uri))), 0)
            } else {
                externalUri = uri
            }
        }
    }

    /** True in the preview build, where the integrated 4.2 player is the one that plays. */
    private val isPreviewBuild: Boolean
        get() = BuildConfig.BUILD_TYPE == "preview" || BuildConfig.BUILD_TYPE == "release"

    private fun launchPlayer4(
        entries: List<com.skplayer.app.ui.player4.MediaEntry>,
        index: Int,
        // -1 = resume from the saved position (library "Resume" and external opens).
        // 0 = play from the beginning; positive = explicit restore position.
        startMs: Long = -1L,
    ) {
        runCatching {
            // CLEAR_TOP + SINGLE_TOP: if a 4.2 player is already in this task (the user opened
            // another file while the player was running in the background), reuse it via
            // onNewIntent instead of stacking a second MainActivity + Player4Activity pair.
            // Without it every external VIEW pushed two more activities and kept a second
            // screen-owned ExoPlayer alive behind the new one.
            val intent = com.skplayer.app.ui.player4.Player4Activity
                .intentFor(this, entries, index, startMs)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(intent)
        }
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        startActivity(intent)
    }

    /** P3-033/P3-034/P3-035: one validator for every external entry point. */
    private fun extractVideoUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val data = intent.data ?: return null
        val raw = data.toString()
        if (!StreamLinks.acceptsExternal(data.scheme, intent.type, raw)) return null
        return data
    }

    private companion object {
        const val STATE_EXTERNAL = "state_external_uri"
        const val STATE_PICKED = "state_picked_uri"
        const val STATE_STREAM = "state_stream_url"
        const val STATE_NETWORK_INITIAL = "state_network_initial"
        const val STATE_NETWORK_OPEN = "state_network_open"
        const val STATE_SESSION = "state_playback_session_summary_v1"
        const val STATE_PENDING_EXTERNAL = "state_pending_external"
    }
}

private fun playerTitle(uri: Uri): String {
    val scheme = uri.scheme?.lowercase()
    if (scheme == "http" || scheme == "https" || scheme == "rtsp") {
        return streamTitle(uri.toString())
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
}

private fun streamTitle(url: String): String {
    val parsed = url.toUri()
    val last = parsed.lastPathSegment
        ?.substringBefore('?')
        ?.takeIf { it.isNotBlank() && it != "/" }
    // Titles come from the path, which can also carry opaque tokens.
    return UriSafety.sanitize(last ?: parsed.host ?: "Network stream")
}

/**
 * P3-030/P4-074: the permission set for each storage model, in one place so it
 * can be unit tested without a device.
 *
 * InlinedApi is safe here: the constants are only permission name strings and
 * the caller always branches on [Build.VERSION.SDK_INT] before using them.
 */
object PermissionPolicy {
    @SuppressLint("InlinedApi")
    fun required(sdkInt: Int): Array<String> = when {
        sdkInt >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        sdkInt >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun requiredPermissions(): Array<String> =
    PermissionPolicy.required(Build.VERSION.SDK_INT)

private fun hasVideoPermission(context: Context): Boolean {
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED

    return when {
        Build.VERSION.SDK_INT >= 34 -> granted(Manifest.permission.READ_MEDIA_VIDEO) ||
            granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> granted(Manifest.permission.READ_MEDIA_VIDEO)
        else -> granted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

@Composable
private fun PermissionScreen(
    denied: Boolean,
    onGrant: () -> Unit,
    onChooseFile: () -> Unit,
    onSettings: () -> Unit,
    onPlayLink: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val b2Prefs = remember { com.skplayer.app.ui.b2.B2Prefs(context) }
    val entitlementRev by com.skplayer.app.playback.PremiumEntitlement.revisionFlow.collectAsState()
    val premiumActive = remember(entitlementRev) {
        com.skplayer.app.playback.PremiumEntitlement.isActive(context)
    }
    val effectivePalette = com.skplayer.app.ui.b2.accessiblePalette(b2Prefs.paletteId, premiumActive).id
    val light = b2Prefs.themeLight
    com.skplayer.app.ui.b2.B2Theme(light = light, paletteId = effectivePalette) {
        val c = com.skplayer.app.ui.b2.LocalB2Colors.current
        Box(
            Modifier
                .fillMaxSize()
                .background(c.bg),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                SKLogo(size = 88.dp)
                Spacer(Modifier.height(16.dp))
                Text(
                    "SK Player",
                    color = c.text,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                // G19-06: decorative caption is not announced by TalkBack.
                Text(
                    "OFFLINE LOCAL VIDEO PLAYER",
                    color = c.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp,
                    modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics {},
                )
                Spacer(Modifier.height(24.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.surface)
                        .border(1.dp, c.line, RoundedCornerShape(20.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Storage access",
                        color = c.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Storage access is needed to list the videos on this phone. You can also open a single video below with 'Choose video'.",
                        color = c.text2,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))
                    com.skplayer.app.ui.b2.B2Button(
                        text = "Grant access",
                        onClick = onGrant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (denied) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "If the permission prompt no longer appears, allow video access from the app settings below.",
                            color = c.muted,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    com.skplayer.app.ui.b2.B2Button(
                        text = "Choose video",
                        onClick = onChooseFile,
                        kind = com.skplayer.app.ui.b2.B2ButtonKind.Ghost,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    com.skplayer.app.ui.b2.B2TextButton(
                        text = "Play a network link",
                        onClick = onPlayLink,
                    )
                    com.skplayer.app.ui.b2.B2TextButton(
                        text = "Open app settings",
                        onClick = onSettings,
                        color = c.muted,
                    )
                }
                Spacer(Modifier.height(16.dp))
                // G19-06: decorative footer is not announced by TalkBack.
                Text(
                    "Local video · Subtitles · Picture-in-picture",
                    color = c.muted,
                    fontSize = 10.5.sp,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

/** Rebuilds a library item from a durable session record. */
private fun SessionItem.toVideoItem(): VideoItem = VideoItem(
    id = id,
    uri = uri.toUri(),
    name = name,
    durationMs = 0L,
    sizeBytes = 0L,
)
