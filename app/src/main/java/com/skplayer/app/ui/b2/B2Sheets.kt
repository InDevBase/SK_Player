package com.skplayer.app.ui.b2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.data.PlaybackHistory
import com.skplayer.app.data.ResumePoint
import com.skplayer.app.data.VideoItem
import com.skplayer.app.ui.LibrarySort
import com.skplayer.app.ui.ThumbnailSize
import com.skplayer.app.ui.VideoThumbnail

@Composable
private fun SheetHeader(
    video: VideoItem? = null,
    folder: B2Folder? = null,
    title: String? = null,
    meta: String? = null,
) {
    val c = LocalB2Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (title == null) {
            Box(
                Modifier
                    .width(92.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surface2),
            ) {
                when {
                    video != null -> VideoThumbnail(video.uri, Modifier.fillMaxSize(), null, ThumbnailSize.Small)
                    folder?.cover != null -> VideoThumbnail(folder.cover.uri, Modifier.fillMaxSize(), null, ThumbnailSize.Small)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title ?: video?.name ?: folder?.name.orEmpty(),
                color = c.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = meta ?: when {
                folder != null -> "${B2LibraryPolicy.formatCount(folder.count)} · ${B2LibraryPolicy.formatBytes(folder.totalBytes)}"
                else -> null
            }
            if (!sub.isNullOrBlank()) {
                Text(
                    sub,
                    color = c.muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    Spacer(Modifier.height(4.dp))
}

@Composable
fun FolderOptionsSheet(
    folder: B2Folder,
    folderIsHidden: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onHide: () -> Unit,
) {
    B2Sheet(onDismiss = onDismiss, title = "Folder options") {
        SheetHeader(folder = folder)
        B2MenuRow(
            icon = Icons.Rounded.Folder,
            title = "Open folder",
            onClick = onOpen,
        )
        if (!folderIsHidden) {
            B2MenuRow(
                icon = Icons.Rounded.VisibilityOff,
                title = "Hide folder",
                subtitle = "Remove from Home · restore in Settings → Hidden folders",
                onClick = onHide,
            )
        }
    }
}

@Composable
fun VideoOptionsSheet(
    video: VideoItem,
    folderName: String?,
    subtitleLabel: String?,
    resume: ResumePoint?,
    resumeEnabled: Boolean,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayFromBeginning: () -> Unit,
    onDetails: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onHideFolder: () -> Unit,
    onDelete: () -> Unit,
) {
    val duration = video.durationMs
    val progress = if (resume != null && duration > 0L) {
        (resume.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val completed = resume != null && duration > 0L &&
        !PlaybackHistory.shouldResume(resume.positionMs, duration)
    val hasResume = progress > 0f && !completed && resumeEnabled
    val primary = when {
        completed -> "Replay"
        hasResume -> "Resume"
        else -> "Play"
    }
    val remaining = if (hasResume && resume != null && duration > 0L) {
        B2LibraryPolicy.formatDuration((duration - resume.positionMs).coerceAtLeast(0L)) + " left"
    } else null
    B2Sheet(onDismiss = onDismiss, title = "Video options") {
        SheetHeader(
            video = video,
            meta = B2LibraryPolicy.videoMeta(video, subtitleLabel, folderName),
        )
        B2MenuRow(
            icon = Icons.Rounded.PlayArrow,
            title = primary,
            subtitle = remaining,
            onClick = onPlay,
        )
        if (hasResume) {
            B2MenuRow(
                icon = Icons.Rounded.Refresh,
                title = "Play from beginning",
                subtitle = "Clear saved position",
                onClick = onPlayFromBeginning,
            )
        }
        B2MenuRow(
            icon = Icons.Rounded.Info,
            title = "Video details",
            subtitle = "Resolution, subtitles, duration, size, path",
            onClick = onDetails,
        )
        B2MenuRow(
            icon = Icons.Rounded.Share,
            title = "Share",
            onClick = onShare,
        )
        B2MenuRow(
            icon = Icons.Rounded.Edit,
            title = "Rename",
            subtitle = "Change the file name in MediaStore",
            onClick = onRename,
        )
        B2MenuRow(
            icon = Icons.Rounded.VisibilityOff,
            title = "Hide folder",
            subtitle = "Hide ${folderName ?: "folder"} from Home · restore in Settings",
            onClick = onHideFolder,
        )
        B2MenuRow(
            icon = Icons.Rounded.Delete,
            title = "Delete",
            subtitle = "Permanently delete this video · confirmation required",
            danger = true,
            onClick = onDelete,
        )
    }
}

@Composable
fun SortSheet(
    current: LibrarySort,
    onDismiss: () -> Unit,
    onSelect: (LibrarySort) -> Unit,
) {
    val c = LocalB2Colors.current
    B2Sheet(onDismiss = onDismiss, title = "Sort folders & videos") {
        Text(
            "GLOBAL SORT",
            color = c.muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 4.dp),
        )
        LibrarySort.entries.forEach { sort ->
            B2MenuRow(
                icon = Icons.AutoMirrored.Rounded.Sort,
                title = B2LibraryPolicy.sortLabel(sort),
                trailingCheck = sort == current,
                onClick = { onSelect(sort) },
            )
        }
    }
}

@Composable
fun VideoDetailsSheet(
    video: VideoItem,
    folderName: String?,
    subtitleLabel: String?,
    onDismiss: () -> Unit,
) {
    val c = LocalB2Colors.current
    B2Sheet(onDismiss = onDismiss, title = "Video details") {
        SheetHeader(
            video = video,
            meta = B2LibraryPolicy.videoMeta(video, subtitleLabel, folderName),
        )
        B2Card(Modifier.padding(top = 4.dp)) {
            DetailRow("Folder", folderName ?: "Unknown")
            B2RowDivider()
            DetailRow("Resolution", B2LibraryPolicy.resolutionLabel(video) ?: "Unknown")
            B2RowDivider()
            DetailRow("Subtitles", subtitleLabel?.let { "CC $it" } ?: "None detected")
            B2RowDivider()
            DetailRow("Duration", if (video.durationMs > 0L) B2LibraryPolicy.formatDuration(video.durationMs) else "Unknown")
            B2RowDivider()
            DetailRow("File size", B2LibraryPolicy.formatBytes(video.sizeBytes))
            B2RowDivider()
            DetailRow("Added", B2LibraryPolicy.formatDate(video.dateAddedMs))
        }
        Spacer(Modifier.height(8.dp))
        B2Button(
            text = "Close",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            kind = B2ButtonKind.Ghost,
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val c = LocalB2Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            color = c.muted,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
fun RenameSheet(
    video: VideoItem,
    folderName: String?,
    subtitleLabel: String?,
    input: String,
    error: String?,
    busy: Boolean,
    onInputChange: (String) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = LocalB2Colors.current
    B2Sheet(onDismiss = onCancel, title = "Rename video") {
        SheetHeader(
            video = video,
            meta = B2LibraryPolicy.videoMeta(video, subtitleLabel, folderName),
        )
        Spacer(Modifier.height(6.dp))
        B2Field(
            value = input,
            onValueChange = onInputChange,
            placeholder = "New file name",
            label = "File name",
            leadingIcon = Icons.Rounded.Edit,
            imeAction = ImeAction.Done,
            onImeAction = onConfirm,
        )
        if (error != null) {
            Text(
                error,
                color = c.danger,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(start = 2.dp, top = 8.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B2Button(
                text = "Cancel",
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                kind = B2ButtonKind.Ghost,
                enabled = !busy,
            )
            B2Button(
                text = if (busy) "Renaming…" else "Rename",
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                enabled = !busy,
            )
        }
    }
}

@Composable
fun DeleteSheet(
    video: VideoItem,
    folderName: String?,
    subtitleLabel: String?,
    busy: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = LocalB2Colors.current
    B2Sheet(onDismiss = onCancel, title = "Delete video?") {
        SheetHeader(
            video = video,
            meta = B2LibraryPolicy.videoMeta(video, subtitleLabel, folderName),
        )
        Text(
            "This permanently deletes this video and its subtitles from this device. This cannot be undone.",
            color = c.text2,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 14.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B2Button(
                text = "Cancel",
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                kind = B2ButtonKind.Ghost,
                enabled = !busy,
            )
            B2Button(
                text = if (busy) "Deleting…" else "Delete",
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                kind = B2ButtonKind.DangerSolid,
                enabled = !busy,
            )
        }
    }
}

@Composable
fun ClearHistorySheet(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = LocalB2Colors.current
    B2Sheet(onDismiss = onCancel, title = "Clear playback history?") {
        Text(
            "Resume positions and watched marks are removed from this device. Your video files are not touched.",
            color = c.text2,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 14.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B2Button(
                text = "Cancel",
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                kind = B2ButtonKind.Ghost,
            )
            B2Button(
                text = "Clear history",
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
