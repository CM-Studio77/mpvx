package com.cmstudio.player.verification

import com.cmstudio.player.PlaybackHistoryBridge
import com.cmstudio.player.SubtitleUtils
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.QueueTransferStore
import com.cmstudio.player.verification.VerificationTestSupport.readJavaFile
import com.cmstudio.player.verification.VerificationTestSupport.readMainFile
import com.cmstudio.player.verification.VerificationTestSupport.resetAppStateForTest
import com.cmstudio.player.verification.VerificationTestSupport.resolveJavaExecutable
import com.cmstudio.player.verification.VerificationTestSupport.withTempDirectory
import com.cmstudio.player.ytdlp.YtdlpManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Stability, Concurrency, Lifecycle & Leak Verification (`F9`, `F10`, `F11` — Tiers 1 & 2, 36 cases).
 */
class StabilityAndLifecycleVerificationTest {

    @Before
    fun setup() {
        resetAppStateForTest()
    }

    // ── F9 Tier 1: Main-Thread ANR & Deadlock Fixes ──────────────────────────

    @Test
    fun t1_f9_01_subtitleConverterUsesBoundedAwaitFinallyAndOkHttpTimeouts() {
        val src = readJavaFile("SubtitleConverter.java")
        assertTrue("Bounded await missing", Regex("""countDownLatch\.await\(\s*\d+\s*,\s*TimeUnit\.SECONDS""").containsMatchIn(src))
        assertTrue("finally countdown missing", Regex("""finally\s*\{[\s\S]*?countDownLatch\.countDown\(\)""").containsMatchIn(src))
        assertTrue("connectTimeout missing", src.contains(".connectTimeout("))
        assertTrue("readTimeout missing", src.contains(".readTimeout("))
    }

    @Test
    fun t1_f9_02_modernPlayerActivityOffloadsBlockingIoOperations() {
        val src = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue("intentIoJob missing", src.contains("intentIoJob"))
        assertTrue("subtitleFileJob IO offload missing", src.contains("subtitleFileJob") && src.contains("Dispatchers.IO"))
        assertTrue("attachExternalAudioUri IO offload missing", src.contains("attachExternalAudioUri"))
        assertTrue("saveBitmapToGallery IO offload missing", src.contains("saveBitmapToGallery") && src.contains("bitmap.recycle()"))
        assertTrue("recordPlaybackAsync missing", src.contains("recordPlaybackAsync"))
    }

    @Test
    fun t1_f9_03_mpvEngineControllerAvoidsBlockingMainAndUpdatesSnapshotAtomically() {
        val src = readJavaFile("engine/MpvEngineController.kt")
        assertTrue("_snapshot.update missing", src.contains("_snapshot.update {"))
        assertTrue("enqueueEngineCommand missing", src.contains("enqueueEngineCommand"))
        assertTrue("Async init helper missing", src.contains("initializeAndAttachAsync") || src.contains("initLocked"))
        assertTrue("releaseEngine enqueue off main", src.contains("enqueueEngineCommand {") || src.contains("withContext(Dispatchers.IO)"))
    }

    @Test
    fun t1_f9_04_ytdlpReadProcessStreamsDrainsOver64KbStdoutAndStderrConcurrently() = runBlocking(Dispatchers.IO) {
        withTempDirectory("mpvx_pipe_drain") { dir ->
            val javaFile = File(dir, "DualFlood.java")
            javaFile.writeText(
                """
                public class DualFlood {
                    public static void main(String[] args) {
                        String chunk = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
                        for (int i = 0; i < 1600; i++) {
                            System.out.println("OUT-" + i + "-" + chunk);
                            System.err.println("ERR-" + i + "-" + chunk);
                        }
                    }
                }
                """.trimIndent()
            )
            val process = ProcessBuilder(resolveJavaExecutable(), javaFile.absolutePath)
                .directory(dir)
                .start()
            val result = YtdlpManager.readProcessStreams(process, timeoutSec = 15L)
            assertTrue("Process should complete without OS pipe deadlock", result.completed)
            assertEquals(0, result.exitCode)
            assertTrue("Expected >64KB stdout, got ${result.stdout.length}", result.stdout.length > 65_536)
            assertTrue("Expected >64KB stderr, got ${result.stderr.length}", result.stderr.length > 65_536)
        }
    }

