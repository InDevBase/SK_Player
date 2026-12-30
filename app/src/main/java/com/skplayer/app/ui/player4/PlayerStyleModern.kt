@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Premium Modern ("Aurora Glass Islands") — Premium Exclusive Player Style.
 *
 * Sculpted floating translucent glass capsules inset comfortably from screen edges and cutouts,
 * luminous hairline glass borders, and the Aurora Cyan→Blue gradient halo Play/Pause hero.
 * Uses GPU-light alpha fills + crisp borders (zero expensive live blur) for smooth 60 fps on
 * budget Android hardware while applying the exact approved controls & `PlayerCustomization`.
 */
@Composable
internal fun PremiumModernChrome(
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
    val topSafeStart = leftInset.coerceAtLeast(if (landscape) 16.dp else 10.dp)
    val topSafeEnd = rightInset.coerceAtLeast(if (landscape) 16.dp else 10.dp)
    val topSafeTop = topInset.coerceAtLeast(if (landscape) 12.dp else 10.dp)
    val bottomSafeStart = leftInset.coerceAtLeast(if (landscape) 16.dp else 10.dp)
    val bottomSafeEnd = rightInset.coerceAtLeast(if (landscape) 16.dp else 10.dp)
    val bottomSafeBottom = bottomInset.coerceAtLeast(if (landscape) 12.dp else 14.dp)
    val topCapsuleShape = RoundedCornerShape(24.dp)
    val dockCapsuleShape = RoundedCornerShape(24.dp)

    Box(Modifier.fillMaxSize()) {
        // Gentle ambient contrast dim behind floating glass capsules
        Box(Modifier.fillMaxSize().background(BrandNavy.copy(alpha = 0.16f)))

        // 1. Sculpted Floating Glass Top Capsule
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = topSafeStart, top = topSafeTop, end = topSafeEnd)
                .onGloballyPositioned { c ->
                    state.topBandBottomPx = c.positionInRoot().y + c.size.height
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(topCapsuleShape)
                    .background(Player4Palette.glassFillStrong)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), topCapsuleShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                ApprovedTopBarContent(
                    state = state,
                    style = PlayerStyle.PREMIUM_MODERN,
                    landscape = landscape,
                    screenWidthDp = screenWidthDp,
                    hitRegistry = hitRegistry,
                    onExit = onExit,
                )
            }
        }

        // 2. Optional Floating Center Transport (when Playback Control Position == Center)
        if (state.customization.controlsPosition == PlaybackControlsPosition.CENTER) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = leftInset.coerceAtLeast(16.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(40.dp))
                        .background(Player4Palette.glassFillStrong)
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(40.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    ApprovedTransportCluster(
                        state = state,
                        style = PlayerStyle.PREMIUM_MODERN,
                        hitRegistry = hitRegistry,
                        inCenterOverlay = true,
                    )
                }
            }
        }

        // 3. Sculpted Floating Glass Bottom Dock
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
                    .clip(dockCapsuleShape)
                    .background(Player4Palette.glassFillStrong)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), dockCapsuleShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                SharedTimelineRow(
                    state = state,
                    hitRegistry = hitRegistry,
                    horizontalPadding = 4.dp,
                )
                ApprovedBottomControlsRow(
                    state = state,
                    style = PlayerStyle.PREMIUM_MODERN,
                    landscape = landscape,
                    screenWidthDp = screenWidthDp,
                    hitRegistry = hitRegistry,
                )
            }
        }
    }
}
