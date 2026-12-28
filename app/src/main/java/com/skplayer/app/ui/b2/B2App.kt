@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.b2

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.skplayer.app.data.HiddenFoldersStore
import com.skplayer.app.data.LibraryFailureReason
import com.skplayer.app.data.LibraryScanException
import com.skplayer.app.data.PlaybackHistory
import com.skplayer.app.data.ResumePoint
import com.skplayer.app.data.StreamEntry
import com.skplayer.app.data.StreamLibrary
import com.skplayer.app.data.StreamStore
import com.skplayer.app.data.SubtitleSidecar
import com.skplayer.app.data.SubtitleSidecars
import com.skplayer.app.data.VideoItem
import com.skplayer.app.data.VideoRepository
import com.skplayer.app.playback.BackgroundPlayback
import com.skplayer.app.playback.PremiumEntitlement
import com.skplayer.app.monetization.LauncherIcon
import com.skplayer.app.monetization.Premium
import com.skplayer.app.playback.StreamBoostDiagnostics
import com.skplayer.app.playback.StreamBoostDiagnosticsStore
import com.skplayer.app.playback.StreamBoostPrefs
import com.skplayer.app.readClipboardLink
import com.skplayer.app.ui.AboutLegalDialog
import com.skplayer.app.ui.LibrarySort
import com.skplayer.app.ui.loadSortMode
import com.skplayer.app.ui.player4.Player4Prefs
import com.skplayer.app.ui.saveSortMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface B2SheetState {
    data class FolderOptions(val key: String) : B2SheetState
    data class VideoOptions(val id: Long) : B2SheetState
    data object Sort : B2SheetState
    data class VideoDetails(val id: Long) : B2SheetState
    data class Rename(val id: Long) : B2SheetState
    data class Delete(val id: Long) : B2SheetState
    data object ClearHistory : B2SheetState
}

private data class B2Snack(
    val id: Int,
    val text: String,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null,
)

private data class B2LibraryData(
    val videos: List<VideoItem>,
    val hidden: Set<String>,
    val subtitleLabels: Map<Long, String>,
    val subtitleSidecars: Map<Long, SubtitleSidecar>,
    val resumes: Map<Long, ResumePoint>,
)

/**
 * Final B2 native UI: folders-only Home, three-tab shell, unified folder/video context menus,
 * compact Settings with real subpages, flagship Network page and real MediaStore actions.
 *
 * Playback remains the approved 4.2 Player4Activity; this screen only launches it with the real
 * queue and never reimplements playback chrome.
 */
