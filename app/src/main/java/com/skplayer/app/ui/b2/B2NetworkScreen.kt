package com.skplayer.app.ui.b2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.data.StreamEntry

/**
 * Flagship Network page from the approved B2 design: URL input, Paste, validation,
 * real persisted recent streams and favourites, and playback through the existing 4.2 player.
 *
 * SK StreamBoost controls are intentionally not shown at this checkpoint: the owner asked to
 * stop before the advanced StreamBoost engine is implemented, and dead toggles are not allowed.
 */
@Composable
fun B2NetworkContent(
    urlInput: String,
    urlError: String?,
    recentStreams: List<StreamEntry>,
    favourites: List<StreamEntry>,
    nowMs: Long,
    onUrlChange: (String) -> Unit,
    onPlayUrl: () -> Unit,
    onPaste: () -> Unit,
    onClearUrl: () -> Unit,
    onPlayStream: (StreamEntry) -> Unit,
    onToggleFavourite: (StreamEntry) -> Unit,
    onRemoveRecent: (StreamEntry) -> Unit,
    onClearRecents: () -> Unit,
) {
    val c = LocalB2Colors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 22.dp),
    ) {
        Text(
            "Stream HLS, DASH, RTSP or direct video links.",
            color = c.muted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 10.dp),
        )
        B2Card {
          Column(Modifier.padding(12.dp)) {
            B2Field(
                value = urlInput,
                onValueChange = onUrlChange,
                placeholder = "https://example.com/stream.m3u8",
                label = "Stream URL",
                leadingIcon = Icons.Rounded.Link,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
                onImeAction = onPlayUrl,
                trailing = {
                    if (urlInput.isNotEmpty()) {
                        B2IconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Clear URL",
                            onClick = onClearUrl,
                            size = 48,
                            tint = c.muted,
                        )
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                B2Button(
                    text = "Play",
                    onClick = onPlayUrl,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.PlayArrow,
                )
                B2Button(
                    text = "Paste",
                    onClick = onPaste,
                    kind = B2ButtonKind.Ghost,
                    leadingIcon = Icons.Rounded.ContentPaste,
                )
            }
            Text(
                urlError ?: "Type or paste a video or stream URL.",
                color = if (urlError != null) c.danger else c.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = urlError ?: "URL hint"
                    },
            )
          }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "Recent streams and favourites stay on this device. StreamBoost controls arrive with the StreamBoost engine checkpoint.",
            color = c.muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 2.dp),
        )

        NetworkSectionHeader("Recent streams", if (recentStreams.isNotEmpty()) "Clear" else null, onClearRecents)
        if (recentStreams.isEmpty()) {
            B2EmptyState(
                icon = Icons.Rounded.History,
                title = "No recent streams",
                body = "Streams you play appear here.",
            )
        } else {
            recentStreams.forEach { entry ->
                StreamRow(
                    entry = entry,
                    favourite = entry.favourite,
                    nowMs = nowMs,
                    showTime = true,
                    onPlay = { onPlayStream(entry) },
                    onToggleFavourite = { onToggleFavourite(entry) },
                    onRemove = { onRemoveRecent(entry) },
                )
            }
        }

        NetworkSectionHeader("Favourites", null, null)
        if (favourites.isEmpty()) {
            B2EmptyState(
                icon = Icons.Rounded.StarBorder,
                title = "No favourites yet",
                body = "Tap the star next to a stream to keep it here.",
            )
        } else {
            favourites.forEach { entry ->
                StreamRow(
                    entry = entry,
                    favourite = true,
                    nowMs = nowMs,
                    showTime = entry.lastPlayedAt > 0L,
                    onPlay = { onPlayStream(entry) },
                    onToggleFavourite = { onToggleFavourite(entry) },
                    onRemove = null,
                )
            }
        }
    }
}

@Composable
private fun NetworkSectionHeader(title: String, action: String?, onAction: (() -> Unit)?) {
    val c = LocalB2Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 4.dp)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (action != null && onAction != null) {
            B2TextButton(text = action, onClick = onAction)
        }
    }
}

@Composable
private fun StreamRow(
    entry: StreamEntry,
    favourite: Boolean,
    nowMs: Long,
    showTime: Boolean,
    onPlay: () -> Unit,
    onToggleFavourite: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    val c = LocalB2Colors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 62.dp)
                .clickable(role = Role.Button, onClick = onPlay)
                .semantics { contentDescription = "Play ${entry.title}" }
                .padding(start = 2.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(c.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = c.accent, modifier = Modifier.size(19.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    color = c.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val suffix = if (showTime) " · ${B2LibraryPolicy.formatRelative(entry.lastPlayedAt, nowMs)}" else ""
                Text(
                    "${entry.host} · ${entry.kind}$suffix",
                    color = c.muted,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        B2IconButton(
            icon = if (favourite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = if (favourite) "Remove from favourites" else "Add to favourites",
            onClick = onToggleFavourite,
            tint = if (favourite) c.accent else c.text2,
            size = 44,
        )
        if (onRemove != null) {
            B2IconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Remove ${entry.title} from recent streams",
                onClick = onRemove,
                tint = c.text2,
                size = 44,
            )
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
}
