package com.skplayer.app.ui

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.data.FolderIdentity
import com.skplayer.app.data.LibraryDerived
import com.skplayer.app.data.LibraryFailureReason
import com.skplayer.app.data.LibraryScanException
import com.skplayer.app.data.HiddenFoldersStore
import com.skplayer.app.data.PlaybackHistory
import com.skplayer.app.data.ResumePoint
import com.skplayer.app.data.UriSafety
import com.skplayer.app.data.VideoItem
import com.skplayer.app.data.VideoRepository
import com.skplayer.app.formatDuration
import com.skplayer.app.formatSize
import com.skplayer.app.readClipboardLink
import com.skplayer.app.ui.theme.BrandCyan
import com.skplayer.app.ui.theme.Radius
import com.skplayer.app.ui.theme.Sizes
import com.skplayer.app.ui.theme.BrandPanel
import com.skplayer.app.ui.theme.BrandText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Accent = BrandCyan
private val Panel = BrandPanel
private val PanelSoft = Color(0xFF102034)
private val TextPrimary = BrandText
private val TextSecondary = Color(0xB3C9D8EC)
private val GlassBorder = Color(0x1AFFFFFF)
private val NewRed = Color(0xFFD31E33)

private const val NEW_WINDOW_MS = 7L * 24L * 60L * 60L * 1000L

