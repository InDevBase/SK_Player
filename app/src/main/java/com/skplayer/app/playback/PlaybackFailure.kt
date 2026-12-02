package com.skplayer.app.playback

import androidx.media3.common.PlaybackException

/**
 * A structured playback failure.
 *
 * Before this existed the player kept only `error.message` as a string, so the UI
 * could not tell a dead network apart from a codec the device cannot decode, and
 * a fallback could not be decided. The classification is pure (it compares the
 * `PlaybackException` error codes, which are compile-time constants) so every
 * branch is unit tested.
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

    /** The media is malformed or truncated. */
    MALFORMED,

    /** Anything else, with the raw Media3 code kept for the report. */
    OTHER,
}

data class PlaybackFailure(
    val kind: FailureKind,
    val code: Int,
    /** A transient failure is worth retrying without changing the decoder. */
    val retryable: Boolean,
    /** A software/lower-priority decoder may play what the hardware decoder refused. */
    val fallbackCandidate: Boolean,
) {
    /** Short, sanitised, user-facing text. No URI, no code, no stack trace. */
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
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
        ->
            PlaybackFailure(FailureKind.NETWORK, code, retryable = true, fallbackCandidate = false)

        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        ->
            PlaybackFailure(FailureKind.SERVER, code, retryable = true, fallbackCandidate = false)

        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            PlaybackFailure(
                FailureKind.SOURCE_UNAVAILABLE, code, retryable = false, fallbackCandidate = false,
            )

        PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
            PlaybackFailure(FailureKind.SERVER, code, retryable = false, fallbackCandidate = false)

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        ->
            PlaybackFailure(
                FailureKind.MALFORMED, code, retryable = false, fallbackCandidate = true,
            )

        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
            PlaybackFailure(
                FailureKind.DECODER_FAILED, code, retryable = false, fallbackCandidate = true,
            )

        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        ->
            PlaybackFailure(
                FailureKind.DECODER_UNSUPPORTED, code, retryable = false, fallbackCandidate = true,
            )

        PlaybackException.ERROR_CODE_DECODING_FAILED ->
            PlaybackFailure(
                FailureKind.DECODER_FAILED, code, retryable = false, fallbackCandidate = true,
            )

        PlaybackException.ERROR_CODE_DRM_UNSPECIFIED,
        PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
        PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
        PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
        PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION,
        PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR,
        PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED,
        ->
            PlaybackFailure(FailureKind.OTHER, code, retryable = false, fallbackCandidate = false)

        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
        ->
            PlaybackFailure(
                FailureKind.DECODER_FAILED, code, retryable = true, fallbackCandidate = true,
            )

        else -> PlaybackFailure(FailureKind.OTHER, code, retryable = false, fallbackCandidate = false)
    }
}
