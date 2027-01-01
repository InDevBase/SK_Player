@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/**
 * Debug-only test bridge for the integrated player.
 *
 * Real UI interactions are the primary test path (see `harness/p4_hit_test.sh`); this bridge
 * exists for the states a blind `adb input` cannot reach reliably (multi-finger pinch, a hidden
 * chrome that would otherwise auto-hide mid-capture, and exact dialog states). It is registered
 * only when `BuildConfig.DEBUG` is true, and it can only drive the player it belongs to.
 */
object DebugBridge {
    var handler: ((String) -> Boolean)? = null

    fun action(packageName: String) = "$packageName.DEBUG"
}

fun registerDebugBridge(context: Context, onCommand: (String) -> Boolean): BroadcastReceiver {
    check(com.skplayer.app.BuildConfig.DEBUG) { "Debug bridge is disabled in release builds" }
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (!com.skplayer.app.BuildConfig.DEBUG) return
            intent?.getStringExtra("cmd")?.let(onCommand)
        }
    }
    ContextCompat.registerReceiver(
        context.applicationContext,
        receiver,
        IntentFilter(DebugBridge.action(context.packageName)),
        // G4-11 accepted, with the reason on the record: adb cannot reach a NOT_EXPORTED
        // receiver here (verified: the command stopped arriving), and the whole bridge only
        // exists in debug builds (BuildConfig.DEBUG), never in a release APK.
        ContextCompat.RECEIVER_EXPORTED,
    )
    return receiver
}

