package com.skplayer.app.ui.b2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Storage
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.data.StreamEntry
import com.skplayer.app.playback.StreamBoostDiagnostics

/**
 * Flagship Network page from the approved B2 design: URL input, Paste, validation,
 * real persisted recent streams and favourites, and playback through the existing 4.2 player.
 *
 * StreamBoost is optional (default standard streaming), StreamBoost Pro is gated by the existing
 * premium entitlement seam, and the diagnostics card shows the last real session snapshot from
 * the engine. Preference changes apply to the next playback session.
 */
@Composable
fun B2NetworkContent(
    urlInput: String,
    urlError: String?,
    recentStreams: List<StreamEntry>,
    favourites: List<StreamEntry>,
    streamBoostEnabled: Boolean,
    proExtended: Boolean,
    proDiskCache: Boolean,
    premiumActive: Boolean,
    cacheLimitMb: Int = 64,
    cacheBytes: Long = 0L,
    diagnostics: StreamBoostDiagnostics?,
    nowMs: Long,
    onUrlChange: (String) -> Unit,
    onPlayUrl: () -> Unit,
    onPaste: () -> Unit,
    onClearUrl: () -> Unit,
    onPlayStream: (StreamEntry) -> Unit,
    onToggleFavourite: (StreamEntry) -> Unit,
    onRemoveRecent: (StreamEntry) -> Unit,
    onClearRecents: () -> Unit,
    onStreamBoostChange: (Boolean) -> Unit,
    onProExtendedChange: (Boolean) -> Unit,
    onProDiskCacheChange: (Boolean) -> Unit,
    onCacheLimitChange: (Int) -> Unit = {},
    onClearCache: () -> Unit = {},
    onOpenPro: () -> Unit,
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
        StreamBoostPanel(
            enabled = streamBoostEnabled,
            proExtended = proExtended,
            proDiskCache = proDiskCache,
            premiumActive = premiumActive,
            cacheLimitMb = cacheLimitMb,
            cacheBytes = cacheBytes,
            onEnabledChange = onStreamBoostChange,
            onProExtendedChange = onProExtendedChange,
            onProDiskCacheChange = onProDiskCacheChange,
            onCacheLimitChange = onCacheLimitChange,
            onClearCache = onClearCache,
            onOpenPro = onOpenPro,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Runs while the player is open; stops buffering and reconnect work when playback stops or the player closes. Changes apply to the next playback session (or after restarting a live background engine). Respects battery saver, mobile data, RAM and storage — free streaming is never degraded.",
            color = c.muted,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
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

        NetworkSectionHeader("Playback diagnostics", null, null)
        DiagnosticsPanel(diagnostics)
    }
}

