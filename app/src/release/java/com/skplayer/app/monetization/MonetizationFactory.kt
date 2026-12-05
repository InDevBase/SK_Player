package com.skplayer.app.monetization

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Release implementation: nothing at all.
 *
 * The release build type does not compile the advertising, consent or billing SDKs, so this file
 * cannot accidentally reference them. That is the structural answer to "release OFF mode must not
 * crash because of a missing AdMob application id": in release there is no SDK to initialise and no
 * application id to be wrong.
 */
object MonetizationFactory {

    fun create(context: Context): MonetizationBridge = NoOpMonetizationBridge

    @Composable
    fun Banner(bridge: MonetizationBridge, modifier: Modifier) {
        // Intentionally empty: production shows no advertising until the owner supplies real IDs.
    }
}