@Composable
fun B2App(
    onPlayLocal: (VideoItem, List<VideoItem>, Boolean, Map<Long, SubtitleSidecar>) -> Unit,
    onPlayStream: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { B2Prefs(context) }
    val streamStore = remember { StreamStore(context) }
    val playerPrefs = remember { Player4Prefs(context) }

    var light by remember { mutableStateOf(prefs.themeLight) }
    var selectedPalette by remember { mutableStateOf(prefs.paletteId) }
    val premiumActive = PremiumEntitlement.isActive(context)
    var previewPaletteId by remember { mutableStateOf<String?>(null) }
    val previewPalette = previewPaletteId?.let { id ->
        b2Palette(id).takeIf { it.requiresPremium() && !premiumActive }
    }
    val paletteId = previewPalette?.id ?: accessiblePalette(selectedPalette, premiumActive).id
    val effectiveLight = if (previewPalette?.id == "amoled") false else light
    var viewMode by remember { mutableStateOf(prefs.viewMode) }
    var sort by remember { mutableStateOf(loadSortMode(context)) }
    var tab by rememberSaveable { mutableStateOf(B2Tab.HOME) }
    var folderKey by rememberSaveable { mutableStateOf<String?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var settingsPage by rememberSaveable { mutableStateOf(B2SettingsPage.ROOT) }
    var showLegal by remember { mutableStateOf(false) }

    var videos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var hiddenKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var subtitleLabels by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var subtitleSidecars by remember { mutableStateOf<Map<Long, SubtitleSidecar>>(emptyMap()) }
    var resumes by remember { mutableStateOf<Map<Long, ResumePoint>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var lastRefreshed by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var refreshOnResume by remember { mutableStateOf(false) }
    var lifecycleResumed by remember { mutableStateOf(true) }

    var resumeEnabled by remember { mutableStateOf(playerPrefs.resumeEnabled) }
    var autoPlayNext by remember { mutableStateOf(playerPrefs.autoPlayNext) }
    var backgroundAudio by remember { mutableStateOf(BackgroundPlayback.isEnabled(context)) }
    var pendingBackgroundEnable by remember { mutableStateOf(false) }

    var streamEntries by remember { mutableStateOf<List<StreamEntry>>(emptyList()) }
    var urlInput by rememberSaveable { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }
    val streamBoostPrefs = remember { StreamBoostPrefs(context) }
    var streamBoostEnabled by remember { mutableStateOf(streamBoostPrefs.enabled) }
    var proExtended by remember { mutableStateOf(streamBoostPrefs.proExtended) }
    var proDiskCache by remember { mutableStateOf(streamBoostPrefs.proDiskCache) }
    var diagnostics by remember { mutableStateOf<StreamBoostDiagnostics?>(null) }
    var proSheet by remember { mutableStateOf(false) }

    var sheet by remember { mutableStateOf<B2SheetState?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }
    var fileBusy by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<PendingFileAction?>(null) }

    var snack by remember { mutableStateOf<B2Snack?>(null) }
    var snackSeq by remember { mutableIntStateOf(0) }

    fun showSnack(text: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        snackSeq += 1
        snack = B2Snack(snackSeq, text, actionLabel, action)
    }

    LaunchedEffect(snack?.id) {
        val current = snack ?: return@LaunchedEffect
        delay(if (current.actionLabel != null) 6500L else 3500L)
        if (snack?.id == current.id) snack = null
    }

    // Load the real library, hidden-folder set, subtitle sidecars, and resume snapshot off-main.
    LaunchedEffect(refreshTick) {
        if (videos.isEmpty()) loading = true
        val outcome = withContext(Dispatchers.IO) {
            runCatching {
                val loaded = VideoRepository.loadVideos(context)
                val hidden = HiddenFoldersStore.load(context, loaded)
                val subtitles = SubtitleSidecars.load(context)
                val lookup = PlaybackHistory.snapshot(context)
                val labels = loaded.mapNotNull { item ->
                    subtitles.labelFor(item)?.let { item.id to it }
                }.toMap()
                val sidecars = loaded.mapNotNull { item ->
                    subtitles.sidecarFor(item)?.let { item.id to it }
                }.toMap()
                val points = loaded.mapNotNull { item ->
                    lookup.pointFor(item.uri)?.let { item.id to it }
                }.toMap()
                B2LibraryData(loaded, hidden, labels, sidecars, points)
            }
        }
        outcome.onSuccess { data ->
            videos = data.videos
            hiddenKeys = data.hidden
            subtitleLabels = data.subtitleLabels
            subtitleSidecars = data.subtitleSidecars
            resumes = data.resumes
            loading = false
            loadError = null
            nowMs = System.currentTimeMillis()
            lastRefreshed = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        }.onFailure { error ->
            loading = false
            val reason = (error as? LibraryScanException)?.reason
            loadError = when (reason) {
                LibraryFailureReason.PERMISSION -> "Storage access is needed to read videos on this device."
                LibraryFailureReason.UNAVAILABLE -> "The video library is not available right now."
                else -> "Could not read the video library. Try refreshing."
            }
        }
    }

    // Refresh after returning from the player so resume positions and library edits are current.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    refreshOnResume = true
                    lifecycleResumed = false
                }
                Lifecycle.Event.ON_RESUME -> {
                    lifecycleResumed = true
                    if (refreshOnResume) {
                        refreshOnResume = false
                        refreshTick += 1
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        streamEntries = withContext(Dispatchers.IO) { streamStore.load() }
        nowMs = System.currentTimeMillis()
    }

    // Transient theme preview lives only on Appearance and never survives entitlement changes.
    LaunchedEffect(tab, settingsPage, premiumActive) {
        if (tab != B2Tab.SETTINGS || settingsPage != B2SettingsPage.APPEARANCE || premiumActive) {
            previewPaletteId = null
        }
    }

    LaunchedEffect(tab, refreshTick, lifecycleResumed) {
        if (tab == B2Tab.NETWORK && lifecycleResumed) {
            // G24-11: keep the card live while the Network tab is open (live engine when
            // available, otherwise the persisted last-session snapshot) and refresh relative times.
            while (true) {
                diagnostics = withContext(Dispatchers.IO) {
                    val live = com.skplayer.app.playback.PlaybackEngineHolder.peek()
                        ?.takeIf { holder -> !holder.isClosed() }
                        ?.backend?.diagnosticsState?.value
                    live ?: StreamBoostDiagnosticsStore(context).load()
                }
                nowMs = System.currentTimeMillis()
                delay(2_000L)
            }
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (pendingBackgroundEnable) {
            pendingBackgroundEnable = false
            if (granted) {
                backgroundAudio = true
                BackgroundPlayback.setEnabled(context, true)
            } else {
                backgroundAudio = false
                BackgroundPlayback.setEnabled(context, false)
                showSnack("Background audio needs notification permission")
            }
        }
    }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val action = pendingAction
        pendingAction = null
        if (action == null) return@rememberLauncherForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            scope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    B2Files.completePending(context.applicationContext, action)
                }
                when (outcome) {
                    B2FileResult.Done -> {
                        refreshTick += 1
                        showSnack(
                            if (action.kind == PendingFileAction.Kind.RENAME) {
                                "Renamed to ${action.newName.orEmpty()}"
                            } else {
                                "Video deleted"
                            }
                        )
                    }
                    is B2FileResult.Failed -> showSnack(outcome.message)
                    is B2FileResult.NeedsConsent -> showSnack("Permission was not granted")
                }
            }
        } else {
            showSnack(
                if (action.kind == PendingFileAction.Kind.RENAME) "Rename cancelled" else "Delete cancelled"
            )
        }
    }

    fun launchConsent(sender: android.content.IntentSender) {
        runCatching {
            consentLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }.onFailure {
            pendingAction = null
            showSnack("Could not open the system permission dialog")
        }
    }

    val visibleFolders = remember(videos, hiddenKeys, sort) {
        B2LibraryPolicy.visibleFolders(videos, hiddenKeys, sort)
    }
    val hiddenFolders = remember(videos, hiddenKeys, sort) {
        B2LibraryPolicy.hiddenFolders(videos, hiddenKeys, sort)
    }
    val folderNames = remember(videos) {
        val names = HashMap<String, String>()
        videos.forEach { video ->
            val key = B2LibraryPolicy.folderKey(video)
            if (key !in names) names[key] = B2LibraryPolicy.folderName(key, videos)
        }
        names
    }
    val currentFolder = visibleFolders.firstOrNull { it.key == folderKey }
    val searchResults = remember(videos, hiddenKeys, query, sort, subtitleLabels) {
        B2LibraryPolicy.search(videos, hiddenKeys, query, sort, subtitleLabels)
    }
    val recentStreams = remember(streamEntries) { StreamLibrary.recents(streamEntries) }
    val favourites = remember(streamEntries) { StreamLibrary.favourites(streamEntries) }
    val sortLabel = B2LibraryPolicy.sortLabel(sort)

    fun persistHidden(next: Set<String>) {
        hiddenKeys = next
        HiddenFoldersStore.save(context, next)
    }

    fun hideFolder(key: String, name: String) {
        val before = hiddenKeys
        if (key in before) return
        persistHidden(before + key)
        if (folderKey == key) folderKey = null
        sheet = null
        showSnack("\"$name\" hidden", "Undo") {
            persistHidden(before)
            snack = null
        }
    }

    fun unhideFolder(key: String, name: String) {
        val before = hiddenKeys
        if (key !in before) return
        persistHidden(before - key)
        showSnack("\"$name\" visible again", "Undo") {
            persistHidden(before)
            snack = null
        }
    }

    fun unhideAll() {
        val before = hiddenKeys
        if (before.isEmpty()) return
        persistHidden(emptySet())
        showSnack("${before.size} folder${if (before.size == 1) "" else "s"} visible again", "Undo") {
            persistHidden(before)
            snack = null
        }
    }

    fun openFolder(key: String) {
        tab = B2Tab.HOME
        searchOpen = false
        query = ""
        folderKey = key
        sheet = null
    }

    fun playVideo(video: VideoItem, fromStart: Boolean) {
        sheet = null
        refreshOnResume = true
        val queue = B2LibraryPolicy.videosInFolder(videos, B2LibraryPolicy.folderKey(video), sort)
        onPlayLocal(video, queue, fromStart, subtitleSidecars)
    }

    fun shareVideo(video: VideoItem) {
        sheet = null
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, video.uri)
                clipData = ClipData.newRawUri(video.name, video.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Share ${video.name}"))
        }.onFailure { showSnack("No app can share this video") }
    }

    fun startRename(video: VideoItem) {
        renameInput = video.name
        renameError = null
        sheet = B2SheetState.Rename(video.id)
    }

    fun confirmRename(video: VideoItem) {
        if (fileBusy) return
        val error = B2LibraryPolicy.renameError(renameInput)
        if (error != null) {
            renameError = error
            return
        }
        fileBusy = true
        val targetName = renameInput.trim()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                B2Files.rename(context.applicationContext, video.uri, targetName)
            }
            fileBusy = false
            when (result) {
                B2FileResult.Done -> {
                    sheet = null
                    refreshTick += 1
                    showSnack("Renamed to $targetName")
                }
                is B2FileResult.NeedsConsent -> {
                    pendingAction = PendingFileAction(PendingFileAction.Kind.RENAME, video.uri, targetName)
                    sheet = null
                    launchConsent(result.sender)
                }
                is B2FileResult.Failed -> renameError = result.message
            }
        }
    }

    fun confirmDelete(video: VideoItem) {
        if (fileBusy) return
        fileBusy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                B2Files.delete(context.applicationContext, video.uri)
            }
            fileBusy = false
            when (result) {
                B2FileResult.Done -> {
                    sheet = null
                    refreshTick += 1
                    showSnack("Video deleted")
                }
                is B2FileResult.NeedsConsent -> {
                    pendingAction = PendingFileAction(PendingFileAction.Kind.DELETE, video.uri)
                    sheet = null
                    launchConsent(result.sender)
                }
                is B2FileResult.Failed -> {
                    sheet = null
                    showSnack(result.message)
                }
            }
        }
    }

    fun saveStreams(next: List<StreamEntry>) {
        streamEntries = next
        runCatching { streamStore.save(next) }
    }

    fun playUrl() {
        val parsed = StreamLibrary.parse(urlInput).getOrElse {
            urlError = it.message ?: "That doesn't look like a valid link."
            return
        }
        urlError = null
        val now = System.currentTimeMillis()
        nowMs = now
        saveStreams(StreamLibrary.recordPlayed(streamEntries, parsed, now))
        onPlayStream(parsed.url, parsed.title)
    }

    fun playStream(entry: StreamEntry) {
        val parsed = StreamLibrary.parse(entry.url).getOrNull()
        if (parsed == null) {
            showSnack("This stream link is no longer valid")
            saveStreams(StreamLibrary.removeRecent(streamEntries, entry.url))
            return
        }
        val now = System.currentTimeMillis()
        nowMs = now
        saveStreams(StreamLibrary.recordPlayed(streamEntries, parsed, now))
        onPlayStream(parsed.url, parsed.title)
    }

    fun pasteUrl() {
        val pasted = readClipboardLink(context)
        if (pasted == null) {
            urlError = "Clipboard has no supported http, https or rtsp link."
            return
        }
        urlInput = pasted
        urlError = null
    }

    fun clearHistory() {
        scope.launch {
            withContext(Dispatchers.IO) { PlaybackHistory.clearAll(context) }
            sheet = null
            refreshTick += 1
            showSnack("Playback history cleared")
        }
    }

    fun selectTab(next: B2Tab) {
        sheet = null
        tab = next
        folderKey = null
        searchOpen = false
        query = ""
        if (next == B2Tab.SETTINGS) settingsPage = B2SettingsPage.ROOT
    }

    // Close a sheet whose target disappeared after a refresh (deleted file/folder).
    LaunchedEffect(videos, hiddenKeys, sheet) {
        when (val current = sheet) {
            is B2SheetState.FolderOptions -> {
                if (visibleFolders.none { it.key == current.key } && hiddenFolders.none { it.key == current.key }) {
                    sheet = null
                }
            }
            is B2SheetState.VideoOptions -> if (videos.none { it.id == current.id }) sheet = null
            is B2SheetState.VideoDetails -> if (videos.none { it.id == current.id }) sheet = null
            is B2SheetState.Rename -> if (videos.none { it.id == current.id }) sheet = null
            is B2SheetState.Delete -> if (videos.none { it.id == current.id }) sheet = null
            else -> Unit
        }
    }

    val canNavigateBack = previewPaletteId != null ||
        searchOpen ||
        (tab == B2Tab.HOME && currentFolder != null) ||
        tab != B2Tab.HOME ||
        (tab == B2Tab.SETTINGS && settingsPage != B2SettingsPage.ROOT)
    BackHandler(enabled = sheet == null && !showLegal && !proSheet && canNavigateBack) {
        when {
            previewPaletteId != null -> previewPaletteId = null
            tab == B2Tab.SETTINGS && settingsPage != B2SettingsPage.ROOT -> settingsPage = B2SettingsPage.ROOT
            tab != B2Tab.HOME -> tab = B2Tab.HOME
            searchOpen -> {
                searchOpen = false
                query = ""
            }
            folderKey != null -> folderKey = null
        }
    }

    B2Theme(light = effectiveLight, paletteId = paletteId) {
        B2SystemBars(light = effectiveLight)
        B2Shell(
            active = tab,
            onSelectTab = { selectTab(it) },
            topBar = {
                when {
                    tab == B2Tab.HOME && searchOpen -> B2SearchTopBar(
                        query = query,
                        onQueryChange = { query = it },
                        onBack = {
                            searchOpen = false
                            query = ""
                        },
                        onClear = { query = "" },
                    )
                    tab == B2Tab.HOME && currentFolder != null -> B2TopBar(
                        title = currentFolder.name,
                        subtitle = "${B2LibraryPolicy.formatCount(currentFolder.count)} · ${B2LibraryPolicy.formatBytes(currentFolder.totalBytes)}",
                        onBack = { folderKey = null },
                        backLabel = "Back to folders",
                        actions = {
                            B2IconButton(
                                icon = Icons.Rounded.Sort,
                                contentDescription = "Sort videos: $sortLabel",
                                onClick = { sheet = B2SheetState.Sort },
                            )
                            B2IconButton(
                                icon = Icons.Rounded.Search,
                                contentDescription = "Search videos",
                                onClick = {
                                    searchOpen = true
                                    query = ""
                                },
                            )
                        },
                    )
                    tab == B2Tab.HOME -> B2TopBar(
                        title = "SK Player",
                        subtitle = "${visibleFolders.size} folder${if (visibleFolders.size == 1) "" else "s"} · sorted by $sortLabel",
                        brand = true,
                        actions = {
                            B2IconButton(
                                icon = Icons.Rounded.Search,
                                contentDescription = "Search videos",
                                onClick = {
                                    tab = B2Tab.HOME
                                    searchOpen = true
                                    query = ""
                                },
                            )
                            B2IconButton(
                                icon = Icons.Rounded.Sort,
                                contentDescription = "Sort folders: $sortLabel",
                                onClick = { sheet = B2SheetState.Sort },
                            )
                            B2IconButton(
                                icon = if (viewMode == B2ViewMode.GRID) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = if (viewMode == B2ViewMode.GRID) "Switch to list view" else "Switch to grid view",
                                onClick = {
                                    viewMode = if (viewMode == B2ViewMode.GRID) B2ViewMode.LIST else B2ViewMode.GRID
                                    prefs.viewMode = viewMode
                                },
                            )
                        },
                    )
                    tab == B2Tab.NETWORK -> B2TopBar(title = "Network", subtitle = "Stream any link")
                    else -> {
                        val subtitle = when (settingsPage) {
                            B2SettingsPage.HIDDEN -> if (hiddenFolders.isEmpty()) "None hidden" else "${hiddenFolders.size} hidden"
                            B2SettingsPage.APPEARANCE -> "${b2Palette(paletteId).name} · ${if (light) "Light" else "Dark"}"
                            else -> settingsPage.subtitle
                        }
                        B2TopBar(
                            title = settingsPage.title,
                            subtitle = subtitle,
                            onBack = if (settingsPage != B2SettingsPage.ROOT) {
                                { settingsPage = B2SettingsPage.ROOT }
                            } else null,
                            backLabel = "Back to settings",
                        )
                    }
                }
            },
            content = {
                when {
                    tab == B2Tab.HOME && searchOpen -> B2SearchContent(
                        query = query,
                        folders = visibleFolders,
                        results = searchResults,
                        folderNames = folderNames,
                        subtitleLabels = subtitleLabels,
                        resumes = resumes,
                        resumeEnabled = resumeEnabled,
                        nowMs = nowMs,
                        onSearchChip = { query = it },
                        onPlay = { video, fromStart -> playVideo(video, fromStart) },
                        onVideoMenu = { video -> sheet = B2SheetState.VideoOptions(video.id) },
                    )
                    tab == B2Tab.HOME && currentFolder != null -> B2FolderContent(
                        videos = currentFolder.videos,
                        folderNames = folderNames,
                        subtitleLabels = subtitleLabels,
                        resumes = resumes,
                        resumeEnabled = resumeEnabled,
                        nowMs = nowMs,
                        sortLabel = sortLabel,
                        onPlay = { video, fromStart -> playVideo(video, fromStart) },
                        onVideoMenu = { video -> sheet = B2SheetState.VideoOptions(video.id) },
                        onBackToFolders = { folderKey = null },
                    )
                    tab == B2Tab.HOME -> when {
                        loading && videos.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(color = LocalB2Colors.current.accent)
                                Text("Loading library…", color = LocalB2Colors.current.muted, fontSize = 12.sp)
                            }
                        }
                        loadError != null && videos.isEmpty() -> B2EmptyState(
                            icon = Icons.Rounded.Search,
                            title = "Library unavailable",
                            body = loadError.orEmpty(),
                            actionText = "Try again",
                            onAction = { refreshTick += 1 },
                        )
                        else -> B2HomeContent(
                            folders = visibleFolders,
                            viewMode = viewMode,
                            onOpenFolder = { openFolder(it) },
                            onFolderMenu = { sheet = B2SheetState.FolderOptions(it) },
                        )
                    }
                    tab == B2Tab.NETWORK -> B2NetworkContent(
                        urlInput = urlInput,
                        urlError = urlError,
                        recentStreams = recentStreams,
                        favourites = favourites,
                        streamBoostEnabled = streamBoostEnabled,
                        proExtended = proExtended,
                        proDiskCache = proDiskCache,
                        premiumActive = premiumActive,
                        diagnostics = diagnostics,
                        nowMs = nowMs,
                        onUrlChange = {
                            urlInput = it
                            if (urlError != null) urlError = null
                        },
                        onPlayUrl = { playUrl() },
                        onPaste = { pasteUrl() },
                        onClearUrl = {
                            urlInput = ""
                            urlError = null
                        },
                        onPlayStream = { playStream(it) },
                        onToggleFavourite = { saveStreams(StreamLibrary.toggleFavourite(streamEntries, it.url)) },
                        onRemoveRecent = { saveStreams(StreamLibrary.removeRecent(streamEntries, it.url)) },
                        onClearRecents = { saveStreams(StreamLibrary.clearRecents(streamEntries)) },
                        onStreamBoostChange = {
                            streamBoostEnabled = it
                            streamBoostPrefs.enabled = it
                        },
                        onProExtendedChange = {
                            proExtended = it
                            streamBoostPrefs.proExtended = it
                        },
                        onProDiskCacheChange = {
                            proDiskCache = it
                            streamBoostPrefs.proDiskCache = it
                        },
                        onOpenPro = { proSheet = true },
                    )
                    else -> when (settingsPage) {
                        B2SettingsPage.ROOT -> B2SettingsRootContent(
                            onPremium = { proSheet = true },
                            premiumActive = premiumActive,
                            paletteName = b2Palette(paletteId).name,
                            light = light,
                            resumeEnabled = resumeEnabled,
                            autoPlayNext = autoPlayNext,
                            backgroundAudio = backgroundAudio,
                            hiddenCount = hiddenFolders.size,
                            onOpen = { settingsPage = it },
                        )
                        B2SettingsPage.APPEARANCE -> B2AppearanceContent(
                            light = effectiveLight,
                            paletteId = paletteId,
                            premiumActive = premiumActive,
                            previewId = previewPaletteId,
                            onThemeChange = { wantedLight ->
                                // Switching to Light while previewing Midnight AMOLED exits the
                                // dark-only preview so the user sees immediate visual feedback
                                // instead of mutating a hidden preference.
                                if (wantedLight && previewPalette?.id == "amoled") {
                                    previewPaletteId = null
                                }
                                light = wantedLight
                                prefs.themeLight = wantedLight
                            },
                            onPaletteChange = {
                                previewPaletteId = null
                                if (b2Palette(it).requiresPremium() && !premiumActive) {
                                    previewPaletteId = it
                                } else {
                                    selectedPalette = it
                                    prefs.paletteId = it
                                    if (it == "amoled") {
                                        light = false
                                        prefs.themeLight = false
                                    }
                                }
                            },
                            onPreviewPalette = { id -> previewPaletteId = id },
                            onEndPreview = { previewPaletteId = null },
                            onUnlockPremium = { proSheet = true },
                        )
                        B2SettingsPage.PLAYBACK -> B2PlaybackSettingsContent(
                            resumeEnabled = resumeEnabled,
                            autoPlayNext = autoPlayNext,
                            backgroundAudio = backgroundAudio,
                            onResumeChange = {
                                resumeEnabled = it
                                playerPrefs.resumeEnabled = it
                            },
                            onAutoPlayNextChange = {
                                autoPlayNext = it
                                playerPrefs.autoPlayNext = it
                            },
                            onBackgroundChange = { enabled ->
                                if (enabled) {
                                    if (android.os.Build.VERSION.SDK_INT >= 33 && !com.skplayer.app.ui.player4.Player4NotificationService.canPost(context)) {
                                        pendingBackgroundEnable = true
                                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        backgroundAudio = true
                                        BackgroundPlayback.setEnabled(context, true)
                                    }
                                } else {
                                    backgroundAudio = false
                                    BackgroundPlayback.setEnabled(context, false)
                                    // Same teardown as the player's background-audio switch: hide the
                                    // notification and release a live process engine so audio cannot
                                    // continue with the setting off.
                                    runCatching {
                                        com.skplayer.app.ui.player4.Player4NotificationService.hide(context)
                                    }
                                    runCatching {
                                        com.skplayer.app.playback.PlaybackEngineHolder.peek()
                                            ?.takeIf { holder -> !holder.isClosed() }
                                            ?.release()
                                    }
                                }
                            },
                        )
                        B2SettingsPage.LIBRARY -> B2LibrarySettingsContent(
                            lastRefreshed = lastRefreshed,
                            onRefresh = {
                                refreshTick += 1
                                showSnack("Refreshing library…")
                            },
                            onClearHistory = { sheet = B2SheetState.ClearHistory },
                        )
                        B2SettingsPage.HIDDEN -> B2HiddenFoldersContent(
                            hiddenFolders = hiddenFolders,
                            onUnhide = { key ->
                                val folder = hiddenFolders.firstOrNull { it.key == key }
                                if (folder != null) unhideFolder(folder.key, folder.name)
                            },
                            onUnhideAll = { unhideAll() },
                        )
                        B2SettingsPage.ABOUT -> B2AboutContent(onOpenLegal = { showLegal = true })
                    }
                }
            },
            overlays = {
                when (val current = sheet) {
                    is B2SheetState.FolderOptions -> {
                        val folder = visibleFolders.firstOrNull { it.key == current.key }
                            ?: hiddenFolders.firstOrNull { it.key == current.key }
                        if (folder != null) {
                            FolderOptionsSheet(
                                folder = folder,
                                folderIsHidden = folder.key in hiddenKeys,
                                onDismiss = { sheet = null },
                                onOpen = { openFolder(folder.key) },
                                onHide = { hideFolder(folder.key, folder.name) },
                            )
                        }
                    }
                    is B2SheetState.VideoOptions -> {
                        val video = videos.firstOrNull { it.id == current.id }
                        if (video != null) {
                            val key = B2LibraryPolicy.folderKey(video)
                            val name = folderNames[key]
                            VideoOptionsSheet(
                                video = video,
                                folderName = name,
                                subtitleLabel = subtitleLabels[video.id],
                                resume = resumes[video.id],
                                resumeEnabled = resumeEnabled,
                                onDismiss = { sheet = null },
                                onPlay = {
                                    val resume = resumes[video.id]
                                    val completed = resume != null && video.durationMs > 0L &&
                                        !PlaybackHistory.shouldResume(resume.positionMs, video.durationMs)
                                    playVideo(video, completed)
                                },
                                onPlayFromBeginning = { playVideo(video, true) },
                                onDetails = { sheet = B2SheetState.VideoDetails(video.id) },
                                onShare = { shareVideo(video) },
                                onRename = { startRename(video) },
                                onHideFolder = {
                                    hideFolder(key, name ?: "folder")
                                    if (folderKey == key) folderKey = null
                                },
                                onDelete = { sheet = B2SheetState.Delete(video.id) },
                            )
                        }
                    }
                    B2SheetState.Sort -> SortSheet(
                        current = sort,
                        onDismiss = { sheet = null },
                        onSelect = {
                            sort = it
                            saveSortMode(context, it)
                            sheet = null
                        },
                    )
                    is B2SheetState.VideoDetails -> {
                        val video = videos.firstOrNull { it.id == current.id }
                        if (video != null) {
                            VideoDetailsSheet(
                                video = video,
                                folderName = folderNames[B2LibraryPolicy.folderKey(video)],
                                subtitleLabel = subtitleLabels[video.id],
                                onDismiss = { sheet = null },
                            )
                        }
                    }
                    is B2SheetState.Rename -> {
                        val video = videos.firstOrNull { it.id == current.id }
                        if (video != null) {
                            RenameSheet(
                                video = video,
                                folderName = folderNames[B2LibraryPolicy.folderKey(video)],
                                subtitleLabel = subtitleLabels[video.id],
                                input = renameInput,
                                error = renameError,
                                busy = fileBusy,
                                onInputChange = {
                                    renameInput = it
                                    renameError = null
                                },
                                onCancel = { if (!fileBusy) sheet = null },
                                onConfirm = { confirmRename(video) },
                            )
                        }
                    }
                    is B2SheetState.Delete -> {
                        val video = videos.firstOrNull { it.id == current.id }
                        if (video != null) {
                            DeleteSheet(
                                video = video,
                                folderName = folderNames[B2LibraryPolicy.folderKey(video)],
                                subtitleLabel = subtitleLabels[video.id],
                                busy = fileBusy,
                                onCancel = { if (!fileBusy) sheet = null },
                                onConfirm = { confirmDelete(video) },
                            )
                        }
                    }
                    B2SheetState.ClearHistory -> ClearHistorySheet(
                        onCancel = { sheet = null },
                        onConfirm = { clearHistory() },
                    )
                    null -> Unit
                }
                if (proSheet) {
                    ProInfoSheet(
                        premiumActive = premiumActive,
                        onDismiss = { proSheet = false },
                    )
                }
                if (showLegal) {
                    AboutLegalDialog(show = true, onClose = { showLegal = false })
                }
                if (sheet == null && !showLegal) {
                    snack?.let { current ->
                        B2Snackbar(
                            message = current.text,
                            actionLabel = current.actionLabel,
                            onAction = current.action,
                            onDismiss = { if (snack?.id == current.id) snack = null },
                        )
                    }
                }
            },
        )
    }
}