@Composable
private fun StreamBoostPanel(
    enabled: Boolean,
    proExtended: Boolean,
    proDiskCache: Boolean,
    premiumActive: Boolean,
    cacheLimitMb: Int,
    cacheBytes: Long,
    onEnabledChange: (Boolean) -> Unit,
    onProExtendedChange: (Boolean) -> Unit,
    onProDiskCacheChange: (Boolean) -> Unit,
    onCacheLimitChange: (Int) -> Unit,
    onClearCache: () -> Unit,
    onOpenPro: () -> Unit,
) {
    val c = LocalB2Colors.current
    B2Card {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("StreamBoost", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        B2Pill("Optional", accent = true)
                    }
                    Text(
                        "Smart adaptive buffering · Auto reconnect",
                        color = c.muted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    Text(
                        if (enabled) "On — adapts buffering to the network and reconnects automatically."
                        else "Standard streaming by default — efficient, never artificially slowed.",
                        color = c.text2,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                B2Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                    label = "StreamBoost",
                )
            }
            B2RowDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Storage, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("StreamBoost Pro", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        B2Pill("Pro", accent = true)
                    }
                    Text(
                        "Extended buffering · Disk caching",
                        color = c.muted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    Text(
                        if (premiumActive) "Premium entitlement active — advanced options unlocked."
                        else "Requires the existing Premium entitlement.",
                        color = c.text2,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (premiumActive) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Pro active", tint = c.ok, modifier = Modifier.size(22.dp))
                } else {
                    Icon(Icons.Rounded.Lock, contentDescription = "Pro locked", tint = c.muted, modifier = Modifier.size(20.dp))
                    B2Button("Details", onOpenPro, kind = B2ButtonKind.Ghost, small = true)
                }
            }
            if (premiumActive) {
                B2RowDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Extended buffering", color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("Larger adaptive forward window", color = c.muted, fontSize = 10.5.sp)
                    }
                    B2Switch(proExtended, onProExtendedChange, "Extended buffering")
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Disk cache", color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("Bounded cache for seeks and reconnects", color = c.muted, fontSize = 10.5.sp)
                    }
                    B2Switch(proDiskCache, onProDiskCacheChange, "Disk cache")
                }
                Spacer(Modifier.height(10.dp))
                Text("Cache limit", color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Evicts oldest files now when lowered · using ${formatCacheBytes(cacheBytes)}",
                    color = c.muted, fontSize = 10.5.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    com.skplayer.app.monetization.PremiumFeaturePrefs.CACHE_LIMIT_MB.forEach { mb ->
                        val selected = mb == cacheLimitMb
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) c.accent else c.surface2)
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { onCacheLimitChange(mb) },
                                )
                                .semantics {
                                    contentDescription = "$mb megabytes cache limit"
                                    stateDescription = if (selected) "Selected" else "Not selected"
                                }
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "$mb MB",
                                color = if (selected) c.onAccent else c.text2,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                B2Button(
                    text = if (cacheBytes > 0L) "Clear cache (${formatCacheBytes(cacheBytes)})" else "Clear cache (empty)",
                    onClick = onClearCache,
                    kind = B2ButtonKind.Ghost,
                    small = true,
                    enabled = cacheBytes > 0L,
                )
            }
        }
    }
}

private fun formatCacheBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%d KB".format(bytes / 1024L)
    else -> "$bytes B"
}

@Composable
private fun DiagnosticsPanel(diagnostics: StreamBoostDiagnostics?) {
    val c = LocalB2Colors.current
    if (diagnostics == null) {
        Text(
            "Play a stream to collect real network, buffer and recovery diagnostics.",
            color = c.muted,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
        )
        return
    }
    B2Card {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            DiagnosticLine("Mode", diagnostics.mode)
            DiagnosticLine("Stream", diagnostics.streamKind)
            DiagnosticLine("Peak bandwidth", "${diagnostics.peakBandwidthKbps} kbps")
            DiagnosticLine("Buffer target", "${diagnostics.bufferTargetMs / 1000} s")
            DiagnosticLine("Rebuffer events", diagnostics.rebufferCount.toString())
            DiagnosticLine("Recoveries", "${diagnostics.recoveries} recovered · ${diagnostics.reconnectAttempts} attempts")
            DiagnosticLine(
                "Disk cache",
                if (diagnostics.cacheActive) "On · ${B2LibraryPolicy.formatBytes(diagnostics.cacheBytes)}"
                else "Off (standard or guarded)",
            )
            DiagnosticLine("Last outcome", outcomeLabel(diagnostics.outcome))
        }
    }
}

@Composable
private fun DiagnosticLine(label: String, value: String) {
    val c = LocalB2Colors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = c.muted, fontSize = 11.5.sp)
        Text(value, color = c.text2, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun outcomeLabel(raw: String): String = when (raw) {
    "recovered" -> "Recovered after retry"
    "failed" -> "Failed with actionable error"
    "recovering" -> "Recovering"
    "cancelled" -> "Cancelled"
    "playing", "" -> "Played"
    else -> raw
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
            size = 48,
        )
        if (onRemove != null) {
            B2IconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Remove ${entry.title} from recent streams",
                onClick = onRemove,
                tint = c.text2,
                size = 48,
            )
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
}