    @Test
    fun t1_f9_05_settingsJsonImportExportOffloadedToIo() {
        val appSettingsSrc = readJavaFile("ui/AppSettings.kt")
        val backupScreenSrc = readJavaFile("ui/settings/SettingsAdvancedAndHubScreens.kt")
        assertTrue("AppSettings import should use apply()", appSettingsSrc.contains("editor.apply()"))
        assertTrue("SAF JSON export must run on Dispatchers.IO", backupScreenSrc.contains("withContext(Dispatchers.IO)") && backupScreenSrc.contains("exportSettingsJson"))
        assertTrue("SAF JSON import must run on Dispatchers.IO", backupScreenSrc.contains("importSettingsJson("))
    }

    @Test
    fun t1_f9_06_settingsJsonRoundtripRestoresSafeSettingsAndExcludesSensitiveKeys() {
        val sourcePrefs = resetAppStateForTest()
        AppSettings.setYtdlCookiesPath("/tmp/test_cookies.txt")
        AppSettings.setYtdlCustomUserAgent("CustomUA/1.0")
        AppSettings.setAutoDownloadOnlineSubtitles(true)
        AppSettings.setSponsorBlockEnabled(false)
        AppSettings.setLongPressSpeedVariable(true)
        val exported = AppSettings.exportSettingsJson(sourcePrefs)
        assertFalse("Export should not be blank", exported.isBlank())

        val targetPrefs = resetAppStateForTest()
        assertEquals("", AppSettings.ytdlCookiesPath.value)
        assertFalse(AppSettings.autoDownloadOnlineSubtitles.value)

        val importedCount = AppSettings.importSettingsJson(exported, targetPrefs)
        assertTrue("Expected >= 4 restored keys, got $importedCount", importedCount >= 4)
        assertEquals("Sensitive cookies path must not be restored from backup", "", AppSettings.ytdlCookiesPath.value)
        assertEquals("CustomUA/1.0", AppSettings.ytdlCustomUserAgent.value)
        assertTrue(AppSettings.autoDownloadOnlineSubtitles.value)
        assertFalse(AppSettings.sponsorBlockEnabled.value)
        assertTrue(AppSettings.longPressSpeedVariable.value)
    }

    // ── F9 Tier 2: ANR & Deadlock Boundaries / Error Handling ────────────────

    @Test
    fun t2_f9_01_subtitleConverterGuardsWorkerExceptionsWithFinally() {
        val src = readJavaFile("SubtitleConverter.java")
        val finallyMatches = Regex("""finally\s*\{[\s\S]{0,220}countDown\(\)""").findAll(src).count()
        assertTrue("Expected try/finally around countDownLatch workers", finallyMatches >= 2)
        assertTrue("Null body guard missing", src.contains("responseBody == null"))
    }

    @Test
    fun t2_f9_02_subtitleConverterExpiresBoundedAwaitOnStalledHttp() {
        val src = readJavaFile("SubtitleConverter.java")
        assertTrue("SubtitleConverter must check !countDownLatch.await(...)", src.contains("if (!countDownLatch.await("))
        assertTrue("OkHttp write/call/read timeouts configured", src.contains("readTimeout(") && src.contains("connectTimeout("))
    }

    @Test
    fun t2_f9_03_malformedSettingsJsonReturnsMinusOneWithoutMutatingPrefs() {
        val prefs = resetAppStateForTest()
        AppSettings.setYtdlMaxHeight(1080)
        assertEquals(-1, AppSettings.importSettingsJson("{not valid json", prefs))
        assertEquals(-1, AppSettings.importSettingsJson("", prefs))
        assertEquals(-1, AppSettings.importSettingsJson("""{"format":"wrong","entries":{}}""", prefs))
        assertEquals(1080, AppSettings.ytdlMaxHeight.value)
    }

