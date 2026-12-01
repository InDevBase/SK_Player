package com.skplayer.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.StreamLinks
import com.skplayer.app.data.UriSafety
import com.skplayer.app.readClipboardLink
import com.skplayer.app.ui.theme.BrandCyan
import com.skplayer.app.ui.theme.BrandPanel
import com.skplayer.app.ui.theme.BrandText
import kotlinx.coroutines.delay

private val NetNavy = Color(0xFF060D18)
private val NetNavy2 = Color(0xFF0B1B2E)
private val NetPanel = BrandPanel
private val NetPanelSoft = Color(0xFF102034)
private val NetText = BrandText
private val NetText2 = Color(0xB3C9D8EC)
private val NetAccent = BrandCyan
private val NetAccentDeep = Color(0xFF1768F5)
private val NetBorder = Color(0x1AFFFFFF)
private val NetError = Color(0xFFFF6B7A)

@Composable
fun NetworkStreamScreen(
    initialUrl: String?,
    onPlay: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var url by rememberSaveable(initialUrl) { mutableStateOf(initialUrl.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var clipboardLink by remember { mutableStateOf<String?>(null) }
    var clipboardChecked by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    BackHandler { onBack() }

    // One clipboard read when the screen opens; never polled in the background.
    LaunchedEffect(Unit) {
        delay(250)
        clipboardLink = readClipboardLink(context)
        clipboardChecked = true
        if (initialUrl.isNullOrBlank()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    fun play() {
        val result = StreamLinks.validate(url)
        if (result.error != null || result.url == null) {
            error = result.error
            starting = false
            return
        }
        error = null
        starting = true
        onPlay(result.url)
    }

    fun pasteFromClipboard() {
        val link = readClipboardLink(context)
        if (link == null) {
            error = "The clipboard doesn't contain a supported video link."
            return
        }
        url = link
        error = null
        clipboardLink = link
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NetNavy, NetNavy2))),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = NetText,
                    )
                }
                SKLogo(size = 30.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Network stream",
                        color = NetText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Direct video link",
                        color = NetText2,
                        fontSize = 11.sp,
                    )
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
            ) {
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(NetPanelSoft)
                        .border(1.dp, NetBorder, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        NetAccent.copy(alpha = 0.26f),
                                        NetAccentDeep.copy(alpha = 0.18f),
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Link,
                            contentDescription = null,
                            tint = NetAccent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Paste a video link",
                            color = NetText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "MP4, MKV, WebM, HLS (.m3u8), DASH (.mpd) or RTSP.",
                            color = NetText2,
                            fontSize = 11.sp,
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        if (error != null) error = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    placeholder = { Text("https://example.com/video.mp4") },
                    leadingIcon = {
                        Icon(Icons.Filled.Link, contentDescription = null, tint = NetAccent)
                    },
                    trailingIcon = {
                        if (url.isNotEmpty()) {
                            IconButton(onClick = { url = ""; error = null }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Clear link",
                                    tint = NetText2,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = { play() }),
                )

                if (error != null) {
                    Text(
                        error.orEmpty(),
                        color = NetError,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                    )
                }

                // A link carrying a username and password sends them to the
                // stream server; say so before playback starts.
                if (UriSafety.hasCredentials(url)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x33FFB020))
                            .border(1.dp, Color(0x55FFB020), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            tint = Color(0xFFFFC94D),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "This link contains a username and password. They are sent to the stream server and hidden from playback history.",
                            color = Color(0xFFFFD98A),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }

                // P3-044: say plainly when the connection is not encrypted.
                if (StreamLinks.isInsecure(url)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x33FFB020))
                            .border(1.dp, Color(0x55FFB020), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            tint = Color(0xFFFFC94D),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "This link uses unencrypted HTTP. Anyone on the network can see it. Prefer https:// when available.",
                            color = Color(0xFFFFD98A),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { play() },
                    enabled = !starting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    if (starting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Play stream", fontWeight = FontWeight.SemiBold)
                    }
                }
                if (starting) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { starting = false; onBack() }) {
                        Text("Cancel", color = NetText2)
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { pasteFromClipboard() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(
                        Icons.Filled.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Paste Link")
                }

                if (clipboardChecked && clipboardLink != null && clipboardLink != url) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(NetPanel)
                            .border(1.dp, NetBorder, RoundedCornerShape(16.dp))
                            .clickable {
                                url = clipboardLink.orEmpty()
                                error = null
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = null,
                            tint = NetAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Link on clipboard",
                                color = NetText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                // BUG12: query tokens and credentials are masked.
                                UriSafety.sanitizeUrl(clipboardLink.orEmpty()),
                                color = NetText2,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = {
                            url = clipboardLink.orEmpty()
                            error = null
                        }) {
                            Text("Use", color = NetAccent, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(
                    "Playback opens in the landscape player and uses the same " +
                        "Media3 engine as your local videos.",
                    color = NetText2.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}
