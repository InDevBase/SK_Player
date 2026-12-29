package com.skplayer.app.ui.b2

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.data.PlaybackHistory
import com.skplayer.app.data.ResumePoint
import com.skplayer.app.data.VideoItem
import com.skplayer.app.ui.ThumbnailSize
import com.skplayer.app.ui.VideoThumbnail
import androidx.compose.foundation.layout.fillMaxSize

@Composable
fun B2SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onClear: () -> Unit,
) {
    val c = LocalB2Colors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .background(c.bg)
            .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        B2IconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            onClick = onBack,
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.surface2)
                .padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text("Search videos, folders…", color = c.muted, fontSize = 14.sp, maxLines = 1)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = c.text, fontSize = 14.sp),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {}),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .semantics { contentDescription = "Search videos" },
                )
            }
            if (query.isNotEmpty()) {
                B2IconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    onClick = onClear,
                    size = 48,
                    tint = c.muted,
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
}

@Composable
fun B2HomeContent(
    folders: List<B2Folder>,
    viewMode: B2ViewMode,
    onOpenFolder: (String) -> Unit,
    onFolderMenu: (String) -> Unit,
    continueWatching: List<Pair<VideoItem, ResumePoint>> = emptyList(),
    onResumeVideo: (VideoItem) -> Unit = {},
) {
    val c = LocalB2Colors.current
    if (folders.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            B2EmptyState(
                icon = Icons.Rounded.Folder,
                title = "No folders visible",
                body = "Your video folders will appear here. Restore hidden folders in Settings.",
            )
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }
        val tablet = maxWidth >= 720.dp
        if (viewMode == B2ViewMode.GRID) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = if (tablet) 24.dp else 14.dp,
                    end = if (tablet) 24.dp else 14.dp,
                    top = 8.dp,
                    bottom = 20.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(if (tablet) 16.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (tablet) 18.dp else 14.dp),
            ) {
                if (continueWatching.isNotEmpty()) {
                    item(key = "continue-watching", span = { GridItemSpan(columns) }) {
                        ContinueWatchingStrip(
                            items = continueWatching,
                            onResume = onResumeVideo,
                        )
                    }
                    item(key = "folders-header", span = { GridItemSpan(columns) }) {
                        Text(
                            "Folders",
                            color = c.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp).semantics { heading() },
                        )
                    }
                }
                items(folders, key = { it.key }) { folder ->
                    FolderGridCard(folder, onOpen = { onOpenFolder(folder.key) }, onMenu = { onFolderMenu(folder.key) })
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = if (tablet) 24.dp else 0.dp,
                    end = if (tablet) 24.dp else 0.dp,
                    bottom = 20.dp,
                ),
            ) {
                if (continueWatching.isNotEmpty()) {
                    item(key = "continue-watching-list") {
                        Box(Modifier.padding(horizontal = if (tablet) 0.dp else 14.dp, vertical = 8.dp)) {
                            ContinueWatchingStrip(items = continueWatching, onResume = onResumeVideo)
                        }
                    }
                }
                items(folders, key = { it.key }) { folder ->
                    FolderListRow(folder, onOpen = { onOpenFolder(folder.key) }, onMenu = { onFolderMenu(folder.key) })
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingStrip(
    items: List<Pair<VideoItem, ResumePoint>>,
    onResume: (VideoItem) -> Unit,
) {
    val c = LocalB2Colors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Continue Watching",
            color = c.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        if (items.size == 1) {
            val (video, resume) = items.first()
            ContinueWatchingCard(
                video = video,
                resume = resume,
                onClick = { onResume(video) },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.first.id }) { (video, resume) ->
                    ContinueWatchingCard(
                        video = video,
                        resume = resume,
                        onClick = { onResume(video) },
                        modifier = Modifier.width(268.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueWatchingCard(
    video: VideoItem,
    resume: ResumePoint,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalB2Colors.current
    val dur = video.durationMs
    val progress = if (dur > 0L) (resume.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
    val leftLabel = if (dur > 0L) B2LibraryPolicy.formatDuration((dur - resume.positionMs).coerceAtLeast(0L)) + " left" else "Resume"
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .aspectRatio(16f / 8.5f)
            .clip(shape)
            .background(c.surface2)
            .border(1.dp, c.line, shape)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Resume ${video.name}, $leftLabel" },
    ) {
        VideoThumbnail(video.uri, Modifier.fillMaxSize(), null, ThumbnailSize.Row)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.20f to Color.Transparent,
                        1f to Color(0xD6050910),
                    ),
                ),
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.accent)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(14.dp))
                Text("Resume", color = c.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                video.name,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                leftLabel,
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 11.sp,
                maxLines = 1,
            )
            B2ProgressBar(progress, Modifier.fillMaxWidth().padding(top = 2.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderGridCard(folder: B2Folder, onOpen: () -> Unit, onMenu: () -> Unit) {
    val c = LocalB2Colors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                role = Role.Button,
                onClick = onOpen,
                onLongClick = onMenu,
            )
            .semantics {
                contentDescription = "Open ${folder.name}, ${B2LibraryPolicy.formatCount(folder.count)}"
            },
    ) {
        // UX-13: Unobstructed 16:9 cinema thumbnail (3-dot menu moved below beside title)
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(c.surface2)
                .border(1.dp, c.line, RoundedCornerShape(12.dp)),
        ) {
            folder.cover?.let { cover ->
                VideoThumbnail(
                    uri = cover.uri,
                    modifier = Modifier.fillMaxSize(),
                    contentDescription = null,
                    size = ThumbnailSize.Small,
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.50f to Color.Transparent,
                            1f to Color(0x9905080F),
                        )
                    ),
            )
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xD9070C14))
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(11.dp),
                )
                Text("${folder.count}", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    folder.name,
                    color = c.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${B2LibraryPolicy.formatCount(folder.count)} · ${B2LibraryPolicy.formatBytes(folder.totalBytes)}",
                    color = c.muted,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            B2IconButton(
                icon = Icons.Rounded.MoreVert,
                contentDescription = "Folder options for ${folder.name}",
                onClick = onMenu,
                tint = c.muted,
                size = 48,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderListRow(folder: B2Folder, onOpen: () -> Unit, onMenu: () -> Unit) {
    val c = LocalB2Colors.current
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(RoundedCornerShape(0.dp))
                .combinedClickable(
                    role = Role.Button,
                    onClick = onOpen,
                    onLongClick = onMenu,
                )
                .semantics {
                    contentDescription = "Open ${folder.name}, ${B2LibraryPolicy.formatCount(folder.count)}"
                }
                .padding(start = 14.dp, end = 48.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .width(68.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surface2)
                    .border(1.dp, c.line, RoundedCornerShape(8.dp)),
            ) {
                folder.cover?.let { cover ->
                    VideoThumbnail(cover.uri, Modifier.fillMaxSize(), null, ThumbnailSize.Small)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(folder.name, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${B2LibraryPolicy.formatCount(folder.count)} · ${B2LibraryPolicy.formatBytes(folder.totalBytes)}",
                    color = c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .size(48.dp)
                .clip(CircleShape)
                .combinedClickable(role = Role.Button, onClick = onMenu)
                .semantics { contentDescription = "Folder options for ${folder.name}" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = c.text2, modifier = Modifier.size(22.dp))
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(c.line))
    }
}

@Composable
fun B2FolderContent(
    videos: List<VideoItem>,
    folderNames: Map<String, String>,
    subtitleLabels: Map<Long, String>,
    resumes: Map<Long, ResumePoint>,
    resumeEnabled: Boolean,
    nowMs: Long,
    sortLabel: String,
    onPlay: (VideoItem, Boolean) -> Unit,
    onVideoMenu: (VideoItem) -> Unit,
    onBackToFolders: () -> Unit,
) {
    // UX-26: Removed redundant video-count subheader (B2TopBar already displays count & size).
    Column(Modifier.fillMaxSize()) {
        if (videos.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                B2EmptyState(
                    icon = Icons.Rounded.Folder,
                    title = "This folder is empty",
                    body = "Its videos were moved or deleted.",
                    actionText = "Back to folders",
                    onAction = onBackToFolders,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(videos, key = { it.id }) { video ->
                    B2VideoRow(
                        video = video,
                        folderName = folderNames[B2LibraryPolicy.folderKey(video)],
                        subtitleLabel = subtitleLabels[video.id],
                        resume = resumes[video.id],
                        resumeEnabled = resumeEnabled,
                        nowMs = nowMs,
                        onPlay = { fromStart -> onPlay(video, fromStart) },
                        onMenu = { onVideoMenu(video) },
                    )
                }
            }
        }
    }
}

@Composable
fun B2SearchContent(
    query: String,
    folders: List<B2Folder>,
    results: List<VideoItem>,
    folderNames: Map<String, String>,
    subtitleLabels: Map<Long, String>,
    resumes: Map<Long, ResumePoint>,
    resumeEnabled: Boolean,
    nowMs: Long,
    onSearchChip: (String) -> Unit,
    onPlay: (VideoItem, Boolean) -> Unit,
    onVideoMenu: (VideoItem) -> Unit,
) {
    val c = LocalB2Colors.current
    val trimmed = query.trim()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 18.dp),
    ) {
        if (folders.isNotEmpty()) {
            item(key = "search-chips") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 4.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    folders.take(4).forEach { folder ->
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surface2)
                                .combinedChipClick { onSearchChip(folder.name) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(folder.name, color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
        when {
            trimmed.isEmpty() -> item(key = "search-empty") {
                B2EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "Search your library",
                    body = "Video titles, folders, resolution or subtitles — all offline.",
                )
            }
            results.isEmpty() -> item(key = "search-none") {
                B2EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "No matches",
                    body = "Nothing found for “$trimmed”.",
                    actionText = "Clear search",
                    onAction = { onSearchChip("") },
                )
            }
            else -> {
                item(key = "search-count") {
                    Text(
                        "${results.size} result${if (results.size == 1) "" else "s"} · “$trimmed”",
                        color = c.muted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                    )
                }
                items(results, key = { it.id }) { video ->
                    B2VideoRow(
                        video = video,
                        folderName = folderNames[B2LibraryPolicy.folderKey(video)],
                        subtitleLabel = subtitleLabels[video.id],
                        resume = resumes[video.id],
                        resumeEnabled = resumeEnabled,
                        nowMs = nowMs,
                        onPlay = { fromStart -> onPlay(video, fromStart) },
                        onMenu = { onVideoMenu(video) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.combinedChipClick(onClick: () -> Unit): Modifier =
    combinedClickable(role = Role.Button, onClick = onClick)

@Composable
fun B2VideoRow(
    video: VideoItem,
    folderName: String?,
    subtitleLabel: String?,
    resume: ResumePoint?,
    resumeEnabled: Boolean,
    nowMs: Long,
    onPlay: (Boolean) -> Unit,
    onMenu: () -> Unit,
) {
    val c = LocalB2Colors.current
    val duration = video.durationMs
    val progress = if (resume != null && duration > 0L) {
        (resume.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val completed = resume != null && duration > 0L &&
        !PlaybackHistory.shouldResume(resume.positionMs, duration)
    val hasResume = progress > 0f && !completed
    val action = when {
        completed -> "Replay"
        hasResume && resumeEnabled -> "Resume"
        else -> "Play"
    }
    val isNew = !completed && resume == null && video.dateAddedMs > 0L &&
        video.dateAddedMs >= nowMs - 7L * 24 * 60 * 60 * 1000
    val remaining = if (duration > 0L && resume != null) {
        B2LibraryPolicy.formatDuration((duration - resume.positionMs).coerceAtLeast(0L)) + " left"
    } else {
        ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 86.dp)
                .clickableNoIndication { onPlay(completed) }
                .semantics {
                    role = Role.Button
                    contentDescription = "$action ${video.name}"
                }
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .width(100.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surface2),
            ) {
                VideoThumbnail(video.uri, Modifier.fillMaxSize(), null, ThumbnailSize.Row)
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0x0D000000),
                                1f to Color(0x52000000),
                            )
                        ),
                )
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xB8080C12)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                if (duration > 0L) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xD6060A10))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            B2LibraryPolicy.formatDuration(duration),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        video.name,
                        color = c.text,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isNew && !completed) B2Pill("New", accent = true)
                }
                Text(
                    B2LibraryPolicy.videoMeta(video, subtitleLabel, folderName),
                    color = c.muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
                if (progress > 0f && duration > 0L) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        B2ProgressBar(progress, Modifier.weight(1f))
                        if (completed) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = c.ok,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text("Watched", color = c.muted, fontSize = 10.5.sp, maxLines = 1)
                            }
                        } else {
                            Text(remaining, color = c.muted, fontSize = 10.5.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        B2IconButton(
            icon = Icons.Rounded.MoreVert,
            contentDescription = "Video options for ${video.name}",
            onClick = onMenu,
            tint = c.text2,
            size = 48,
        )
        Box(Modifier.width(2.dp))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.clickableNoIndication(onClick: () -> Unit): Modifier =
    combinedClickable(role = Role.Button, onClick = onClick)