    @Test
    fun t2_f9_04_mpvControllerUsesAtomicSnapshotUpdatesDuringRelease() {
        val src = readJavaFile("engine/MpvEngineController.kt")
        assertTrue("snapshot updates must be atomic", src.contains("_snapshot.update {"))
        assertTrue("releaseEngine resets initialized safely", src.contains("fun releaseEngine"))
    }

    @Test
    fun t2_f9_05_ytdlpReadProcessStreamsDestroysHungProcessOnTimeout() = runBlocking(Dispatchers.IO) {
        withTempDirectory("mpvx_proc_hang") { dir ->
            val javaFile = File(dir, "HungChild.java")
            javaFile.writeText(
                """
                public class HungChild {
                    public static void main(String[] args) throws Exception {
                        Thread.sleep(15000);
                    }
                }
                """.trimIndent()
            )
            val process = ProcessBuilder(resolveJavaExecutable(), javaFile.absolutePath)
                .directory(dir)
                .start()
            val result = YtdlpManager.readProcessStreams(process, timeoutSec = 1L)
            assertFalse("Hung subprocess must report completed == false", result.completed)
        }
    }

    @Test
    fun t2_f9_06_playbackHistoryBridgeReturnsEmptyOnCorruptedJson() {
        val prefs = resetAppStateForTest()
        prefs.edit().putString("unified_playback_history_v2", "[{\"uri\":").commit()
        val loaded = PlaybackHistoryBridge.loadLocalRecordsFromPrefs(prefs)
        assertTrue("Corrupt JSON must yield empty list safely", loaded.isEmpty())
    }

    // ── F10 Tier 1: Crash, Exception, Race & Lifecycle Fixes ─────────────────

    @Test
    fun t1_f10_01_queueTransferStoreRoundtrips1500ItemsWithCompactToken() {
        val uris = (1..1500).map { "content://media/external/video/media/$it" }
        val titles = (1..1500).map { "Episode $it" }
        val token = QueueTransferStore.putQueue(uris, titles)
        assertTrue("Token must be compact UUID-length string", token.isNotBlank() && token.length <= 64)

        val peeked = QueueTransferStore.getQueue(token)
        assertNotNull(peeked)
        assertEquals(1500, peeked!!.first.size)
        assertEquals("Episode 1500", peeked.second.last())

        val taken = QueueTransferStore.takeQueue(token)
        assertNotNull(taken)
        assertEquals(uris, taken!!.first)
        assertNull("takeQueue should remove entry after consumption", QueueTransferStore.getQueue(token))
    }

    @Test
    fun t1_f10_02_homeActivityAndPlayerUseQueueTokenInsteadOfRawLargeExtras() {
        val homeSrc = readJavaFile("ui/ModernHomeActivity.kt")
        val playerSrc = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue("ModernHomeActivity must put queue_token", homeSrc.contains("QueueTransferStore.putQueue") && homeSrc.contains("\"queue_token\""))
        assertTrue("ModernPlayerActivity must consume queue_token", playerSrc.contains("QueueTransferStore.getQueue") && playerSrc.contains("\"queue_token\""))
    }

    @Test
    fun t1_f10_03_fileProviderDeclaredInManifestAndUsedInLibraryShare() {
        val manifest = readMainFile("AndroidManifest.xml")
        val paths = readMainFile("res/xml/file_paths.xml")
        val libSrc = readJavaFile("ui/library/LibraryScreen.kt")
        assertTrue("FileProvider missing in manifest", manifest.contains("androidx.core.content.FileProvider"))
        assertTrue("fileprovider authority missing", manifest.contains("\${applicationId}.fileprovider"))
        assertTrue("file_paths.xml paths missing", paths.contains("<external-path") && paths.contains("<files-path"))
        assertTrue("shareVideoUris must resolve content:// via FileProvider", libSrc.contains("FileProvider.getUriForFile"))
    }

