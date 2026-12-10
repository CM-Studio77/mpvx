package com.cmstudio.player.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackEngineRecoveryPolicyTest {

    @Test
    fun sanitizeDeclaredMimeType_ignoresOpaqueAndExtractsFromUrlHints() {
        assertNull(
            PlaybackEngineResolver.sanitizeDeclaredMimeType(
                rawMimeType = "application/octet-stream",
                uriString = "https://cdn.example.com/watch/item123"
            )
        )
        assertNull(
            PlaybackEngineResolver.sanitizeDeclaredMimeType(
                rawMimeType = "video/*",
                uriString = "https://cdn.example.com/watch/item123"
            )
        )
        assertEquals(
            "video/x-matroska",
            PlaybackEngineResolver.sanitizeDeclaredMimeType(
                rawMimeType = "application/octet-stream",
                uriString = "https://cdn.example.com/stream?id=7&format=mkv"
            )
        )
        assertEquals(
            "application/x-mpegURL",
            PlaybackEngineResolver.sanitizeDeclaredMimeType(
                rawMimeType = null,
                uriString = "https://cdn.example.com/live/master.m3u8?token=abc"
            )
        )
        assertEquals(
            "video/mp4",
            PlaybackEngineResolver.sanitizeDeclaredMimeType(
                rawMimeType = "video/mp4",
                uriString = "https://cdn.example.com/video"
            )
        )
    }

    @Test
    fun shouldBypassStreamDiskCache_bypassesLocalLoopbackAndManifests() {
        assertTrue(PlaybackEngineResolver.shouldBypassStreamDiskCache("file:///storage/emulated/0/movie.mkv", null))
        assertTrue(PlaybackEngineResolver.shouldBypassStreamDiskCache("content://media/external/video/12", null))
        assertTrue(PlaybackEngineResolver.shouldBypassStreamDiskCache("http://127.0.0.1:8080/proxy/1", "video/x-matroska"))
        assertTrue(PlaybackEngineResolver.shouldBypassStreamDiskCache("http://localhost:9000/stream", null))
        assertTrue(PlaybackEngineResolver.shouldBypassStreamDiskCache("https://cdn.example.com/live/index.m3u8", null))
        assertTrue(PlaybackEngineResolver.shouldBypassStreamDiskCache("https://cdn.example.com/stream", "application/dash+xml"))
        assertTrue(PlaybackEngineResolver.shouldBypassStreamDiskCache("rtsp://cam.example.com/feed", null))

        assertFalse(
            PlaybackEngineResolver.shouldBypassStreamDiskCache(
                "https://cdn.example.com/movies/sample.mkv?token=xyz",
                "video/x-matroska"
            )
        )
        assertFalse(
            PlaybackEngineResolver.shouldBypassStreamDiskCache(
                "http://vod.example.com/video.mp4",
                null
            )
        )
    }

    @Test
    fun classifyNativeError_handlesLiveWindowAudioMergeAndDecoderFallback() {
        assertEquals(
            NativeRecoveryDecision.LIVE_WINDOW_RECOVER,
            PlaybackEngineRecoveryPolicy.classifyNativeError(
                errorCodeName = "ERROR_CODE_BEHIND_LIVE_WINDOW",
                causeClassNames = listOf("androidx.media3.exoplayer.source.BehindLiveWindowException"),
                isNetworkStream = true
            )
        )
        assertEquals(
            NativeRecoveryDecision.RETRY_WITHOUT_EXTERNAL_AUDIO,
            PlaybackEngineRecoveryPolicy.classifyNativeError(
                errorCodeName = "ERROR_CODE_IO_FILE_NOT_FOUND",
                causeClassNames = emptyList(),
                hasExternalAudioTracks = true,
                isNetworkStream = false
            )
        )
        assertEquals(
            NativeRecoveryDecision.FALLBACK_TO_MPV,
            PlaybackEngineRecoveryPolicy.classifyNativeError(
                errorCodeName = "ERROR_CODE_DECODER_INIT_FAILED",
                causeClassNames = listOf("androidx.media3.exoplayer.mediacodec.MediaCodecRenderer\$DecoderInitializationException"),
                rendererMimeType = "video/dolby-vision",
                isNetworkStream = false
            )
        )
        assertEquals(
            NativeRecoveryDecision.FALLBACK_TO_MPV,
            PlaybackEngineRecoveryPolicy.classifyNativeError(
                errorCodeName = "ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT",
                causeClassNames = emptyList(),
                isNetworkStream = true
            )
        )
        assertEquals(
            NativeRecoveryDecision.UNRECOVERABLE,
            PlaybackEngineRecoveryPolicy.classifyNativeError(
                errorCodeName = "ERROR_CODE_IO_FILE_NOT_FOUND",
                causeClassNames = emptyList(),
                hasExternalAudioTracks = false,
                isNetworkStream = false
            )
        )
    }

    @Test
    fun collectCauseChainNames_guardsAgainstCyclicCauses() {
        val root = IllegalStateException("root")
        val child = RuntimeException("child", root)
        val chain = PlaybackEngineRecoveryPolicy.collectCauseChainNames(child)
        assertEquals(listOf("java.lang.RuntimeException", "java.lang.IllegalStateException"), chain)
        assertTrue(BufferingDebouncePolicy.SHOW_DELAY_MS in 150L..500L)
        assertTrue(BufferingDebouncePolicy.HIDE_DELAY_MS in 100L..500L)
    }
}
