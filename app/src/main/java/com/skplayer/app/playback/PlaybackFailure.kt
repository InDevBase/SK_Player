package com.skplayer.app.playback

import androidx.media3.common.PlaybackException

/**
 * A structured playback failure.
 *
 * Before this existed the player kept only `error.message` as a string, so the UI
 * could not tell a dead network apart from a codec the device cannot decode, and
 * a fallback could not be decided.
 *
 * Two rules (audit E06):
 * 1. **A permanent failure is never retried.** A missing file, a revoked
 *    permission, an unsupported container or malformed media will fail again;
 *    retrying only burns battery and delays the message.
 * 2. **The user never sees a raw exception message.** Every kind has one
 *    predefined sentence. Raw Media3 text can carry a URL, a provider name or a
 *    file path.
 */
enum class FailureKind {
    /** The link or file cannot be opened at all. */
    SOURCE_UNAVAILABLE,

    /** The device has no decoder for this codec/profile. */
    DECODER_UNSUPPORTED,

    /** A decoder existed but failed to initialise or decode. */
    DECODER_FAILED,

    /** The container/format is not supported by this build. */
    CONTAINER_UNSUPPORTED,

    /** Network connection failed, timed out or the stream dropped. */
    NETWORK,

    /** The server rejected the request (auth/HTTP error). */
    SERVER,

    /** The app may not read the URI (revoked grant). */
    PERMISSION,

    /** The media is malformed, truncated or unreadable at the requested position. */
    MALFORMED,

    /** Audio output could not be initialised or written. */
    AUDIO_OUTPUT,

    /** Anything else, with the raw Media3 code kept for the report. */
    OTHER,
}

data class PlaybackFailure(
    val kind: FailureKind,
    val code: Int,
    /** A transient failure is worth retrying once, unchanged. */
    val retryable: Boolean,
    /**
     * A different decoder *could* plausibly play this. This is a prediction from
     * the failure code, not a promise: Media3 re-runs decoder selection on a
     * re-prepare, and `DecoderPolicy`/`CodecProbe` only describe what exists
     * (audit E05). Nothing here claims a software decoder will be used.
     */
    val decoderMayHelp: Boolean,
) {
    /** One predefined, sanitised sentence per kind. Never a raw exception message. */
    fun message(isNetwork: Boolean): String = when (kind) {
        FailureKind.SOURCE_UNAVAILABLE ->
            if (isNetwork) "This stream could not be opened." else "This file could not be opened."
        FailureKind.DECODER_UNSUPPORTED ->
            "This device has no decoder for this video format."
        FailureKind.DECODER_FAILED ->
            "The video decoder stopped. Try playing it again."
        FailureKind.CONTAINER_UNSUPPORTED ->
            "This file's container is not supported."
        FailureKind.NETWORK ->
            "The network connection dropped. Check your connection and retry."
        FailureKind.SERVER ->
            "The server refused the request. The link may have expired."
        FailureKind.PERMISSION ->
            "Access to this file was lost. Pick it again or restore storage access."
        FailureKind.MALFORMED ->
            "This file appears to be damaged or incomplete."
        FailureKind.AUDIO_OUTPUT ->
            "This device could not play the audio track. Check the audio output and try again."
        FailureKind.OTHER ->
            if (isNetwork) "This stream cannot be played." else "This video cannot be played."
    }
}

object PlaybackFailureClassifier {

    /**
     * Maps a Media3 error code to a structured failure.
     *
     * The `ERROR_CODE_*` values are compile-time constants, so this function has
     * no Android dependency and is covered by JVM tests.
     */
    fun classify(code: Int): PlaybackFailure = when (code) {

        // Transient transport problems: one retry is worth it.
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        ->
            PlaybackFailure(FailureKind.NETWORK, code, retryable = true, decoderMayHelp = false)

        // A timeout with no further detail: retry once, but do not blame the decoder.
        PlaybackException.ERROR_CODE_TIMEOUT ->
            PlaybackFailure(FailureKind.OTHER, code, retryable = true, decoderMayHelp = false)

        // Permanent server rejections: a 4xx/5xx or a content type we cannot use.
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
        ->
            PlaybackFailure(FailureKind.SERVER, code, retryable = false, decoderMayHelp = false)

        // Audit E06: no permission is a permission problem, not a server problem.
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
            PlaybackFailure(FailureKind.PERMISSION, code, retryable = false, decoderMayHelp = false)

        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        ->
            PlaybackFailure(
                FailureKind.SOURCE_UNAVAILABLE, code, retryable = false, decoderMayHelp = false,
            )

        // A read outside the source's range means the file/stream is inconsistent
        // with its own length — retrying the same range cannot fix it.
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ->
            PlaybackFailure(FailureKind.MALFORMED, code, retryable = false, decoderMayHelp = false)

        // Audit E06: an unsupported container is not a malformed file, and no
        // decoder choice changes it.
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        ->
            PlaybackFailure(
                FailureKind.CONTAINER_UNSUPPORTED, code, retryable = false, decoderMayHelp = false,
            )

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        ->
            PlaybackFailure(FailureKind.MALFORMED, code, retryable = false, decoderMayHelp = false)

        // Decoder problems: Media3 re-runs decoder selection on a re-prepare, so
        // an init failure is worth one retry; a missing capability is not.
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
            PlaybackFailure(FailureKind.DECODER_FAILED, code, retryable = true, decoderMayHelp = true)

        PlaybackException.ERROR_CODE_DECODING_FAILED ->
            PlaybackFailure(
                FailureKind.DECODER_FAILED, code, retryable = false, decoderMayHelp = true,
            )

        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        ->
            PlaybackFailure(
                FailureKind.DECODER_UNSUPPORTED, code, retryable = false, decoderMayHelp = true,
            )

        // Audit E06: audio output is its own failure class — a different video
        // decoder cannot fix it, and looping on it is pointless.
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
        ->
            PlaybackFailure(
                FailureKind.AUDIO_OUTPUT, code, retryable = false, decoderMayHelp = false,
            )

        else -> PlaybackFailure(FailureKind.OTHER, code, retryable = false, decoderMayHelp = false)
    }
}