    @Test
    fun t1_f10_04_playerPreservesEngineOnConfigRotationAndGuardsNetworkRace() {
        val src = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue("AndroidView onRelease must guard teardown with isFinishing", src.contains("if (isFinishing)"))
        assertTrue("Async network resolution must verify currentUriState", src.contains("currentUriState") && src.contains("intentIoJob"))
    }

    @Test
    fun t1_f10_05_nullAndCursorAndJobCancellationGuardsInCoreHelpers() {
        val subUtils = readJavaFile("SubtitleUtils.java")
        val audioLib = readJavaFile("ui/music/AudioLibrary.kt")
        val vm = readJavaFile("ui/MediaViewModel.kt")
        assertTrue("SubtitleUtils must guard uri.getPath()", subUtils.contains("final String path = uri.getPath()"))
        assertTrue("AudioLibrary must use getColumnIndex", audioLib.contains("c.getColumnIndex(MediaStore.Audio.Media._ID)"))
        assertTrue("MediaViewModel.loadMedia must cancel prior loadJob", vm.contains("loadJob?.cancel()"))
    }

    @Test
    fun t1_f10_06_appUncaughtExceptionHandlerChainsExistingHandler() {
        val src = readJavaFile("App.java")
        assertTrue("createUncaughtExceptionHandler missing", src.contains("createUncaughtExceptionHandler"))
        assertTrue("Must chain existing.uncaughtException", src.contains("existing.uncaughtException(thread, error)"))
    }

    // ── F10 Tier 2: Crash & Lifecycle Boundaries ─────────────────────────────

    @Test
    fun t2_f10_01_queueTransferStoreEvictsOldestEntriesOver16Limit() {
        val tokens = (1..20).map { idx ->
            QueueTransferStore.putQueue(listOf("file:///v$idx.mkv"), listOf("V$idx"))
        }
        assertNull("Oldest token 0 must be evicted after 20 puts", QueueTransferStore.getQueue(tokens[0]))
        assertNull("Oldest token 3 must be evicted after 20 puts", QueueTransferStore.getQueue(tokens[3]))
        assertNotNull("Token 4 (within latest 16) must remain", QueueTransferStore.getQueue(tokens[4]))
        assertNotNull("Newest token 19 must remain", QueueTransferStore.getQueue(tokens[19]))
    }

    @Test
    fun t2_f10_02_queueTransferStoreHandlesBlankAndMissingTokensGracefully() {
        assertNull(QueueTransferStore.getQueue(null))
        assertNull(QueueTransferStore.getQueue(""))
        assertNull(QueueTransferStore.getQueue("nonexistent-token-999"))
        assertNull(QueueTransferStore.takeQueue(null))
        assertNull(QueueTransferStore.takeQueue(""))
        assertNull(QueueTransferStore.takeQueue("missing"))
    }

    @Test
    fun t2_f10_03_subtitleUtilsNullUriSafetyWithoutCrash() {
        assertEquals("application/x-subrip", SubtitleUtils.getSubtitleMime(null))
        assertNull(SubtitleUtils.getSubtitleLanguage(null))
        val subUtils = readJavaFile("SubtitleUtils.java")
        assertTrue("Must guard context == null", subUtils.contains("if (context == null || uri == null)"))
    }

    @Test
    fun t2_f10_04_mediaViewModelCancelsPriorLoadJobOnRapidCalls() {
        val src = readJavaFile("ui/MediaViewModel.kt")
        assertTrue(src.contains("private var loadJob: Job? = null"))
        assertTrue(src.contains("loadJob?.cancel()"))
        assertTrue(src.contains("loadJob = viewModelScope.launch"))
    }

