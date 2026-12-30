@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Professional Power Player — Free & Default SK Player 4.2 Style.
 *
 * Architectural studio graphite surfaces (`10 dp` micro-chamfer deck), crisp hairline borders,
 * high-contrast technical status indicators (`TA · 5.1`, `HW · 1080p`), floating scrub timecode
 * bubble, and tactile filled `BrandCyan` centered Play/Pause hero. Supports the full approved
 * controls arrangement and every `PlayerCustomization` layout option across portrait & landscape.
 */
@Composable
internal fun PowerPlayerChrome(
    state: Player4State,
    landscape: Boolean,
    screenWidthDp: Int,
    hitRegistry: ChromeHitRegistry,
    leftInset: Dp,
    topInset: Dp,
    rightInset: Dp,
    bottomInset: Dp,
    onExit: () -> Unit,
) {
    val topSafeStart = leftInset.coerceAtLeast(if (landscape) 14.dp else 8.dp)
    val topSafeEnd = rightInset.coerceAtLeast(if (landscape) 14.dp else 8.dp)
    val topSafeTop = topInset.coerceAtLeast(8.dp)
    val bottomSafeStart = leftInset.coerceAtLeast(if (landscape) 14.dp else 10.dp)
    val bottomSafeEnd = rightInset.coerceAtLeast(if (landscape) 14.dp else 10.dp)
    val bottomSafeBottom = bottomInset.coerceAtLeast(if (landscape) 10.dp else 14.dp)
    val deckShape = RoundedCornerShape(12.dp)

    Box(Modifier.fillMaxSize()) {
        // Subtle matte studio edge scrims — keeps the video stage bright & unobstructed
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(topSafeTop + if (landscape) 92.dp else 128.dp)
                .background(
                    Brush.verticalGradient(listOf(Player4Palette.scrimEdge, Player4Palette.scrimMid, Color.Transparent)),
                ),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(bottomSafeBottom + if (landscape) 148.dp else 210.dp)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Player4Palette.scrimMid, Player4Palette.scrimEdge)),
                ),
        )

        // 1. Top Bar: Video title, truthful Audio & Decoder indicators, Audio/Subs/Playlist/Settings
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = topSafeStart, top = topSafeTop, end = topSafeEnd)
                .onGloballyPositioned { c ->
                    state.topBandBottomPx = c.positionInRoot().y + c.size.height
                },
        ) {
            ApprovedTopBarContent(
                state = state,
                style = PlayerStyle.POWER_PLAYER,
                landscape = landscape,
                screenWidthDp = screenWidthDp,
                hitRegistry = hitRegistry,
                onExit = onExit,
            )
        }

        // 2. Optional Center Transport Overlay (when Playback Control Position == Center)
        if (state.customization.controlsPosition == PlaybackControlsPosition.CENTER) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = leftInset.coerceAtLeast(16.dp)),
            ) {
                ApprovedTransportCluster(
                    state = state,
                    style = PlayerStyle.POWER_PLAYER,
                    hitRegistry = hitRegistry,
                    inCenterOverlay = true,
                )
            }
        }

        // 3. Matte Graphite Studio Bottom Deck: Precision Timeline + Approved 3-Zone Controls Row
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = bottomSafeStart, end = bottomSafeEnd, bottom = bottomSafeBottom)
                .onGloballyPositioned { coords ->
                    state.chromeTopPx = coords.positionInRoot().y
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(deckShape)
                    .background(BrandNavy.copy(alpha = 0.84f))
                    .border(1.dp, Player4Palette.glassBorder, deckShape)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                SharedTimelineRow(
                    state = state,
                    hitRegistry = hitRegistry,
                    horizontalPadding = 4.dp,
                    showFloatingBubble = true,
                )
                ApprovedBottomControlsRow(
                    state = state,
                    style = PlayerStyle.POWER_PLAYER,
                    landscape = landscape,
                    screenWidthDp = screenWidthDp,
                    hitRegistry = hitRegistry,
                )
            }
        }
    }
}