@Composable
internal fun ProInfoSheet(premiumActive: Boolean, onDismiss: () -> Unit) {
    val c = LocalB2Colors.current
    val activity = findActivity(LocalContext.current)
    B2Sheet(onDismiss = onDismiss, title = "SK Player Premium") {
        Text("One purchase for life", color = c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Ad-free playback, StreamBoost Pro, all current and future Premium themes, and advanced playback tools. No subscription.",
            color = c.text2, fontSize = 14.sp, lineHeight = 20.sp,
        )
        Spacer(Modifier.height(12.dp))
        Text(if (premiumActive) "Premium active" else Premium.message, color = c.text, fontSize = 14.sp)
        if (premiumActive && Premium.ownerNotice.isNotBlank()) {
            Text(Premium.ownerNotice, color = c.text2, fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
        if (!premiumActive) {
            B2Button(
                text = Premium.price?.let { "Unlock Premium · $it" } ?: "Price unavailable",
                enabled = activity != null && Premium.available,
                onClick = { activity?.let { Premium.buy(it) } },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        if (premiumActive) {
            val app = LocalContext.current.applicationContext
            val prefs = remember { StreamBoostPrefs(app) }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var cap by remember { mutableIntStateOf(prefs.cacheMiB) }
            var emerald by remember { mutableStateOf(LauncherIcon.emerald(app)) }
            var feedback by remember { mutableStateOf("") }
            var clearing by remember { mutableStateOf(false) }
            var applyingLimit by remember { mutableStateOf(false) }
            Text("Player → Tools → Premium tools opens gestures, video profiles and diagnostics. Save presets in Audio → Equalizer.",
                color = c.text2, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(12.dp))
            B2Button(if (emerald) "Use classic icon" else "Use emerald icon", {
                if (LauncherIcon.select(app, !emerald)) {
                    emerald = !emerald
                    feedback = "Your launcher may take a moment to update."
                } else feedback = "Unable to switch icon."
            }, Modifier.fillMaxWidth(), B2ButtonKind.Ghost)
            Spacer(Modifier.height(12.dp))
            Text("StreamBoost Pro", color = c.text, fontWeight = FontWeight.Bold)
            Text("Enable disk caching in Network. Tap to cycle limits; lowering the limit evicts oldest cached files immediately.",
                color = c.text2, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(8.dp))
            B2Button("Cache limit · $cap MiB", {
                if (PremiumEntitlement.isActive(app)) {
                    cap = when (cap) { 16 -> 32; 32 -> 64; else -> 16 }
                    prefs.cacheMiB = cap
                    val targetCap = cap
                    applyingLimit = true
                    scope.launch {
                        val freed = com.skplayer.app.playback.applyStreamCacheLimit(app)
                        feedback = if (freed > 0L) {
                            "Cache limit set to $targetCap MiB · evicted ${"%.1f".format(freed / 1048576.0)} MiB."
                        } else {
                            "Cache limit set to $targetCap MiB."
                        }
                        applyingLimit = false
                    }
                }
            }, Modifier.fillMaxWidth(), B2ButtonKind.Ghost, enabled = !applyingLimit && !clearing)
            Spacer(Modifier.height(8.dp))
            B2Button("Clear stream cache", {
                clearing = true
                scope.launch {
                    feedback = if (com.skplayer.app.playback.clearStreamCache(app)) "Stream cache cleared."
                        else "Unable to empty cache. Stop streaming and try again."
                    clearing = false
                }
            }, Modifier.fillMaxWidth(), B2ButtonKind.Ghost, enabled = !clearing && !applyingLimit)
            Text(feedback, color = c.text2, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
        }
        B2Button("Restore purchases", Premium::refresh, Modifier.fillMaxWidth(), B2ButtonKind.Ghost)
    }
}

@Composable
private fun B2SystemBars(light: Boolean) {
    val view = LocalView.current
    val colors = LocalB2Colors.current
    SideEffect {
        val activity = findActivity(view.context) ?: return@SideEffect
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = light
        controller.isAppearanceLightNavigationBars = light
        // On devices that do not force edge-to-edge (Android 11 test devices), an opaque bar
        // matching the B2 background keeps the status/navigation bars readable in both themes.
        @Suppress("DEPRECATION")
        window.statusBarColor = colors.bg.toArgb()
        @Suppress("DEPRECATION")
        window.navigationBarColor = colors.bg.toArgb()
    }
}

private tailrec fun findActivity(context: Context?): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> findActivity(context.baseContext)
    else -> null
}