private val ThumbnailScrim = Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))
private val FolderScrim = Brush.verticalGradient(listOf(Color.Transparent, Color(0x99040A14)))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpen: (VideoItem, List<VideoItem>, Boolean) -> Unit,
    onPickFile: () -> Unit = {},
    onOpenNetwork: (String?) -> Unit = {},
    clipboardTick: Int = 0,
    /** Reopens the player for the item that is playing in the background. */
    onResumePlayback: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val cachedVideos = remember { VideoRepository.cachedVideos() }
    var videos by remember { mutableStateOf(cachedVideos ?: emptyList()) }
    var loading by remember { mutableStateOf(cachedVideos == null) }
    var loadError by remember { mutableStateOf<LibraryFailureReason?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var selectedFolders by remember { mutableStateOf(emptySet<String>()) }
    val selectionMode = selectedFolders.isNotEmpty()
    var showSettings by remember { mutableStateOf(false) }
    var showLegal by remember { mutableStateOf(false) }
    var showClearHistory by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var clipboardLink by remember { mutableStateOf<String?>(null) }
    var clipboardDismissed by rememberSaveable { mutableStateOf(false) }
    // P3-017: list scroll positions survive folder/tab changes.
    val folderListState = rememberLazyListState()
    val videoListState = rememberLazyListState()

    // One clipboard check per foreground/resume, never polled in the background.
    LaunchedEffect(clipboardTick) {
        if (clipboardTick > 0) {
            // P3-013: the user may have changed storage access in system settings.
            VideoRepository.invalidate()
            refreshKey++
        }
        delay(400)
        val link = readClipboardLink(context)
        if (link != clipboardLink) clipboardDismissed = false
        clipboardLink = link
    }

    var hiddenFolders by remember { mutableStateOf(emptySet<String>()) }
    var sortMode by rememberSaveable { mutableStateOf(loadSortMode(context)) }

    // Hidden state is keyed by stable folder identity, never by display name (P3-003).
    LaunchedEffect(videos) {
        hiddenFolders = HiddenFoldersStore.load(context, videos)
    }

    fun setHiddenMany(keys: Set<String>, hide: Boolean, displayNames: Map<String, String>) {
        if (keys.isEmpty()) return
        val before = hiddenFolders
        val normalized = if (hide) before + keys else before - keys
        if (normalized == before) return
        hiddenFolders = normalized
        HiddenFoldersStore.save(context, hiddenFolders)
        val message = if (keys.size == 1) {
            val name = keys.firstNotNullOfOrNull { displayNames[it] } ?: "Folder"
            if (hide) "\"$name\" hidden" else "\"$name\" visible again"
        } else {
            if (hide) "${keys.size} folders hidden" else "${keys.size} folders visible again"
        }
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = "Undo",
            )
            if (result == SnackbarResult.ActionPerformed) {
                hiddenFolders = before
                HiddenFoldersStore.save(context, before)
            }
        }
    }

    fun setHidden(key: String, displayName: String, hide: Boolean) {
        // Keep the old one-folder message wording for the explicit overflow menu action.
        val before = hiddenFolders
        val normalized = if (hide) before + key else before - key
        if (normalized == before) return
        hiddenFolders = normalized
        HiddenFoldersStore.save(context, hiddenFolders)
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = if (hide) "\"$displayName\" hidden" else "\"$displayName\" visible again",
                actionLabel = "Undo",
            )
            if (result == SnackbarResult.ActionPerformed) {
                hiddenFolders = before
                HiddenFoldersStore.save(context, before)
            }
        }
    }

    fun exitSelection() {
        selectedFolders = FolderSelection.clear()
    }

    fun hideSelectedFolders(displayNames: Map<String, String>) {
        val keys = selectedFolders
        if (keys.isEmpty()) return
        setHiddenMany(keys, hide = true, displayNames = displayNames)
        exitSelection()
    }

    fun changeSort(next: LibrarySort) {
        sortMode = next
        saveSortMode(context, next)
    }

    // P3-012: the library follows MediaStore changes without a manual refresh.
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                VideoRepository.invalidate()
                refreshKey++
            }
        }
        val registered = runCatching {
            resolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
        }.isSuccess
        onDispose {
            if (registered) runCatching { resolver.unregisterContentObserver(observer) }
        }
    }

    LaunchedEffect(refreshKey) {
        if (refreshKey == 0) {
            VideoRepository.cachedVideos()?.let { cached ->
                videos = cached
                loading = false
                loadError = null
                // Show the cached list instantly, then rescan for new files.
                // BUG16: a failed rescan is reported instead of being swallowed.
                runCatching {
                    withContext(Dispatchers.IO) { VideoRepository.loadVideos(context) }
                }.onSuccess { fresh ->
                    videos = fresh
                    refreshError = false
                }.onFailure { refreshError = true }
                return@LaunchedEffect
            }
        }
        loading = true
        loadError = null
        runCatching {
            withContext(Dispatchers.IO) { VideoRepository.loadVideos(context) }
        }.onSuccess {
            videos = it
            refreshError = false
            loadError = null
        }.onFailure { failure ->
            val reason = (failure as? LibraryScanException)?.reason
                ?: LibraryFailureReason.QUERY_FAILED
            // Audit 4.1 (D-01): a failed rescan must not throw away a library the user can
            // still browse. The full-screen error is only shown when there is nothing to show.
            if (videos.isEmpty()) {
                loadError = reason
            } else {
                refreshError = true
            }
        }
        loading = false
    }

    // R08: surface a failed refresh without throwing away the cached list, and
    // offer an immediate retry instead of forcing a full screen reload.
    LaunchedEffect(refreshError) {
        if (refreshError) {
            refreshError = false
            val result = snackbarHostState.showSnackbar(
                message = "Couldn't refresh the library. Showing the saved list.",
                actionLabel = "Retry",
            )
            if (result == SnackbarResult.ActionPerformed) {
                VideoRepository.invalidate()
                refreshKey++
            }
        }
    }

    // One grouping pass for the whole screen (audit 4.1, session 32). This used to run four
    // times - folders, previews, new-counts and the open folder's list - which meant four full
    // passes and four key builds per item on every change of the library.
    val videosByFolder = remember(videos) {
        videos.groupBy { FolderIdentity.key(it) }
    }

    val folders = remember(videosByFolder) {
        videosByFolder
            .map { (key, list) ->
                val name = list.firstNotNullOfOrNull { video ->
                    video.bucket?.takeIf { it.isNotBlank() }
                } ?: if (key == FolderIdentity.UNCATEGORIZED_KEY) "Uncategorized" else "Folder"
                FolderEntry(key = key, name = name, count = list.size)
            }
            .sortedWith(compareBy({ it.name == "Uncategorized" }, { it.name.lowercase() }))
    }

    val visibleFolders = remember(folders, hiddenFolders, showHidden) {
        folders.filter { showHidden || it.key !in hiddenFolders }
    }

    val folderTitle = remember(folder, folders) {
        folders.firstOrNull { it.key == folder }?.name ?: "Folder"
    }

    // Resume-dependent lists run off the UI thread from a single preference snapshot (audit 4.1,
    // session 32). The old code called PlaybackHistory.resumePoint() once **per video** inside
    // remember {}, so a 5,000-video library performed ~10,000 SHA-256 digests and ~15,000
    // SharedPreferences reads on the composition thread - and the legacy fallback could even write
    // preferences from there.
    var derived by remember { mutableStateOf(LibraryDerived(emptySet(), emptyList())) }
    LaunchedEffect(videos, refreshKey) {
        derived = withContext(Dispatchers.IO) {
            LibraryDerived.compute(
                videos = videos,
                lookup = PlaybackHistory.snapshot(context),
                nowMs = System.currentTimeMillis(),
                newWindowMs = NEW_WINDOW_MS,
            )
        }
    }
    val newIds = derived.newIds
    val folderNewCounts = remember(videosByFolder, newIds) {
        if (newIds.isEmpty()) {
            emptyMap()
        } else {
            videosByFolder.mapValues { (_, list) ->
                list.count { it.id in newIds }
            }
        }
    }

    val folderPreviews = remember(videosByFolder) {
        videosByFolder.mapValues { (_, list) -> list.maxByOrNull { it.dateAddedMs } }
    }

    val folderVideos = remember(videosByFolder, folder, sortMode) {
        val selected = folder ?: return@remember emptyList()
        sortVideos(videosByFolder[selected].orEmpty(), sortMode)
    }

    val searchResults = remember(videos, query, sortMode, hiddenFolders) {
        val needle = query.trim()
        if (needle.isBlank()) {
            emptyList()
        } else {
            // P3-001/P3-002: global search never leaks hidden folders.
            sortVideos(
                FolderIdentity.visibleVideos(videos, hiddenFolders)
                    .filter { it.name.contains(needle, ignoreCase = true) },
                sortMode,
            )
        }
    }

    val hiddenEntries = remember(folders, hiddenFolders) {
        folders.filter { it.key in hiddenFolders }
    }

    val continueWatching = remember(derived, hiddenFolders) {
        // BUG10: hidden folders are hidden everywhere, including Continue watching
        // and the playback queue it hands to the player.
        derived.continueWatching.filter { video ->
            showHidden || FolderIdentity.key(video) !in hiddenFolders
        }
    }

    val showingSearchResults = searchOpen && query.isNotBlank()
    val visibleVideoCount = visibleFolders.sumOf { it.count }

    BackHandler(enabled = selectionMode || searchOpen || folder != null) {
        if (selectionMode) {
            exitSelection()
        } else if (searchOpen) {
            searchOpen = false
            query = ""
        } else {
            folder = null
        }
    }

    val titleText = when {
        selectionMode -> "${selectedFolders.size} selected"
        searchOpen -> "Search"
        folder != null -> folderTitle
        else -> "SK Player"
    }
    val subtitleText = when {
        selectionMode -> "Tap folders to select"
        loading -> "Loading videos…"
        searchOpen && query.isBlank() -> "Type a file name"
        showingSearchResults -> "${searchResults.size} result${if (searchResults.size == 1) "" else "s"}"
        folder != null -> "${folderVideos.size} video${if (folderVideos.size == 1) "" else "s"}"
        else -> "${visibleFolders.size} folder${if (visibleFolders.size == 1) "" else "s"} · $visibleVideoCount videos · ${sortMode.label}"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // P3: shows and controls background audio through the playback session;
        // renders nothing when background audio is off.
        bottomBar = { NowPlayingBar(onOpenPlayer = onResumePlayback) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    if (selectionMode) {
                        IconButton(onClick = { exitSelection() }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Clear selection",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    } else if (folder != null) {
                        IconButton(
                            onClick = {
                                folder = null
                                query = ""
                                searchOpen = false
                            }
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to folders",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!selectionMode && !searchOpen && folder == null) {
                            SKLogo(size = 28.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                        // V01: `weight(1f, fill = false)` let the title be squeezed until only
                        // "SK Pl..." fitted. The text column now owns the remaining width, the
                        // logo is smaller and the title uses the compact title style, so the
                        // brand stays readable next to the action icons on narrow screens.
                        Column(Modifier.weight(1f)) {
                            Text(
                                titleText,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                subtitleText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    if (selectionMode) {
                        TextButton(
                            onClick = {
                                hideSelectedFolders(folders.associate { it.key to it.name })
                            }
                        ) {
                            Icon(
                                Icons.Filled.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Hide",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    } else {
                    if (folder == null && !searchOpen) {
                        IconButton(onClick = { onOpenNetwork(null) }) {
                            Icon(
                                Icons.Filled.Language,
                                contentDescription = "Network stream",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    if (folder == null) {
                        var sortOpen by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { sortOpen = true }) {
                                Icon(
                                    Icons.Filled.Sort,
                                    contentDescription = "Sort videos",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            DropdownMenu(
                                expanded = sortOpen,
                                onDismissRequest = { sortOpen = false },
                            ) {
                                LibrarySort.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        leadingIcon = {
                                            if (option == sortMode) {
                                                Icon(Icons.Filled.Check, contentDescription = null)
                                            }
                                        },
                                        onClick = {
                                            sortOpen = false
                                            changeSort(option)
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                if (searchOpen) {
                                    searchOpen = false
                                    query = ""
                                } else {
                                    exitSelection()
                                    searchOpen = true
                                }
                            }
                        ) {
                            Icon(
                                if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = if (searchOpen) "Close search" else "Search videos",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding(),
        ) {
            if (searchOpen) {
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    onClear = { query = "" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            if (folder == null && !searchOpen && !clipboardDismissed) {
                clipboardLink?.let { link ->
                    ClipboardLinkCard(
                        url = link,
                        onOpen = { onOpenNetwork(link) },
                        onDismiss = { clipboardDismissed = true },
                    )
                }
            }

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    loading -> LoadingState()

                    loadError != null && videos.isEmpty() -> ErrorState(
                        reason = loadError ?: LibraryFailureReason.QUERY_FAILED,
                        onRetry = {
                            loadError = null
                            refreshKey++
                        },
                    )

                    videos.isEmpty() -> EmptyLibrary(
                        onPickFile = onPickFile,
                        onRefresh = { refreshKey++ },
                    )

                    showingSearchResults -> {
                        if (searchResults.isEmpty()) {
                            NoResults(query = query, onClear = { query = "" })
                        } else {
                            VideoList(
                                videos = searchResults,
                                newIds = newIds,
                                resumes = derived.resumes,
                                state = videoListState,
                                showFolderName = true,
                                onOpen = { video, startOver ->
                                    onOpen(video, searchResults, startOver)
                                },
                            )
                        }
                    }

                    folder != null -> {
                        if (folderVideos.isEmpty()) {
                            EmptyFolder(onBack = { folder = null })
                        } else {
                            VideoList(
                                videos = folderVideos,
                                newIds = newIds,
                                resumes = derived.resumes,
                                state = videoListState,
                                showFolderName = false,
                                onOpen = { video, startOver ->
                                    onOpen(video, folderVideos, startOver)
                                },
                            )
                        }
                    }

                    visibleFolders.isEmpty() -> AllHiddenState(
                        onShowHidden = { showHidden = true },
                    )

                    else -> FolderList(
                        folders = visibleFolders,
                        state = folderListState,
                        previews = folderPreviews,
                        newCounts = folderNewCounts,
                        hidden = hiddenFolders,
                        continueWatching = continueWatching,
                        resumes = derived.resumes,
                        selectionMode = selectionMode,
                        selectedKeys = selectedFolders,
                        onToggleSelect = { key ->
                            selectedFolders = FolderSelection.toggle(selectedFolders, key)
                        },
                        onOpenVideo = { video -> onOpen(video, continueWatching, false) },
                        onOpenFolder = { key ->
                            exitSelection()
                            folder = key
                            query = ""
                            searchOpen = false
                        },
                        onHideFolder = { key ->
                            val name = folders.firstOrNull { it.key == key }?.name ?: "Folder"
                            setHidden(key, name, true)
                        },
                    )
                }
            }
        }
    }

    AboutLegalDialog(show = showLegal, onClose = { showLegal = false })

    if (showSettings) {
        LibrarySettingsSheet(
            hiddenCount = hiddenEntries.size,
            hiddenFolders = hiddenEntries,
            showHidden = showHidden,
            sortMode = sortMode,
            onSort = { changeSort(it) },
            onToggleShowHidden = {
                showHidden = !showHidden
                if (!showHidden && folder != null && folder in hiddenFolders) {
                    folder = null
                }
            },
            onUnhide = { key ->
                val name = folders.firstOrNull { it.key == key }?.name ?: "Folder"
                setHidden(key, name, false)
            },
            onUnhideAll = {
                hiddenFolders = emptySet()
                HiddenFoldersStore.clear(context)
                showHidden = false
            },
            onRefresh = { refreshKey++ },
            onClearHistory = { showClearHistory = true },
            onOpenFile = onPickFile,
            onOpenNetwork = { onOpenNetwork(null) },
            onOpenLegal = { showLegal = true },
            onClose = { showSettings = false },
        )
    }

    if (showClearHistory) {
        AlertDialog(
            onDismissRequest = { showClearHistory = false },
            containerColor = Panel,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Clear playback history?") },
            text = {
                Text(
                    "Resume positions, watched marks and Continue watching are removed " +
                        "from this device. Your video files are not touched."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        // P3-050: user-initiated removal of all resume data.
                        PlaybackHistory.clearAll(context)
                        // S-18: the durable session record holds the same kind
                        // of data (position plus a raw URI), so clearing the
                        // history must clear it as well.
                        runCatching { com.skplayer.app.data.SessionStore(context).clear() }
                        showClearHistory = false
                        showSettings = false
                        refreshKey++
                    }
                ) { Text("Clear history", color = Accent) }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistory = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderList(
    folders: List<FolderEntry>,
    state: LazyListState,
    previews: Map<String, VideoItem?>,
    newCounts: Map<String, Int>,
    hidden: Set<String>,
    continueWatching: List<VideoItem>,
    resumes: Map<Long, ResumePoint>,
    selectionMode: Boolean,
    selectedKeys: Set<String>,
    onToggleSelect: (String) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onOpenFolder: (String) -> Unit,
    onHideFolder: (String) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        if (continueWatching.isNotEmpty() && !selectionMode) {
            item(key = "continue_watching", contentType = "continue_watching") {
                ContinueWatchingSection(
                    videos = continueWatching,
                    resumes = resumes,
                    screenWidthDp = LocalConfiguration.current.screenWidthDp,
                    onOpen = onOpenVideo,
                )
            }
        }
        items(
            folders,
            key = { "folder_${it.key}" },
            contentType = { "folder" },
        ) { entry ->
            FolderRow(
                name = entry.name,
                count = entry.count,
                preview = previews[entry.key],
                newCount = newCounts[entry.key] ?: 0,
                hidden = entry.key in hidden,
                selectionMode = selectionMode,
                selected = entry.key in selectedKeys,
                onClick = {
                    if (selectionMode) onToggleSelect(entry.key) else onOpenFolder(entry.key)
                },
                onLongClick = { onToggleSelect(entry.key) },
                onHideFolder = { onHideFolder(entry.key) },
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 80.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
        }
    }
}

private data class FolderEntry(
    val key: String,
    val name: String,
    val count: Int,
)

/** P3-024: resume unfinished videos straight from the home screen. */
@Composable
private fun ContinueWatchingSection(
    videos: List<VideoItem>,
    resumes: Map<Long, ResumePoint>,
    screenWidthDp: Int,
    onOpen: (VideoItem) -> Unit,
) {
    Column(Modifier.padding(top = 6.dp, bottom = 10.dp)) {
        Text(
            "Continue watching",
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Sizes.RAIL_EDGE_PADDING_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(Sizes.RAIL_GAP_DP.dp),
        ) {
            // V03: the card width follows the window instead of a fixed 164dp, so a narrow
            // phone shows ~2.2 cards instead of 1.5 and a tablet stops at the ceiling.
            val cardWidth = Sizes.railCardWidthDp(screenWidthDp).dp
            items(videos, key = { "resume_${it.id}" }, contentType = { "resume_card" }) { video ->
                ContinueWatchingCard(
                    video = video,
                    resume = resumes[video.id],
                    cardWidth = cardWidth,
                    onOpen = { onOpen(video) },
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    video: VideoItem,
    resume: ResumePoint?,
    cardWidth: Dp,
    onOpen: () -> Unit,
) {
    val progress = remember(resume, video.durationMs) {
        if (resume != null && video.durationMs > 0L) {
            (resume.positionMs.toFloat() / video.durationMs).coerceIn(0f, 1f)
        } else {
            0f
        }
    }
    Column(
        Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(Radius.card))
            .clickable(onClickLabel = "Resume ${video.name}", onClick = onOpen),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            VideoThumbnail(video.uri, contentDescription = null)
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC0A1424)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (progress > 0f) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.25f),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            video.name,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val remaining = if (video.durationMs > 0L && resume != null) {
            (video.durationMs - resume.positionMs).coerceAtLeast(0L)
        } else {
            0L
        }
        Text(
            if (remaining > 0L) "${formatDuration(remaining)} left" else "Resume",
            color = TextSecondary,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(
    name: String,
    count: Int,
    preview: VideoItem?,
    newCount: Int,
    hidden: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onHideFolder: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (selectionMode) {
                    Modifier.semantics { this.selected = selected }
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClickLabel = when {
                    selectionMode && selected -> "Deselect folder"
                    selectionMode -> "Select folder"
                    else -> "Open folder"
                },
                onLongClickLabel = if (selected) "Deselect folder" else "Select folder",
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Accent.copy(alpha = 0.24f), Color(0xFF1768F5).copy(alpha = 0.14f))
                    )
                )
                .border(1.dp, GlassBorder, RoundedCornerShape(15.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val previewUri = preview?.uri
            if (previewUri != null) {
                VideoThumbnail(previewUri, contentDescription = null, size = ThumbnailSize.Small)
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(FolderScrim)
                )
            } else {
                Icon(
                    Icons.Filled.Folder,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(26.dp),
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(19.dp)
                    .clip(CircleShape)
                    .background(Color(0xD9091321))
                    .border(1.dp, GlassBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Folder,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (newCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    NewBadge()
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                buildString {
                    append("$count video${if (count == 1) "" else "s"}")
                    if (hidden) append("  ·  Hidden")
                },
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = "Folder options",
                    tint = TextSecondary,
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Open folder") },
                    leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Hide folder") },
                    leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onHideFolder()
                    },
                )
            }
        }
        if (selectionMode) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) Accent else Color.Transparent)
                    .border(
                        1.5.dp,
                        if (selected) Accent else TextSecondary.copy(alpha = 0.7f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = Color(0xFF04121F),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        } else {
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = TextSecondary.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun VideoList(
    videos: List<VideoItem>,
    newIds: Set<Long>,
    resumes: Map<Long, ResumePoint>,
    showFolderName: Boolean,
    state: LazyListState = rememberLazyListState(),
    onOpen: (VideoItem, Boolean) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        items(videos, key = { it.id }, contentType = { "video" }) { video ->
            VideoRow(
                video = video,
                resume = resumes[video.id],
                isNew = video.id in newIds,
                showFolderName = showFolderName,
                onOpen = { startOver -> onOpen(video, startOver) },
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 164.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
private fun VideoRow(
    video: VideoItem,
    resume: ResumePoint?,
    isNew: Boolean,
    showFolderName: Boolean,
    onOpen: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val completed = remember(resume, video.durationMs) {
        resume != null && !PlaybackHistory.shouldResume(resume.positionMs, video.durationMs)
    }
    val progress = remember(resume, video.durationMs) {
        if (resume != null && video.durationMs > 0) {
            (resume.positionMs.toFloat() / video.durationMs).coerceIn(0f, 1f)
        } else {
            0f
        }
    }
    val remaining = remember(resume, video.durationMs, completed) {
        if (!completed && resume != null && video.durationMs > 0) {
            (video.durationMs - resume.positionMs).coerceAtLeast(0L)
        } else {
            0L
        }
    }
    var menuOpen by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (completed) "Replay" else "Play") {
                onOpen(completed)
            }
            .padding(start = 16.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(132.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            VideoThumbnail(video.uri, contentDescription = null)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(ThumbnailScrim)
            )
            if (isNew) {
                NewBadge(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            }
            if (completed) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .background(Color(0xCC0A1424), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(9.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        "Watched",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else if (remaining > 0L) {
                Text(
                    "${formatDuration(remaining)} left",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            if (video.durationMs > 0) {
                Text(
                    formatDuration(video.durationMs),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            if (progress > 0f) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.25f),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                video.name,
                color = TextPrimary,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                videoMeta(video, showFolderName),
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = "Video options",
                    tint = TextSecondary,
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            when {
                                completed -> "Replay"
                                resume != null -> "Resume"
                                else -> "Play"
                            }
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    },
                    onClick = {
                        menuOpen = false
                        onOpen(completed)
                    },
                )
                if (resume != null) {
                    DropdownMenuItem(
                        text = { Text("Play from beginning") },
                        leadingIcon = { Icon(Icons.Filled.Replay, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpen(true)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Video details") },
                    leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        showDetails = true
                    },
                )
                DropdownMenuItem(
                    text = { Text("Share") },
                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        shareVideo(context, video)
                    },
                )
            }
        }
    }

    if (showDetails) {
        VideoDetailsDialog(video = video, onDismiss = { showDetails = false })
    }
}

@Composable
private fun VideoDetailsDialog(video: VideoItem, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Video details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    video.name,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(12.dp))
                DetailRow("Folder", bucketName(video))
                resolutionLabel(video)?.let { DetailRow("Resolution", it) }
                if (video.durationMs > 0) {
                    DetailRow("Duration", formatDuration(video.durationMs))
                }
                if (video.sizeBytes > 0) {
                    DetailRow("File size", formatSize(video.sizeBytes))
                }
                if (video.dateAddedMs > 0) {
                    DetailRow(
                        "Added",
                        DateUtils.getRelativeTimeSpanString(
                            video.dateAddedMs,
                            System.currentTimeMillis(),
                            DateUtils.DAY_IN_MILLIS,
                        ).toString(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = Accent) }
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
    ) {
        Text(
            label,
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.width(92.dp),
        )
        Text(
            value,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ClipboardLinkCard(
    url: String,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(PanelSoft)
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Link,
            contentDescription = null,
            tint = Accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Link copied",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                UriSafety.sanitizeUrl(url),
                color = TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onOpen) {
            Text("Open", color = Accent, fontSize = 12.sp)
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Dismiss copied link",
                tint = TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun NewBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(NewRed)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "NEW",
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.focusRequester(focusRequester),
        placeholder = { Text("Search videos") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
    )
}

@Composable
private fun LoadingState() {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SKLogo(size = 58.dp)
        Spacer(Modifier.height(16.dp))
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            color = Accent,
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.height(12.dp))
        Text("Loading videos…", color = TextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun ErrorState(reason: LibraryFailureReason, onRetry: () -> Unit) {
    // Audit 4.1 (D-03): the reason decides the message and the action. Telling a user to
    // "check storage permission" when MediaStore simply failed is what hid the real bug.
    val title = when (reason) {
        LibraryFailureReason.PERMISSION -> "No access to videos"
        LibraryFailureReason.QUERY_FAILED -> "Could not read the video library"
        LibraryFailureReason.UNAVAILABLE -> "Video library unavailable"
    }
    val body = when (reason) {
        LibraryFailureReason.PERMISSION ->
            "SK Player needs permission to read videos on this device. Grant it, then retry."
        LibraryFailureReason.QUERY_FAILED ->
            "The media database did not answer. This is usually temporary; retry, or rescan the library."
        LibraryFailureReason.UNAVAILABLE ->
            "No media store is available right now. If this device is still starting up, retry in a moment."
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(body, color = TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        Button(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
private fun EmptyLibrary(onPickFile: () -> Unit, onRefresh: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SKLogo(size = 78.dp)
        Spacer(Modifier.height(20.dp))
        Text(
            "No videos yet",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Videos saved on your phone will appear here as folders.",
            color = TextSecondary,
            fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        Button(onClick = onPickFile) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open a video")
        }
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onRefresh) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Refresh library")
        }
    }
}

@Composable
private fun EmptyFolder(onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.Folder,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(42.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "This folder is empty",
            color = TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "Its videos were moved or deleted.",
            color = TextSecondary,
            fontSize = 12.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onBack) { Text("Back to folders") }
    }
}

@Composable
private fun NoResults(query: String, onClear: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(42.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text("No matches", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Nothing found for “${query.trim()}”.",
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        TextButton(onClick = onClear) { Text("Clear search") }
    }
}

@Composable
private fun AllHiddenState(onShowHidden: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.VisibilityOff,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(42.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text("All folders are hidden", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Show them again from here or from Settings.",
            color = TextSecondary,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onShowHidden) { Text("Show hidden folders") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibrarySettingsSheet(
    hiddenCount: Int,
    hiddenFolders: List<FolderEntry>,
    showHidden: Boolean,
    sortMode: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    onToggleShowHidden: () -> Unit,
    onUnhide: (String) -> Unit,
    onUnhideAll: () -> Unit,
    onRefresh: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenNetwork: () -> Unit,
    onOpenLegal: () -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Panel,
        contentColor = TextPrimary,
        scrimColor = Color(0x99040A14),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.22f))
            )
        },
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    // P3: the sheet can expand under the status bar on short
                    // screens; keep the title below the inset.
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Settings",
                            color = TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "SK Player library",
                            color = TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close settings",
                            tint = TextPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))

                // V02/V05: this block carried a second "Library" heading directly above the
                // real one, and duplicated the sort order that the library toolbar already
                // exposes. One compact control in the toolbar is enough; Settings keeps only
                // the folder, history and file controls that have no other home.
                SettingsSectionLabel("Library", top = 22.dp)
                SettingsClickRow(
                    icon = Icons.Filled.Refresh,
                    title = "Refresh library",
                    subtitle = "Scan the device for new videos",
                    onClick = {
                        onRefresh()
                        onClose()
                    },
                )
                Spacer(Modifier.height(8.dp))
                SettingsClickRow(
                    icon = Icons.Filled.Add,
                    title = "Open video file",
                    subtitle = "Play a file straight from storage",
                    onClick = {
                        onOpenFile()
                        onClose()
                    },
                )
                Spacer(Modifier.height(8.dp))
                SettingsClickRow(
                    icon = Icons.Filled.Delete,
                    title = "Clear playback history",
                    subtitle = "Remove resume positions from this device",
                    onClick = {
                        onClearHistory()
                        onClose()
                    },
                )
                Spacer(Modifier.height(8.dp))
                SettingsSwitchRow(
                    icon = Icons.Filled.Visibility,
                    title = "Show hidden folders",
                    subtitle = "Hidden folders stay out of the way",
                    checked = showHidden,
                    onCheckedChange = { onToggleShowHidden() },
                )
                if (hiddenFolders.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Hidden folders",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp),
                    )
                    // P3-007: every hidden folder can be restored on its own.
                    hiddenFolders.forEach { entry ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PanelSoft)
                                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.Folder,
                                contentDescription = null,
                                tint = Accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.name,
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${entry.count} video${if (entry.count == 1) "" else "s"}",
                                    color = TextSecondary,
                                    fontSize = 10.sp,
                                )
                            }
                            TextButton(onClick = { onUnhide(entry.key) }) {
                                Text("Show", color = Accent, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    SettingsClickRow(
                        icon = Icons.Filled.VisibilityOff,
                        title = "Unhide all folders",
                        subtitle = "$hiddenCount hidden folder${if (hiddenCount == 1) "" else "s"}",
                        onClick = onUnhideAll,
                    )
                }

                SettingsSectionLabel("Network", top = 22.dp)
                SettingsClickRow(
                    icon = Icons.Filled.Language,
                    title = "Network stream",
                    subtitle = "Play a copied video link",
                    onClick = {
                        onOpenNetwork()
                        onClose()
                    },
                )

                SettingsSectionLabel("About", top = 22.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PanelSoft)
                        .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SKLogo(size = 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "SK Player",
                            color = TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Version ${Legal.VERSION} · Offline local player",
                            color = TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PanelSoft)
                        .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
                        .clickable { onClose(); onOpenLegal() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Privacy, terms & licences",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "${Legal.DEVELOPER} · ${Legal.SUPPORT_EMAIL}",
                            color = TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                    Text("›", color = TextSecondary, fontSize = 20.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "NEW badges mark videos added in the last 7 days that you haven't played yet. " +
                        "Hidden folders are only hidden from the library; they are not encrypted and their files stay on the device.",
                    color = TextSecondary.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String, top: androidx.compose.ui.unit.Dp = 6.dp) {
    Text(
        text,
        color = TextSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(top = top, bottom = 6.dp),
    )
}

@Composable
private fun SettingsClickRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PanelSoft)
            .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
            .clickable(onClickLabel = title) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIcon(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp)
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelSoft)
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIcon(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = { onCheckedChange() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Accent,
                uncheckedThumbColor = Color(0xFF8FA3BD),
                uncheckedTrackColor = Color(0xFF1E3149),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun SettingsIcon(icon: ImageVector) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color(0x1FFFFFFF)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
    }
}

private fun bucketName(video: VideoItem): String =
    video.bucket?.takeIf { it.isNotBlank() } ?: "Uncategorized"

private fun resolutionLabel(video: VideoItem): String? =
    if (video.width > 0 && video.height > 0) {
        "${minOf(video.width, video.height)}p"
    } else {
        null
    }

private fun videoMeta(video: VideoItem, showFolderName: Boolean): String {
    val parts = buildList {
        resolutionLabel(video)?.let { add(it) }
        if (video.sizeBytes > 0) add(formatSize(video.sizeBytes))
        if (video.dateAddedMs > 0) {
            add(
                DateUtils.getRelativeTimeSpanString(
                    video.dateAddedMs,
                    System.currentTimeMillis(),
                    DateUtils.DAY_IN_MILLIS,
                ).toString()
            )
        }
        if (showFolderName) add(bucketName(video))
    }
    return parts.joinToString("  ·  ").ifBlank { "Video" }
}

private fun shareVideo(context: Context, video: VideoItem) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/*"
        putExtra(Intent.EXTRA_STREAM, video.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share video"))
    }
}
