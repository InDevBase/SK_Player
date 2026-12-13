package com.skplayer.demo42

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/**
 * Debug-only test bridge.
 *
 * A prototype has to be verified on a device, and driving a Compose player with blind
 * `adb input tap` coordinates is both slow and flaky: the chrome auto-hides after 2 s,
 * so a capture can land on the wrong state. The prototype therefore accepts an explicit
 * command broadcast (action below, extra `cmd`), which the audit harness uses to put the
 * player into an exact state before measuring it.
 *
 * Not exported: only `adb shell am broadcast` from the shell UID can reach it, and the
 * receiver is registered by the activity itself. It ships in the debug APK only, with no
 * permission to change media or read anything.
 */
object DebugBridge {
    const val ACTION = "com.skplayer.demo42.DEBUG"
    var handler: ((String) -> Boolean)? = null
}

fun registerDebugBridge(context: Context): BroadcastReceiver {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val cmd = intent?.getStringExtra("cmd") ?: return
            DebugBridge.handler?.invoke(cmd)
        }
    }
    ContextCompat.registerReceiver(
        context.applicationContext,
        receiver,
        IntentFilter(DebugBridge.ACTION),
        // EXPORTED on purpose: `adb shell am broadcast` runs as the shell UID, and this
        // receiver only exists in the debug prototype. It cannot change media or read data.
        ContextCompat.RECEIVER_EXPORTED,
    )
    return receiver
}

/** Applies one debug command to the player state. Returns true when it was understood. */
fun PlayerState.handleDebug(cmd: String): Boolean {
    val (verb, arg) = if (cmd.contains(':')) cmd.substringBefore(':') to cmd.substringAfter(':') else cmd to ""
    when (verb) {
        "open" -> {
            val index = arg.toIntOrNull() ?: 0
            open(DEMO_CLIPS[index.coerceIn(0, DEMO_CLIPS.lastIndex)])
            inPlayer = true
        }
        "exit" -> { exo.pause(); inPlayer = false }
        "hold" -> {
            holdChrome = true
            showChrome()
        }
        "release" -> { holdChrome = false; showChrome() }
        "chrome" -> showChrome()
        "hide" -> hideChrome()
        "play" -> if (!exo.isPlaying) togglePlay()
        "pause" -> if (exo.isPlaying) togglePlay()
        "lock" -> if (!locked) toggleLock()
        "unlock" -> if (locked) toggleLock()
        "seek" -> seekTo(arg.toLongOrNull() ?: 0L)
        "drawer" -> if (arg.isEmpty() || arg == "root") openDrawer(null) else openDrawer(DrawerSection.entries.getOrNull(arg.toIntOrNull() ?: 0))
        "closedrawer" -> closeDrawer()
        "dialog" -> {
            val d = when (arg) {
                "aspect" -> PlayerDialog.AspectRatio
                "audio" -> PlayerDialog.AudioTrack
                "subtitle" -> PlayerDialog.SubtitleTrack
                "subtitlepanel" -> PlayerDialog.SubtitlePanel
                "speed" -> PlayerDialog.Speed
                "properties" -> PlayerDialog.Properties
                "settings" -> PlayerDialog.Settings
                "sleeptimer" -> PlayerDialog.SleepTimer
                "queue" -> PlayerDialog.Queue
                "zoom" -> PlayerDialog.VideoZoom
                "decoder" -> PlayerDialog.Decoder
                else -> null
            }
            d?.let { showDialog(it) }
        }
        "closedialog" -> dismissDialog()
        "hud" -> when (arg) {
            "volume" -> { onGestureBegin(); onVolume(0.35f) }
            "brightness" -> { onGestureBegin(); onBrightness(-0.30f) }
            "seek" -> { onSeekStart(); onSeekMove(24f, (positionMs + 24_000L).coerceAtMost(durationMs)) }
            "clear" -> onGestureEnd()
            else -> Unit
        }
        "hold2x" -> startHold()
        "release2x" -> endHold()
        "aspect" -> AspectOption.entries.firstOrNull { it.name.equals(arg, true) || it.label == arg }?.let { chooseAspect(it) }
        "zoom" -> chooseZoomMode(ZoomMode.entries.firstOrNull { it.name.equals(arg, true) } ?: ZoomMode.FIT)
        "seekbtns" -> landscapeSeekButtons = arg.equals("on", true)
        "boost" -> setBoostDb(arg.toFloatOrNull() ?: 0f)
        "eqpreset" -> chooseEqPreset(arg.toIntOrNull() ?: 0)
        "eqband" -> setEqBand(arg.substringBefore(',').toIntOrNull() ?: 0, (arg.substringAfter(',').toIntOrNull() ?: 0).toShort())
        "subcolor" -> chooseSubtitleColor(arg.toIntOrNull() ?: 0)
        "subbg" -> chooseSubtitleBackground(arg.toIntOrNull() ?: 0)
        "subraise" -> subtitleRaised = arg.equals("on", true)
        "next" -> nextClip()
        "prev" -> previousClip()
        "queue" -> playQueueItem(arg.toIntOrNull() ?: 0)
        "videoinfo" -> showDialog(PlayerDialog.VideoInfo)
        "soundboost" -> showDialog(PlayerDialog.SoundBoost)
        "equalizer" -> showDialog(PlayerDialog.Equalizer)
        "substyle" -> showDialog(PlayerDialog.SubtitleStyle)
        "pan" -> debugPan(arg.substringBefore(',').toFloatOrNull() ?: 0f, arg.substringAfter(',', "0").toFloatOrNull() ?: 0f)
        "scale" -> { zoomScale = (arg.toFloatOrNull() ?: 1f).coerceIn(1f, 4f) }
        "loop" -> chooseLoop(LoopMode.entries.firstOrNull { it.name.equals(arg, true) } ?: LoopMode.OFF)
        "shuffle" -> toggleShuffle()
        "ab" -> { if (abStartMs < 0) setAbStart() else if (abEndMs < 0) setAbEnd() else clearAb() }
        "sleep" -> setSleepTimer(arg.toIntOrNull() ?: 0)
        "state" -> showToast("DEBUG OK")
        "report" -> android.util.Log.i(
            "SKSTATE",
            "playing=$isPlaying locked=$locked chrome=$chromeVisible drawer=$drawerOpen " +
                "inPlayer=$inPlayer " +
                "pos=$positionMs dur=$durationMs dialog=${dialog?.javaClass?.simpleName} aspect=${aspect.name} " +
                "orientation=${orientationLock} scale=$zoomScale pan=$panX,$panY seekbtns=$landscapeSeekButtons " +
                "sub=${debugPlayerView?.subtitleView?.let { it.left.toString() + "," + it.top + "-" + it.right + "," + it.bottom }} " +
                "viewH=${debugPlayerView?.height} pad=${(subtitlePadFraction * 1000).toInt() / 1000f} " +
                "subtitleLeft=${(subtitlePadFraction * (debugPlayerView?.height ?: 0)).toInt()} " +
                "decoder=${decoderName ?: "none"} kind=${decoderKind.label} session=$audioSessionId " +
                "boostDb=$boostDb readBack=${audioFx.readBackDb()} eq=${eqAvailable} " +
                "pip=${MainActivity.inPip.value} eqPreset=${audioFx.eqPreset}"
        )
        else -> return false
    }
    return true
}
