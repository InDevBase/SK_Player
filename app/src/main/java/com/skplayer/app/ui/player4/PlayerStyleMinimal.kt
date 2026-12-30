@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Cinematic Minimal ("Obsidian Cinema") — Premium Exclusive Player Style.
 *
 * Pure borderless immersion: zero cards or heavy pill containers, smooth edge-only cinema scrims,
 * delicate hairline Play/Pause hero ring, and maximum uncluttered frame visibility while sharing
 * the exact approved controls arrangement and `PlayerCustomization` engine.
 */
@Composable
internal fun CinematicMinimalChrome(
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
    val topSafeStart = leftInset.coerceAtLeast(if (landscape) 14.dp else 6.dp)
    val topSafeEnd = rightInset.coerceAtLeast(if (landscape) 14.dp else 6.dp)
    val topSafeTop = topInset.coerceAtLeast(if (landscape) 8.dp else 10.dp)
    val bottomSafeStart = leftInset.coerceAtLeast(if (landscape) 18.dp else 10.dp)
    val bottomSafeEnd = rightInset.coerceAtLeast(if (landscape) 18.dp else 10.dp)
    val bottomSafeBottom = bottomInset.coerceAtLeast(if (landscape) 10.dp else 14.dp)

    Box(Modifier.fillMaxSize()) {
        // Borderless cinema edge scrims (zero box borders or floating containers)
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(topSafeTop + if (landscape) 90.dp else 128.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Player4Palette.scrimEdge, Player4Palette.scrimMid, Color.Transparent),
                    ),
                ),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(bottomSafeBottom + if (landscape) 148.dp else 210.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Player4Palette.scrimMid, Player4Palette.scrimEdge),
                    ),
                ),
        )

        // 1. Borderless Top Bar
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
                style = PlayerStyle.CINEMATIC_MINIMAL,
                landscape = landscape,
                screenWidthDp = screenWidthDp,
                hitRegistry = hitRegistry,
                onExit = onExit,
            )
        }

        // 2. Optional Borderless Center Transport (when Playback Control Position == Center)
        if (state.customization.controlsPosition == PlaybackControlsPosition.CENTER) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = leftInset.coerceAtLeast(16.dp)),
            ) {
                ApprovedTransportCluster(
                    state = state,
                    style = PlayerStyle.CINEMATIC_MINIMAL,
                    hitRegistry = hitRegistry,
                    inCenterOverlay = true,
                )
            }
        }

        // 3. Borderless Cinema Bottom Strip
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = bottomSafeStart, end = bottomSafeEnd, bottom = bottomSafeBottom)
                .onGloballyPositioned { coords ->
                    state.chromeTopPx = coords.positionInRoot().y
                },
        ) {
            Column(Modifier.fillMaxWidth()) {
                SharedTimelineRow(
                    state = state,
                    hitRegistry = hitRegistry,
                    horizontalPadding = 4.dp,
                )
                ApprovedBottomControlsRow(
                    state = state,
                    style = PlayerStyle.CINEMATIC_MINIMAL,
                    landscape = landscape,
                    screenWidthDp = screenWidthDp,
                    hitRegistry = hitRegistry,
                )
            }
        }
    }
}
