package com.skplayer.app.ui.b2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.StreamLinks
import com.skplayer.app.data.StreamEntry
import com.skplayer.app.data.UriSafety
import com.skplayer.app.playback.StreamBoostDiagnostics

/**
 * Network & StreamBoost Pro tab: URL input, Paste, validation, persisted recents & favourites,
 * StreamBoost + StreamBoost Pro visual disk cache meter & limit chips (UX-10), and diagnostics.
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
    onOpenPro: () -> Unit,
    cacheLimitMiB: Int = 64,
    cacheUsedBytes: Long = 0L,
    cacheBusy: Boolean = false,
    cacheFeedback: String = "",
    onCacheLimitChange: (Int) -> Unit = {},
    onClearCache: () -> Unit = {},
) {
    val c = LocalB2Colors.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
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
                    // UX-17: Do not override screen-reader text with "URL hint"
                    Text(
                        urlError ?: "Type or paste a video or stream URL.",
                        color = if (urlError != null) c.danger else c.muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    // SEC-01 / S-03 / S-11: Surface clear security warnings for inline credentials
                    // and unencrypted HTTP links before playback starts.
                    val hasInlineCreds = urlInput.isNotBlank() && UriSafety.hasCredentials(urlInput)
                    val isCleartextHttp = urlInput.isNotBlank() && StreamLinks.isInsecure(urlInput)
                    if (hasInlineCreds) {
                        Text(
                            "Warning: This link contains inline credentials (user:password@). Avoid sharing or saving it.",
                            color = c.danger,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    } else if (isCleartextHttp) {
                        Text(
                            "Notice: Unencrypted HTTP link — traffic may be visible on your network. Prefer HTTPS when available.",
                            color = if (c.light) androidx.compose.ui.graphics.Color(0xFFB45309)
                            else androidx.compose.ui.graphics.Color(0xFFFBBF24),
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            StreamBoostPanel(
                enabled = streamBoostEnabled,
                proExtended = proExtended,
                proDiskCache = proDiskCache,
                premiumActive = premiumActive,
                cacheLimitMiB = cacheLimitMiB,
                cacheUsedBytes = cacheUsedBytes,
                cacheBusy = cacheBusy,
                cacheFeedback = cacheFeedback,
                onEnabledChange = onStreamBoostChange,
                onProExtendedChange = onProExtendedChange,
                onProDiskCacheChange = onProDiskCacheChange,
                onCacheLimitChange = onCacheLimitChange,
                onClearCache = onClearCache,
                onOpenPro = onOpenPro,
            )
            Text(
                "Runs only while playing; stops when closed. Respects battery saver, mobile data & free storage.",
                color = c.muted,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
            )

            // UX-19: Compact empty states so Recents & Favourites both remain cleanly visible
            NetworkSectionHeader("Recent streams", if (recentStreams.isNotEmpty()) "Clear" else null, onClearRecents)
            if (recentStreams.isEmpty()) {
                CompactNetworkEmptyRow(Icons.Rounded.History, "No recent streams", "Streams you play appear here.")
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
                CompactNetworkEmptyRow(Icons.Rounded.StarBorder, "No favourites yet", "Tap the star next to a stream to save it.")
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
}

@Composable
private fun CompactNetworkEmptyRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
) {
    val c = LocalB2Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text2, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(body, color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

@Composable
private fun StreamBoostPanel(
    enabled: Boolean,
    proExtended: Boolean,
    proDiskCache: Boolean,
    premiumActive: Boolean,
    cacheLimitMiB: Int,
    cacheUsedBytes: Long,
    cacheBusy: Boolean,
    cacheFeedback: String,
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
                    Text("StreamBoost", color = c.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (enabled) "Adaptive buffering & auto-reconnect enabled."
                        else "Standard streaming active — never artificially slowed.",
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                B2Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                    label = "StreamBoost",
                )
            }
            Spacer(Modifier.height(8.dp))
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
                        if (premiumActive) "Extended buffering & bounded disk cache active."
                        else "Unlock extended buffering & disk caching with Lifetime Premium.",
                        color = c.text2,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                if (premiumActive) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Pro active", tint = c.ok, modifier = Modifier.size(22.dp))
                } else {
                    B2Button("Unlock", onOpenPro, kind = B2ButtonKind.Ghost, small = true, leadingIcon = Icons.Rounded.Lock)
                }
            }
            if (premiumActive) {
                Spacer(Modifier.height(8.dp))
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
                Spacer(Modifier.height(4.dp))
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

                // UX-10: Visual StreamBoost Pro Disk Cache Meter + Segmented 16/32/64 MiB Chips + Clear
                Spacer(Modifier.height(8.dp))
                B2RowDivider()
                Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val limitBytes = cacheLimitMiB.toLong() * 1024L * 1024L
                    val ratio = if (limitBytes > 0L) (cacheUsedBytes.toFloat() / limitBytes.toFloat()).coerceIn(0f, 1f) else 0f
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Disk cache usage", color = c.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${B2LibraryPolicy.formatBytes(cacheUsedBytes)} / $cacheLimitMiB MiB",
                            color = c.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    B2ProgressBar(ratio, Modifier.fillMaxWidth().height(5.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(16, 32, 64).forEach { mib ->
                            val sel = cacheLimitMiB == mib
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) c.accent else c.surface2)
                                    .border(1.dp, if (sel) c.accent else c.line, RoundedCornerShape(10.dp))
                                    .selectable(selected = sel, enabled = !cacheBusy, role = Role.RadioButton) {
                                        onCacheLimitChange(mib)
                                    }
                                    .semantics { stateDescription = if (sel) "Selected" else "Not selected" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "$mib MiB",
                                    color = if (sel) c.onAccent else c.text2,
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                    B2Button(
                        text = if (cacheBusy) "Updating cache…" else "Clear stream cache",
                        onClick = onClearCache,
                        kind = B2ButtonKind.Ghost,
                        enabled = !cacheBusy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (cacheFeedback.isNotBlank()) {
                        Text(
                            cacheFeedback,
                            color = c.text2,
                            fontSize = 11.5.sp,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }
        }
    }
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
        Text(
            title,
            color = c.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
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