/** Applies one debug command to the player state. Returns true when it was understood. */
fun Player4State.handleDebug(cmd: String, pip: (() -> Unit)? = null): Boolean {
    if (!com.skplayer.app.BuildConfig.DEBUG) return false
    val (verb, arg) = if (cmd.contains(':')) cmd.substringBefore(':') to cmd.substringAfter(':') else cmd to ""
    when (verb) {
        "open" -> {
            val idx = (arg.toIntOrNull() ?: 0)
            if (idx in entries.indices) playQueueItem(idx)
        }
        "hold" -> { holdChrome = true; showChrome() }
        "release" -> { holdChrome = false; showChrome() }
        "chrome" -> showChrome()
        "hide" -> hideChrome()
        "play" -> play()
        "pause" -> pause()
        "lock" -> if (!locked) toggleLock()
        "unlock" -> if (locked) toggleLock()
        "seek" -> seekTo(arg.toLongOrNull() ?: 0L)
        "drawer" -> if (arg.isEmpty() || arg == "root") openDrawer(null)
        else openDrawer(DrawerSection.entries.getOrNull(arg.toIntOrNull() ?: 0))
        "closedrawer" -> closeDrawer()
        "dialog" -> when (arg) {
            "aspect" -> showDialog(PlayerDialog.AspectRatio)
            "audio" -> showDialog(PlayerDialog.AudioTrack)
            "advaudio" -> showDialog(PlayerDialog.AdvancedAudio)
            "subtitle" -> showDialog(PlayerDialog.SubtitleTrack)
            "subtitlepanel" -> showDialog(PlayerDialog.SubtitlePanel)
            "speed" -> showDialog(PlayerDialog.Speed)
            "properties" -> showDialog(PlayerDialog.Properties)
            "settings" -> showDialog(PlayerDialog.Settings)
            "setplay" -> showDialog(PlayerDialog.SettingsPlayback)
            "setgest" -> showDialog(PlayerDialog.SettingsGestures)
            "setcustom" -> showDialog(PlayerDialog.SettingsCustomization)
            "setadv" -> showDialog(PlayerDialog.SettingsAdvanced)
            "abrepeat" -> showDialog(PlayerDialog.AbRepeat)
            "rename" -> showDialog(PlayerDialog.Rename)
            "confirmdelete" -> showDialog(PlayerDialog.ConfirmDelete)
            "sleeptimer" -> showDialog(PlayerDialog.SleepTimer)
            "queue" -> showDialog(PlayerDialog.Queue)
            "zoom" -> showDialog(PlayerDialog.VideoZoom)
            "decoder" -> showDialog(PlayerDialog.Decoder)
            "videoinfo" -> showDialog(PlayerDialog.VideoInfo)
            "soundboost" -> showDialog(PlayerDialog.SoundBoost)
            "equalizer" -> showDialog(PlayerDialog.Equalizer)
            "stereo" -> showDialog(PlayerDialog.Stereo)
            "substyle" -> showDialog(PlayerDialog.SubtitleStyle)
            "subsync" -> showDialog(PlayerDialog.SubtitleSync)
            "avsync" -> showDialog(PlayerDialog.AvSync)
            else -> Unit
        }
        "style" -> debugApplyPlayerStyle(arg)
        "entitlement" -> debugSetLiveEntitlement(arg)
        "customize" -> debugSetCustomization(arg)
        "vboost" -> debugSetVolumeBoost(arg)
        "decmode" -> debugSetDecoderMode(arg)
        "preflang" -> setPreferredAudioLanguage(arg.takeIf { !it.equals("default", true) && it.isNotBlank() })
        "speed" -> arg.toFloatOrNull()?.let { applySpeed(it) }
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
        "fitfill" -> cycleFitFillZoom()
        "rotate" -> toggleManualOrientation(arg.equals("port", true))
        "seekbtns" -> landscapeSeekButtons = arg.equals("on", true)
        "boost" -> setBoostDb(arg.toFloatOrNull() ?: 0f)
        "eqpreset" -> chooseEqPreset(arg.toIntOrNull() ?: 0)
        "subcolor" -> chooseSubtitleColor(arg.toIntOrNull() ?: 0)
        "subbg" -> chooseSubtitleBackground(arg.toIntOrNull() ?: 0)
        "subraise" -> subtitleRaised = arg.equals("on", true)
        "next" -> nextClip()
        "prev" -> previousClip()
        "queue" -> playQueueItem(arg.toIntOrNull() ?: 0)
        "pan" -> debugPan(arg.substringBefore(',').toFloatOrNull() ?: 0f, arg.substringAfter(',', "0").toFloatOrNull() ?: 0f)
        "scale" -> zoomScale = (arg.toFloatOrNull() ?: 1f).coerceIn(1f, 4f)
        "loop" -> chooseLoop(LoopMode.entries.firstOrNull { it.name.equals(arg, true) } ?: LoopMode.OFF)
        "shuffle" -> toggleShuffle()
        "ab" -> { if (abStartMs < 0) setAbStart() else if (abEndMs < 0) setAbEnd() else clearAb() }
        "sleep" -> setSleepTimer(arg.toIntOrNull() ?: 0)
        "sleepsec" -> setSleepTimerSeconds(arg.toLongOrNull() ?: 0L)
        "bg" -> setBackgroundAudio(arg.equals("on", true))
        "swdec" -> setPreferSoftwareDecoder(arg.equals("on", true))
        "resume" -> debugSetResumeEnabled(arg.equals("on", true))
        "seekstep" -> arg.toIntOrNull()?.takeIf { it in listOf(5, 10, 15, 30) }?.let { seekStepS = it }
        "suboff" -> selectSubtitle(null)
        "audio" -> when {
            arg.equals("off", true) -> selectAudio(null)
            arg.toIntOrNull() != null -> audioGroups.getOrNull(arg.toInt())?.let { selectAudio(it) }
            else -> audioGroups.firstOrNull {
                Player4MediaPolicy.normalizeLanguage(it.language) == Player4MediaPolicy.normalizeLanguage(arg) ||
                    it.label.contains(arg, ignoreCase = true)
            }?.let { selectAudio(it) }
        }
        "sub" -> when {
            arg.equals("off", true) -> selectSubtitle(null)
            arg.toIntOrNull() != null -> subtitleGroups.getOrNull(arg.toInt())?.let { selectSubtitle(it) }
            else -> subtitleGroups.firstOrNull {
                Player4MediaPolicy.normalizeLanguage(it.language) == Player4MediaPolicy.normalizeLanguage(arg) ||
                    it.label.contains(arg, ignoreCase = true)
            }?.let { selectSubtitle(it) }
        }
        "cachelimit" -> arg.toIntOrNull()?.let { debugApplyCacheLimit(it) }
        "cacheclear" -> debugClearStreamCache()
        "rename" -> renameCurrent(arg)
        "delete" -> deleteCurrent()
        // Debug-only queue surgery hook for the G20-05 device check (no provider delete).
        "afterdelete" -> entries.getOrNull(arg.toIntOrNull() ?: -1)?.let { afterDelete(it.key) }

        "suboffset" -> nudgeSubtitleOffset(arg.toLongOrNull() ?: 0L)
        "avoffset" -> nudgeAudioOffset(arg.toLongOrNull() ?: 0L)
        "pip" -> pip?.invoke()
        "fault" -> debugInjectFailure(arg)
        "subcfg" -> debugAttachSubtitle(arg)
        "report" -> {
            val pb = hitRegistry.boundsOf(ChromeActionId.PLAY_PAUSE)
            val playBtnStr = if (pb != null) "${((pb.left + pb.right) / 2f).toInt()},${((pb.top + pb.bottom) / 2f).toInt()}" else "none"
            val visibleHits = listOf(
                "rot" to ChromeActionId.ROTATE,
                "fit" to ChromeActionId.FIT_FILL,
                "pip" to ChromeActionId.PIP,
                "spd" to ChromeActionId.SPEED,
                "prev" to ChromeActionId.PREV,
                "rew" to ChromeActionId.REWIND,
                "fwd" to ChromeActionId.FORWARD,
                "next" to ChromeActionId.NEXT,
                "lock" to ChromeActionId.LOCK,
                "dec" to ChromeActionId.DECODER,
                "aud" to ChromeActionId.AUDIO,
                "sub" to ChromeActionId.SUBTITLE,
                "pl" to ChromeActionId.PLAYLIST,
                "set" to ChromeActionId.SETTINGS,
            ).joinToString(",") { (k, id) -> "$k=${if (hitRegistry.boundsOf(id) != null) 1 else 0}" }
            android.util.Log.i(
                "SKSTATE",
                "playing=$isPlaying locked=$locked chrome=$chromeVisible drawer=$drawerOpen " +
                    "style=${Player4Palette.activeStyle.id} stylePreview=${Player4Palette.isPreviewStyle} ephemeral=$ephemeralSession playBtn=$playBtnStr " +
                    "ctrlPos=${customization.controlsPosition.id} custom=${customization.summaryCode()} hitBtns=$visibleHits " +
                    "speed=$speed pos=$positionMs dur=$durationMs dialog=${dialog?.javaClass?.simpleName} aspect=${aspect.name} zoomMode=${zoomMode.name} " +
                    "orientation=${orientationLock} video=${videoWidth}x${videoHeight} bright=${(brightness * 100).toInt()} vol=${(volume * 100).toInt()} volPct=$volumePercent vboost=$volumeBoostEnabled boostAvail=$boostAvailable route=${audioRouteSafety.name} extAudio=$externalHearingDevice " +
                    "scale=$zoomScale pan=$panX,$panY seekbtns=$landscapeSeekButtons seekStep=$seekStepS " +
                    "autoHide=$autoHideMs autoNext=$autoPlayNext keepOn=$keepScreenOn swPref=$preferSoftwareDecoder decMode=${decoderMode.id} prefLang=${preferredAudioLanguage ?: "default"} " +
                    "resume=${debugIsResumeEnabled()} subOff=${debugSubtitlesDisabled()} " +
                    "audIdx=${selectedAudio ?: -1} audLang=${selectedAudio?.let { audioGroups.getOrNull(it)?.language } ?: "none"} audTotal=${audioGroups.size} audSup=${audioGroups.count { it.supported }} audUnsup=${audioGroups.count { !it.supported }} audBadge=${activeAudioTelemetry().replace(" ", "")} " +
                    "subIdx=${selectedSubtitle ?: -1} pipSup=$pipSupported " +
                    "pad=${(subtitlePadFraction * 1000).toInt() / 1000f} " +
                    "decoder=${decoderName ?: "none"} kind=${decoderKind.label} audDec=${audioDecoderName ?: "none"} session=$audioSessionId " +
                    "boostDb=$boostDb readBack=${audioFx.readBackDb()} eq=${eqAvailable} eqPreset=${audioFx.eqPreset} " +
                    "subOffset=${subtitleOffsetMs} avOffset=${audioOffsetMs} " +
                    "livePos=${livePosition()} renderedPtsMs=${renderedVideoPtsMs()} frameErrMs=${frameAccuracyErrorMs()} clockLagMs=${kotlin.math.abs(livePosition() - positionMs)} sessions=${ActivePlaybackSession.activeCount()} sleepRemainMs=${sleepRemainingMs()} " +
                    "tracks=${tracksSummary()} owner=${engineOwner()} clip=${clip.key} q=${queueIndex}/${entries.size} err=${(lastError ?: "-").replace(' ', '_')} loop=${loopMode.name} shuffle=$shuffle " +
                    "${debugCacheReport()} ${streamBoostDiagnostics()}",
            )
        }
        else -> return false
    }
    return true
}