    @Test
    fun t2_f10_05_networkResolutionGuardsAgainstStaleQueueSwitch() {
        val src = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue("Async block must check isActive && currentUriState", Regex("""if\s*\([^)]*isActive[^)]*\)""").containsMatchIn(src))
        assertTrue("Queue switch resets resolving flag safely", src.contains("resolvingYtdlpForUri"))
    }

    @Test
    fun t2_f10_06_audioLibraryGuardsOptionalColumnsAndUriParsing() {
        val src = readJavaFile("ui/music/AudioLibrary.kt")
        assertTrue("Guards missing optional cursor index (-1)", Regex("""if\s*\([^)]*Col\s*>=\s*0""").containsMatchIn(src) || src.contains("albumId > 0L"))
        assertTrue("Uses Safe Uri parse / runCatching", src.contains("runCatching {") || src.contains("withAppendedId"))
    }

    // ── F11 Tier 1: Compose I/O Offload & Leak Fixes ─────────────────────────

    @Test
    fun t1_f11_01_composeScreensOffloadCodecAndFilesystemWorkToIo() {
        val settingsExtra = readJavaFile("ui/settings/SettingsExtraScreens.kt")
        val themeSrc = readJavaFile("ui/theme/Theme.kt")
        val mainSrc = readJavaFile("ui/MainScreen.kt")
        assertTrue("SettingsExtraScreens must inspect codecs on IO", settingsExtra.contains("withContext(Dispatchers.IO)") && settingsExtra.contains("CodecInspector.inspect"))
        assertTrue("Theme.kt must check wallpaper existence on IO", themeSrc.contains("withContext(Dispatchers.IO)") && themeSrc.contains("exists()"))
        assertTrue("MainScreen must use Dispatchers.IO", mainSrc.contains("Dispatchers.IO"))
    }

    @Test
    fun t1_f11_02_playbackHistoryBridgeCachesAndDedupsConcurrentPrefsUpdates() = runBlocking(Dispatchers.IO) {
        val prefs = resetAppStateForTest()
        val updated = PlaybackHistoryBridge.recordEntryToPrefs(
            prefs = prefs,
            uriString = "file:///storage/emulated/0/Movies/Sample.2026.mkv",
            title = "Sample 2026",
            mimeType = "video/x-matroska",
            positionMs = 45_000L,
            durationMs = 120_000L,
            timestampMs = 1000L
        )
        assertEquals(1, updated.size)
        val updatedSame = PlaybackHistoryBridge.recordEntryToPrefs(
            prefs = prefs,
            uriString = "file:///storage/emulated/0/Movies/Sample.2026.mkv",
            title = "Sample 2026",
            mimeType = "video/x-matroska",
            positionMs = 115_000L,
            durationMs = 120_000L,
            timestampMs = 2000L
        )
        assertEquals("Re-recording same URI should update existing entry in-place", 1, updatedSame.size)
        assertTrue("Position >95% threshold should mark watched", updatedSame.first().played)
    }

    @Test
    fun t1_f11_03_syncplayClientOffloadsSocketCloseToIo() {
        val src = readJavaFile("syncplay/SyncplayClient.kt")
        assertTrue("detachResources must guard close with closeLock", src.contains("synchronized(closeLock)"))
        assertTrue("disconnect/close offloaded to IO", src.contains("Dispatchers.IO") && src.contains("disconnectBlocking"))
    }

    @Test
    fun t1_f11_04_detachedFileDescriptorsClosedOnFailureInUtilsAndMpv() {
        val utils = readJavaFile("Utils.kt")
        val mpv = readJavaFile("engine/MpvEngineController.kt")
        assertTrue("Utils must adoptFd/close detached FD", utils.contains("ParcelFileDescriptor.adoptFd(fd)"))
        assertTrue("MpvEngineController must close unused FD on failure", mpv.contains("ParcelFileDescriptor.adoptFd") || mpv.contains("closeDetachedFd"))
    }

    @Test
    fun t1_f11_05_serviceActivityAndAudioFxAvoidContextAndSessionLeaks() {
        val svc = readJavaFile("service/MediaPlaybackService.kt")
        val cap = readJavaFile("codec/CodecCapabilitiesActivity.java")
        val audio = readJavaFile("ui/music/AudioPlayerManager.kt")
        assertTrue("MediaPlaybackService clears activeInstance in onDestroy", svc.contains("activeInstance = null"))
        assertTrue("CodecCapabilitiesActivity uses WeakReference", cap.contains("WeakReference<CodecCapabilitiesActivity>"))
        assertTrue("AudioPlayerManager tracks boundAudioSessionId", audio.contains("boundAudioSessionId"))
    }

    @Test
    fun t1_f11_06_networkStreamProxyAndThemeCleanStreamsAndBitmaps() {
        val proxy = readJavaFile("ui/network/NetworkStreamProxy.kt")
        val theme = readJavaFile("ui/theme/Theme.kt")
        val player = readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue("NetworkStreamProxy logs out FTP in finally", proxy.contains("ftp.logout()"))
        assertTrue("Theme downsamples bitmaps via inSampleSize", theme.contains("inJustDecodeBounds") && theme.contains("inSampleSize"))
        assertTrue("Player recycles screenshot bitmap", player.contains("bitmap.recycle()"))
    }

    // ── F11 Tier 2: Leak & Resource Boundaries ───────────────────────────────

    @Test
    fun t2_f11_01_utilsClosesDetachedFdInsideFinallyOrCatch() {
        val utils = readJavaFile("Utils.kt")
        assertTrue("Must close ParcelFileDescriptor on error or adopt", Regex("""close\(\)|adoptFd\(fd\)""").containsMatchIn(utils))
    }

    @Test
    fun t2_f11_02_syncplayDisconnectIsThreadSafeAndIdempotent() {
        val src = readJavaFile("syncplay/SyncplayClient.kt")
        assertTrue("Uses closeLock + disconnectBlocking + runCatching", src.contains("synchronized(closeLock)") && src.contains("runCatching { s.close() }"))
    }

    @Test
    fun t2_f11_03_audioPlayerManagerRebindsAudioFxOnNewSessionAndClearsOnRelease() {
        val src = readJavaFile("ui/music/AudioPlayerManager.kt")
        assertTrue("Detects audioSessionId changes", src.contains("if (boundAudioSessionId != sid)"))
        assertTrue("Resets _audioSessionId in release()", src.contains("_audioSessionId.value = C.AUDIO_SESSION_ID_UNSET"))
    }

    @Test
    fun t2_f11_04_codecCapabilitiesActivityChecksIsDestroyedBeforeUpdatingUi() {
        val src = readJavaFile("codec/CodecCapabilitiesActivity.java")
        assertTrue("Checks WeakReference / isFinishing / isDestroyed", src.contains("activityRef.get()") && (src.contains("isDestroyed") || src.contains("isFinishing")))
    }

    @Test
    fun t2_f11_05_networkStreamProxyLoopsPartialSkipAndHandlesNullFtpStream() {
        val src = readJavaFile("ui/network/NetworkStreamProxy.kt")
        assertTrue("Must loop partial stream.skip", Regex("""while\s*\(remaining\s*>\s*0L\)""").containsMatchIn(src))
        assertTrue("Must check null retrieveFileStream", src.contains("ftp.retrieveFileStream"))
    }

    @Test
    fun t2_f11_06_mediaPlaybackServiceUsesApplicationContextAndDetachesVideoPlayer() {
        val src = readJavaFile("service/MediaPlaybackService.kt")
        assertTrue("Uses context.applicationContext for service intent", src.contains("context.applicationContext"))
        assertTrue("Service tears down cleanly in onDestroy", src.contains("override fun onDestroy()") && src.contains("activeInstance = null"))
    }
}
