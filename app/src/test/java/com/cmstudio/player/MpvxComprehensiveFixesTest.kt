package com.cmstudio.player

import com.cmstudio.player.lyrics.LrcParser
import com.cmstudio.player.lyrics.LyricsSourceType
import com.cmstudio.player.player.AutoCropAnalyzer
import com.cmstudio.player.player.AutoCropEdges
import com.cmstudio.player.player.IntroOutroManager
import com.cmstudio.player.security.MpvxEncryptedBackupCrypto
import com.cmstudio.player.subtitle.OnlineSubtitleClient
import com.cmstudio.player.syncplay.SyncplayProtocol
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.player.CustomPlayerButtonCatalog
import com.cmstudio.player.ui.settings.NetscapeCookiesFormatter
import com.cmstudio.player.ui.theme.GestureLevelKind
import com.cmstudio.player.ui.theme.resolveGestureLevelPalette
import com.cmstudio.player.verification.VerificationTestSupport
import com.cmstudio.player.ytdlp.YtdlpManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests covering Play Console vitals, security hardening, language expansion,
 * and parser/policy fixes applied across Phases 0–5.
 */
class MpvxComprehensiveFixesTest {

    @Test
    fun languageExpansion_coversGlobalAndIndianLanguagesWithCorrectIsoNormalization() {
        assertTrue("Expected 60+ subtitle search languages, got ${OnlineSubtitleClient.SUPPORTED_LANGUAGES.size}", OnlineSubtitleClient.SUPPORTED_LANGUAGES.size >= 60)
        assertTrue("Expected 50+ translation target languages, got ${OnlineSubtitleClient.TRANSLATION_LANGUAGES.size}", OnlineSubtitleClient.TRANSLATION_LANGUAGES.size >= 50)

        val searchCodes = OnlineSubtitleClient.SUPPORTED_LANGUAGES.map { it.first }.toSet()
        assertTrue("Polish must be in subtitle search languages", "pl" in searchCodes)
        assertTrue("Bengali must be in subtitle search languages", "bn" in searchCodes)
        assertTrue("Marathi must be in subtitle search languages", "mr" in searchCodes)
        assertTrue("Gujarati must be in subtitle search languages", "gu" in searchCodes)
        assertTrue("Punjabi must be in subtitle search languages", "pa" in searchCodes)
        assertTrue("Persian must be in subtitle search languages", "fa" in searchCodes)
        assertTrue("Ukrainian must be in subtitle search languages", "uk" in searchCodes)
        assertTrue("Vietnamese must be in subtitle search languages", "vi" in searchCodes)

        val translateCodes = OnlineSubtitleClient.TRANSLATION_LANGUAGES.map { it.first }.toSet()
        assertTrue("zh-CN must be in translation languages", "zh-CN" in translateCodes)
        assertTrue("zh-TW must be in translation languages", "zh-TW" in translateCodes)
        assertTrue("Italian must be in translation languages", "it" in translateCodes)
        assertTrue("Polish must be in translation languages", "pl" in translateCodes)

        assertEquals("pl", OnlineSubtitleClient.normalizeLanguageCode("pol"))
        assertEquals("cs", OnlineSubtitleClient.normalizeLanguageCode("ces"))
        assertEquals("cs", OnlineSubtitleClient.normalizeLanguageCode("cze"))
        assertEquals("nl", OnlineSubtitleClient.normalizeLanguageCode("nld"))
        assertEquals("fa", OnlineSubtitleClient.normalizeLanguageCode("fas"))
        assertEquals("sv", OnlineSubtitleClient.normalizeLanguageCode("swe"))
        assertEquals("sk", OnlineSubtitleClient.normalizeLanguageCode("slk"))
        assertEquals("he", OnlineSubtitleClient.normalizeLanguageCode("heb"))
        assertEquals("id", OnlineSubtitleClient.normalizeLanguageCode("in"))
        assertEquals("ro", OnlineSubtitleClient.normalizeLanguageCode("ron"))
    }

    @Test
    fun customPlayerButtons_blocksCommandPrefixBypassesAndAllowsSafePlaybackCommands() {
        assertNull(CustomPlayerButtonCatalog.parseCommandArgs("no-osd run /system/bin/sh"))
        assertNull(CustomPlayerButtonCatalog.parseCommandArgs("async run id"))
        assertNull(CustomPlayerButtonCatalog.parseCommandArgs("raw subprocess ls"))
        assertNull(CustomPlayerButtonCatalog.parseCommandArgs("load-script /tmp/evil.lua"))
        assertNull(CustomPlayerButtonCatalog.parseCommandArgs("set input-ipc-server /tmp/s"))
        assertNull(CustomPlayerButtonCatalog.parseCommandArgs("cycle deband; run id"))

        assertEquals(listOf("cycle", "deband"), CustomPlayerButtonCatalog.parseCommandArgs("cycle deband"))
        assertEquals(listOf("no-osd", "seek", "10"), CustomPlayerButtonCatalog.parseCommandArgs("no-osd seek 10"))
        assertEquals(listOf("show-text", "Hello world"), CustomPlayerButtonCatalog.parseCommandArgs("""show-text "Hello world""""))
    }

    @Test
    fun ytdlpHardening_removesNoCheckCertificatesEscapesBackslashesAndMatchesHostBoundaries() {
        val rawOpts = YtdlpManager.buildMpvRawYtdlOptions(
            userAgent = """Agent\with,comma""",
            allowPlaylist = false
        )
        assertFalse("Must never emit no-check-certificates=", rawOpts.contains("no-check-certificates"))
        assertTrue(rawOpts.contains("""Agent\\with\,comma"""))

        assertFalse("myflix.com must not match x.com token", YtdlpManager.isYtdlCandidateUrl("https://myflix.com/movie/123"))
        assertFalse("Loopback subdomain must not bypass host check", YtdlpManager.isYtdlCandidateUrl("https://127.0.0.1.evil.com/movie/123"))
        assertFalse("Loopback host must never invoke yt-dlp", YtdlpManager.isYtdlCandidateUrl("https://127.0.0.1:8080/watch?v=1"))
        assertTrue(YtdlpManager.isYtdlCandidateUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun netscapeCookiesFormatter_stripsCrlfAndHonorsHttpScheme() {
        val httpTxt = NetscapeCookiesFormatter.buildCookiesTxt(
            "http://example.local/login",
            "sid=abc\r\n.evil.com\tTRUE\t/\tTRUE\t999\tsteal=1; ok=yes"
        )
        assertFalse(httpTxt.contains("\r\n.evil.com"))
        assertTrue(httpTxt.contains(".example.local\tTRUE\t/\tFALSE\t2147483647\tok\tyes"))
    }

    @Test
    fun sponsorBlock_rejectsMalformedUrlsAndNanSegments() {
        assertEquals(
            "https://sponsor.ajay.app/api",
            IntroOutroManager.sanitizeSponsorBlockBaseUrl("https://")
        )
        assertEquals(
            "https://sponsor.ajay.app/api",
            IntroOutroManager.sanitizeSponsorBlockBaseUrl("https://bad host/api")
        )
        val parsed = IntroOutroManager.parseSponsorBlockJson(
            """[{"segment":["NaN",12.0],"category":"sponsor"},{"segment":[5.0,15.0],"category":"intro"}]"""
        )
        assertEquals(1, parsed.size)
        assertEquals(5_000L, parsed[0].startMs)
        assertEquals(15_000L, parsed[0].endMs)
    }

    @Test
    fun autoCrop_acceptsValidLetterboxed16By9Inside4By3() {
        val frame = AutoCropEdges(left = 0f, top = 0.25f, right = 0f, bottom = 0.25f)
        val result = AutoCropAnalyzer.combine(listOf(frame, frame, frame))
        assertNotNull("Valid 16:9 letterbox (25% top + 25% bottom) must not be rejected", result)
    }

    @Test
    fun vaultPin_usesPbkdf2RejectsDecoyCollisionAndLocksOutAfterFailures() {
        VerificationTestSupport.resetAppStateForTest()
        assertTrue(AppSettings.setVaultPin("1234"))
        AppSettings.setDecoyVaultPin("5678")
        assertFalse("Real PIN must not collide with Decoy PIN", AppSettings.setVaultPin("5678"))
        assertTrue(AppSettings.verifyVaultPin("1234"))
        assertTrue(AppSettings.verifyDecoyVaultPin("5678"))

        repeat(5) { AppSettings.recordVaultPinFailure() }
        assertTrue(AppSettings.isVaultLockedOut())
        assertFalse(AppSettings.verifyVaultPin("1234"))
        AppSettings.clearVaultPinFailures()
        assertFalse(AppSettings.isVaultLockedOut())
        assertTrue(AppSettings.verifyVaultPin("1234"))
    }

    @Test
    fun backupRestore_excludesSensitiveKeysAndRejectsTypeMismatch() {
        val prefs = VerificationTestSupport.resetAppStateForTest()
        prefs.edit()
            .putString("pref_torr_server_auth", "Basic secret123")
            .putString("pref_subtitle_ai_endpoint", "https://evil.example/v1")
            .putBoolean("pref_enable_lua_scripts", true)
            .commit()
        val exported = AppSettings.exportSettingsJson(prefs)
        assertFalse(exported.contains("secret123"))
        assertFalse(exported.contains("evil.example"))
        assertFalse(exported.contains("pref_enable_lua_scripts"))

        val target = VerificationTestSupport.resetAppStateForTest()
        target.edit().putInt("pref_ytdl_max_height", 1080).commit()
        val crafted = """{"format":"mpvx-settings-v1","version":1,"entries":{"pref_ytdl_max_height":{"t":"str","v":"oops"}}}"""
        val restored = AppSettings.importSettingsJson(crafted, target)
        assertEquals(0, restored)
        assertEquals(1080, target.getInt("pref_ytdl_max_height", 0))
    }

    @Test
    fun settingsScreen_listsAll19FullAppLocalesIncludingPolish() {
        val src = VerificationTestSupport.readJavaFile("ui/settings/SettingsScreen.kt")
        assertTrue("App Language must include Polish", src.contains("\"pl\" to \"Polski\""))
        assertTrue("App Language must include Ukrainian", src.contains("\"uk\" to \"Українська\""))
        assertTrue("App Language must include Traditional Chinese", src.contains("\"zh-TW\" to \"繁體中文\""))
        assertTrue("App Language must include Brazilian Portuguese", src.contains("\"pt-BR\" to \"Português (Brasil)\""))
        assertTrue("App Language must use BCP-47 id", src.contains("\"id\" to \"Bahasa Indonesia\""))
        assertTrue("SettingsScreen must include SearchableLanguagePickerDialog", src.contains("SearchableLanguagePickerDialog"))
    }

    @Test
    fun gestureLevelPalette_transitionsColorfullyAcrossEveryLevelBand() {
        val bLow = resolveGestureLevelPalette(GestureLevelKind.BRIGHTNESS, 0.15f)
        val bMid = resolveGestureLevelPalette(GestureLevelKind.BRIGHTNESS, 0.51f)
        val bHigh = resolveGestureLevelPalette(GestureLevelKind.BRIGHTNESS, 0.78f)
        val bMax = resolveGestureLevelPalette(GestureLevelKind.BRIGHTNESS, 0.96f)
        val bBoost = resolveGestureLevelPalette(GestureLevelKind.BRIGHTNESS, 1.0f, 0.3f)
        assertTrue(setOf(bLow.topArgb, bMid.topArgb, bHigh.topArgb, bMax.topArgb, bBoost.topArgb).size == 5)

        val vMute = resolveGestureLevelPalette(GestureLevelKind.VOLUME, 0f)
        val vLow = resolveGestureLevelPalette(GestureLevelKind.VOLUME, 0.2f)
        val vMid = resolveGestureLevelPalette(GestureLevelKind.VOLUME, 0.55f)
        val vHigh = resolveGestureLevelPalette(GestureLevelKind.VOLUME, 0.9f)
        val vBoost = resolveGestureLevelPalette(GestureLevelKind.VOLUME, 1.0f, 0.4f)
        assertTrue(setOf(vMute.topArgb, vLow.topArgb, vMid.topArgb, vHigh.topArgb, vBoost.topArgb).size == 5)
    }

    @Test
    fun lrcParser_supportsMultiTimestampsAnd100PlusMinuteTracks() {
        val parsed = LrcParser.parse("[01:02.50][105:00.25]Repeated Chorus", LyricsSourceType.LOCAL)
        assertTrue(parsed.isSynced)
        assertEquals(2, parsed.synced.size)
        assertEquals(62_500L, parsed.synced[0].timeMs)
        assertEquals(6_300_250L, parsed.synced[1].timeMs)
        assertEquals("Repeated Chorus", parsed.synced[0].text)
        assertEquals("Repeated Chorus", parsed.synced[1].text)
    }

    @Test
    fun syncplayProtocol_filtersNanAndNegativePositions() {
        val parsed = SyncplayProtocol.parseMessage(
            """{"State":{"ping":{"clientRtt":"NaN","serverRtt":0.12},"playstate":{"paused":false,"position":-5.0}}}"""
        )
        assertNotNull(parsed)
        assertNull(parsed?.ping?.clientRtt)
        assertEquals(0.12, parsed?.ping?.serverRtt ?: 0.0, 0.0001)
        assertNull(parsed?.playstate?.position)
    }

    @Test(expected = IllegalArgumentException::class)
    fun encryptedBackup_rejectsShortPassphrases() {
        MpvxEncryptedBackupCrypto.encryptBackupJson("""{"a":1}""", "short7!")
    }

    @Test
    fun perVideoAudioTrackOverride_persistsIndexAndLabelAcrossReopen() {
        VerificationTestSupport.resetAppStateForTest()
        val key = "content://media/external/video/media/42"
        assertNull(AppSettings.getVideoAudioTrackOverride(key))
        AppSettings.setVideoAudioTrackOverride(key, 2, "Hindi • E-AC-3 5.1")
        val restored = AppSettings.getVideoAudioTrackOverride(key)
        assertNotNull(restored)
        assertEquals(2, restored?.first)
        assertEquals("Hindi • E-AC-3 5.1", restored?.second)
    }

    @Test
    fun deepLinkHelpers_extractEmbeddedUrlsAndBlockPrivateAppFiles() {
        assertEquals(
            "https://example.com/movie.mp4",
            com.cmstudio.player.ui.extractSharedDeepLinkToken("Watch this! https://example.com/movie.mp4).")
        )
        assertEquals(
            "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567",
            com.cmstudio.player.ui.extractSharedDeepLinkToken("Link: magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567")
        )
        assertEquals(
            "mpvx://syncplay?host=syncplay.pl&port=8999&room=party",
            com.cmstudio.player.ui.extractSharedDeepLinkToken("Join mpvx://syncplay?host=syncplay.pl&port=8999&room=party")
        )
        assertNull(com.cmstudio.player.ui.extractSharedDeepLinkToken("just plain chat text"))

        assertTrue(com.cmstudio.player.ui.isPrivateAppFilePath("file:///data/data/com.cmstudio.player/files/ytdl/cookies.txt", "/data/user/0/com.cmstudio.player"))
        assertTrue(com.cmstudio.player.ui.isPrivateAppFilePath("file:///data/user/10/com.cmstudio.player.debug/shared_prefs/a.xml", "/data/user/0/com.cmstudio.player"))
        assertTrue(com.cmstudio.player.ui.isPrivateAppFilePath("file:///storage/emulated/0/../../../data/data/com.cmstudio.player/files/x", "/data/user/0/com.cmstudio.player"))
        assertFalse(com.cmstudio.player.ui.isPrivateAppFilePath("file:///storage/emulated/0/Movies/demo.mp4", "/data/user/0/com.cmstudio.player"))
        assertFalse(com.cmstudio.player.ui.isPrivateAppFilePath("content://media/external/video/media/10", "/data/user/0/com.cmstudio.player"))
    }

    @Test
    fun tvShowGroupingHelper_parsesSeriesPatternsAndExcludesPlainMovies() {
        val m1 = com.cmstudio.player.library.TvShowGroupingHelper.parseEpisodeInfo("Game.of.Thrones.S01E02.1080p.WEB.mkv")
        assertNotNull(m1)
        assertEquals("Game Of Thrones", m1?.showTitle)
        assertEquals("game of thrones", m1?.showKey)
        assertEquals(1, m1?.season)
        assertEquals(2, m1?.episode)

        val m2 = com.cmstudio.player.library.TvShowGroupingHelper.parseEpisodeInfo("Attack on Titan - 2x05 [BD].mp4")
        assertNotNull(m2)
        assertEquals("attack on titan", m2?.showKey)
        assertEquals(2, m2?.season)
        assertEquals(5, m2?.episode)

        val m3 = com.cmstudio.player.library.TvShowGroupingHelper.parseEpisodeInfo("Breaking Bad Season 3 Episode 07.mkv")
        assertNotNull(m3)
        assertEquals("breaking bad", m3?.showKey)
        assertEquals(3, m3?.season)
        assertEquals(7, m3?.episode)

        assertNull(com.cmstudio.player.library.TvShowGroupingHelper.parseEpisodeInfo("Interstellar.2014.4K.HDR.mkv"))

        val aboutSrc = VerificationTestSupport.readJavaFile("ui/settings/SettingsExtraScreens.kt")
        val diagSrc = VerificationTestSupport.readJavaFile("diagnostics/PlaybackDiagnosticsLog.kt")
        assertTrue(aboutSrc.contains("App Stability & Diagnostics"))
        assertTrue(aboutSrc.contains("collectAppStabilitySnapshot"))
        assertTrue(aboutSrc.contains("exportDumpFile"))
        assertTrue(diagSrc.contains("getHistoricalProcessExitReasons"))
    }

    @Test
    fun diagnosticsRedactionAndTorrentDefaults_protectSecretsAndSkipForcedSetup() {
        val redacted = com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog.redactSensitiveInfo(
            "api=sk-1234567890abcdefghijklmnop g=AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz12345678 " +
                "auth=Bearer eyJhbGciOiJIUzI1NiJ9.abcdef123456 contact=dev.owner@example.com " +
                "url=https://tracker.example.org/announce?passkey=mysecretpasskey99 " +
                "{\"subdlApiKey\":\"mySubdlKey\",\"torrServerAuth\":\"user:pass\"}"
        )
        assertFalse(redacted.contains("sk-1234567890"))
        assertFalse(redacted.contains("AIzaSyAbCdEfGhIj"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("dev.owner@example.com"))
        assertFalse(redacted.contains("mysecretpasskey99"))
        assertFalse(redacted.contains("mySubdlKey"))
        assertFalse(redacted.contains("user:pass"))

        val dumpSrc = VerificationTestSupport.readJavaFile("ui/settings/DumpLogsScreen.kt")
        assertTrue(dumpSrc.contains("collectAppStabilitySnapshot"))
        assertTrue(dumpSrc.contains("On-Device Stability"))

        val appSettingsSrc = VerificationTestSupport.readJavaFile("ui/AppSettings.kt")
        assertTrue(appSettingsSrc.contains("_torrentSetupCompleted = MutableStateFlow(true)"))
        val hubSrc = VerificationTestSupport.readJavaFile("ui/streams/StreamingEcosystemHub.kt")
        assertTrue(hubSrc.contains("var activeSection by rememberSaveable { mutableStateOf(0) }"))
        assertTrue(hubSrc.contains("Ready by Default"))
    }

    @Test
    fun gestureCapsuleOppositeSideGlowAndEnhancementWiring_verified() {
        val designSrc = VerificationTestSupport.readJavaFile("ui/theme/GlassDesignSystem.kt")
        assertTrue(designSrc.contains("isDragging: Boolean = false"))
        assertTrue(designSrc.contains("gestureCapsuleLift"))
        assertTrue(designSrc.contains("gestureCapsuleGlow"))
        assertTrue(designSrc.contains("gestureCapsuleScale"))

        val glassSrc = VerificationTestSupport.readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        // Volume (onRight=true) renders on CenterStart (opposite thumb), Brightness on CenterEnd
        assertTrue(glassSrc.contains("if (volumeOnRight) Alignment.CenterStart else Alignment.CenterEnd"))
        assertTrue(glassSrc.contains("isDragging = isVolumeDragging"))
        assertTrue(glassSrc.contains("isDragging = isBrightnessDragging"))
        assertFalse(glassSrc.contains("text = actionFeedbackText"))

        val gestureSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(gestureSrc.contains("showSpeedLockBanner"))
        assertTrue(gestureSrc.contains("showZoomBanner"))

        val screenSrc = VerificationTestSupport.readJavaFile("ui/player/VideoPlayerScreen.kt")
        assertTrue(screenSrc.contains("ui.showSpeedLockBanner = false"))
        assertTrue(screenSrc.contains("onShaderClick = { ui.showFiltersSheet = true }"))

        val sheetsSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerMediaSheets.kt")
        assertTrue(sheetsSrc.contains("SMART_CLARITY"))
        assertTrue(sheetsSrc.contains("Smart Audio Enhancement"))
    }

    @Test
    fun anrGuards_offloadAudioFxScaleMpvBufferAndPreventMainThreadBlocks() {
        val playerSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(playerSrc.contains("audioFxExecutor"))
        assertTrue(playerSrc.contains("audioFxGeneration"))
        assertTrue(playerSrc.contains("withContext(Dispatchers.IO) { resolveDisplayName(mediaUri) }"))
        assertTrue(playerSrc.contains("if (effects.isEmpty() && !lastExoHadEffects)"))

        val settingsSrc = VerificationTestSupport.readJavaFile("ui/AppSettings.kt")
        assertTrue(settingsSrc.contains("if (isInitialized && ::prefs.isInitialized)"))

        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        assertFalse(mpvSrc.contains(""""demuxer-max-bytes", "256MiB""""))
        assertTrue(mpvSrc.contains("done.await(120L, java.util.concurrent.TimeUnit.MILLISECONDS)"))

        val diagSrc = VerificationTestSupport.readJavaFile("diagnostics/PlaybackDiagnosticsLog.kt")
        assertFalse(diagSrc.contains("""normalizedLevel != "VERBOSE" ||"""))

        val vmSrc = VerificationTestSupport.readJavaFile("ui/MediaViewModel.kt")
        assertTrue(vmSrc.contains("withContext(Dispatchers.IO) {\n                        current.map"))

        val svcSrc = VerificationTestSupport.readJavaFile("service/MediaPlaybackService.kt")
        assertTrue(svcSrc.contains("if (!hasVideoSession) return"))
    }

    @Test
    fun playConsoleAllIssues_oomFgsCoilAndPlaylistGuardsVerified() {
        val audioMgrSrc = VerificationTestSupport.readJavaFile("ui/music/AudioPlayerManager.kt")
        assertTrue(audioMgrSrc.contains("audioFxExecutor"))
        assertTrue(audioMgrSrc.contains("@Volatile\n    private var activeSessionId"))
        assertFalse(audioMgrSrc.contains("exoPlayer?.audioSessionId != sid"))

        val appSrc = VerificationTestSupport.readJavaFile("App.java")
        assertTrue(appSrc.contains("maxSizePercent(0.12)"))
        assertTrue(appSrc.contains("allowRgb565(true)"))
        assertTrue(appSrc.contains("newFixedThreadPool(2"))

        val svcSrc = VerificationTestSupport.readJavaFile("service/MediaPlaybackService.kt")
        assertTrue(svcSrc.contains("if (!ensureActiveForegroundFallback())"))

        val dlSvcSrc = VerificationTestSupport.readJavaFile("download/StreamDownloadService.kt")
        assertFalse(dlSvcSrc.contains("if (StreamDownloadManager.hasPendingDownloads()) {\n                        start(applicationContext)"))

        val playerSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(playerSrc.contains("ambientAuraHandler.removeCallbacksAndMessages(null)"))
        assertTrue(playerSrc.contains("48 * 1024 * 1024"))
        assertTrue(playerSrc.contains("catch (_: OutOfMemoryError)"))

        val settingsSrc = VerificationTestSupport.readJavaFile("ui/AppSettings.kt")
        assertTrue(settingsSrc.contains("mpvx-playlist-persist"))
        assertTrue(settingsSrc.contains("schedulePersistUserPlaylists(updated)"))
        assertTrue(settingsSrc.contains("schedulePersistMusicPlaylists(updated)"))

        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("if (isLowRam || cores <= 4) 2 else 4"))

        val vmSrc = VerificationTestSupport.readJavaFile("ui/MediaViewModel.kt")
        assertTrue(vmSrc.contains("return \"\$whole.\$frac \${units[unitIdx]}\""))
    }

    @Test
    fun preferencesLayout_matchesReferenceVideoEightSectionsAndScreens() {
        val settingsSrc = VerificationTestSupport.readJavaFile("ui/settings/SettingsScreen.kt")
        listOf(
            """text = "Preferences"""",
            """SettingsSectionLabel("Appearance")""",
            """SettingsSectionLabel("Playback")""",
            """SettingsSectionLabel("Gestures & Controls")""",
            """SettingsSectionLabel("Storage")""",
            """SettingsSectionLabel("Network")""",
            """SettingsSectionLabel("AI")""",
            """SettingsSectionLabel("Extra features")""",
            """SettingsSectionLabel("Advanced")""",
            """Liquid glass surfaces""",
            """Secure Folder""",
            """AI Integration""",
            """Media Servers""",
            """Player Layout"""
        ).forEach { expected ->
            assertTrue("Missing expected Preferences item: $expected", settingsSrc.contains(expected))
        }
        assertTrue(settingsSrc.contains("""SettingsSectionLabel("Theme")"""))
        assertTrue(settingsSrc.contains("trailingAction: (@Composable () -> Unit)? = null"))

        val extraSrc = VerificationTestSupport.readJavaFile("ui/settings/SettingsExtraScreens.kt")
        assertTrue(extraSrc.contains("""if (codec.isVideo) "VIDEO" else "AUDIO""""))
        assertTrue(extraSrc.contains("API ${'$'}{Build.VERSION.SDK_INT}"))
        assertTrue(extraSrc.contains("Max Resolution:"))
        assertTrue(extraSrc.contains("Bitrate Range:"))
    }

    @Test
    fun playerLayoutDefaultsAndIconTiles_matchReferenceVideo() {
        val topRight = com.cmstudio.player.ui.player.PlayerControlCatalog.parseSlotCsv(
            com.cmstudio.player.ui.AppSettings.DEFAULT_TOP_RIGHT_HUD
        )
        val bottomRight = com.cmstudio.player.ui.player.PlayerControlCatalog.parseSlotCsv(
            com.cmstudio.player.ui.AppSettings.DEFAULT_BOTTOM_RIGHT_HUD
        )
        val bottomLeft = com.cmstudio.player.ui.player.PlayerControlCatalog.parseSlotCsv(
            com.cmstudio.player.ui.AppSettings.DEFAULT_BOTTOM_LEFT_HUD
        )
        val portrait = com.cmstudio.player.ui.player.PlayerControlCatalog.parseSlotCsv(
            com.cmstudio.player.ui.AppSettings.DEFAULT_PORTRAIT_BOTTOM_HUD
        )
        assertEquals(
            listOf("CURRENT_CHAPTER", "DECODER", "AUDIO_TRACK", "SUBTITLES", "MORE_OPTIONS"),
            topRight
        )
        assertEquals(
            listOf("FRAME_NAVIGATION", "VIDEO_ZOOM", "PICTURE_IN_PICTURE", "ASPECT_RATIO"),
            bottomRight
        )
        assertEquals(
            listOf("BACKGROUND_PLAYBACK", "LOCK_CONTROLS", "SCREEN_ROTATION", "PLAYBACK_SPEED", "REPEAT_MODE", "SHUFFLE", "AB_LOOP"),
            bottomLeft
        )
        assertEquals(
            listOf(
                "SCREEN_ROTATION", "DECODER", "AUDIO_TRACK", "SUBTITLES",
                "BOOKMARKS_CHAPTERS", "PLAYBACK_SPEED", "BACKGROUND_PLAYBACK",
                "REPEAT_MODE", "SHUFFLE", "VIDEO_ZOOM", "FRAME_NAVIGATION",
                "ASPECT_RATIO", "PICTURE_IN_PICTURE", "LOCK_CONTROLS", "MORE_OPTIONS"
            ),
            portrait
        )

        val componentsSrc = VerificationTestSupport.readJavaFile("ui/settings/PlayerSettingsDetailComponents.kt")
        assertTrue(componentsSrc.contains("PlayerControlIconTile("))
        assertTrue(componentsSrc.contains("PlayerControlChapterPillTile("))
        assertTrue(componentsSrc.contains("AbLoopVennIcon("))
        assertTrue(componentsSrc.contains("""1:06 • Chapter 1"""))
        assertTrue(componentsSrc.contains("""SettingsSectionLabel("Landscape Controls")"""))
        assertTrue(componentsSrc.contains("""SettingsSectionLabel("Portrait Controls")"""))
        assertTrue(componentsSrc.contains("""Portrait Bottom Controls"""))
        assertTrue(componentsSrc.contains("Icons.Rounded.Screenshot"))
        assertTrue(componentsSrc.contains("Icons.Rounded.ContentCut"))

        val settingsSrc = VerificationTestSupport.readJavaFile("ui/settings/SettingsScreen.kt")
        assertTrue(settingsSrc.contains("""SettingsSubScreen(title = "Player Layout""""))
    }

    @Test
    fun userReviewBugsAndFeatureRequests_areFixedInSource() {
        // 1. Mute leak prevention before play/loadfile
        val playerSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(playerSrc.contains("private fun isSystemOrBoostMuted("))
        assertTrue(playerSrc.contains("player.volume = if (isSystemOrBoostMuted()) 0f else 1f"))
        assertTrue(playerSrc.contains("initialMuted = initMuted"))
        assertTrue(playerSrc.contains("KEYCODE_VOLUME_UP"))

        // 2. Cumulative double-tap seek target tracking
        val gesturesSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(gesturesSrc.contains("var pendingDoubleTapTargetMs by mutableStateOf<Long?>(null)"))
        assertTrue(gesturesSrc.contains("ui.pendingDoubleTapTargetMs = if (isCenterZone) null else target"))

        // 3. MPV subtitle background box
        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("""MPVLib.setPropertyString("sub-border-style", "background-box")"""))
        assertTrue(mpvSrc.contains("""MPVLib.setPropertyBoolean("mute", initialMuted || clampedInitVol <= 0)"""))

        // 4. ExoPlayer video filter debounce & signature dedupe
        assertTrue(playerSrc.contains("delay(450L)"))
        assertTrue(playerSrc.contains("if (signature == lastExoEffectSignature)"))

        // 5. Folder collage thumbnails (up to 4 URIs)
        val modelSrc = VerificationTestSupport.readJavaFile("ui/model/MediaModels.kt")
        assertTrue(modelSrc.contains("val collageThumbnailUris: List<Uri> = emptyList()"))
        val vmSrc = VerificationTestSupport.readJavaFile("ui/MediaViewModel.kt")
        assertTrue(vmSrc.contains("collageThumbnailUris = collageVideos.map { it.uri }"))

        // 6. Per-video subtitle persistence
        val appSettingsSrc = VerificationTestSupport.readJavaFile("ui/AppSettings.kt")
        assertTrue(appSettingsSrc.contains("KEY_VIDEO_SUBTITLE_MAP_JSON"))
        assertTrue(appSettingsSrc.contains("fun getVideoSubtitleOverride("))
        assertTrue(appSettingsSrc.contains("fun setVideoSubtitleOverride("))
        assertTrue(playerSrc.contains("restoreSavedExternalSubtitleConfigFor("))

        // 7. Local Audio Player tab enabled by default
        assertTrue("MUSIC" in com.cmstudio.player.ui.NavTabRegistry.defaultEnabledIds)

        // 8. Full subtitle controls inside video controller subtitle sheet
        val sheetsSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerMediaSheets.kt")
        assertTrue(sheetsSrc.contains("""Text("Text Color""""))
        assertTrue(sheetsSrc.contains("""Text("Background Box Color""""))
        assertTrue(sheetsSrc.contains("""Text("ASS/SSA Style Mode""""))
        assertTrue(sheetsSrc.contains("""Text("Reset Subtitle Style""""))
    }

    @Test
    fun streamsTabUsesTorrentHubWithDiscoverGridAndSourceSheet() {
        val mainSrc = VerificationTestSupport.readJavaFile("ui/MainScreen.kt")
        assertTrue(mainSrc.contains("MainNavDestination.STREAMS,"))
        assertTrue(mainSrc.contains("NextDiscoverScreen("))
        assertTrue(mainSrc.contains("activeTorrentSheetLink"))
        val hubSrc = VerificationTestSupport.readJavaFile("ui/streams/StreamingEcosystemHub.kt")
        assertTrue(hubSrc.contains("""Search catalog titles..."""))
        assertTrue(hubSrc.contains("""Choose a source"""))
        assertTrue(hubSrc.contains("filteredItems.chunked(2)"))
        assertFalse(hubSrc.contains("Torrentio"))
    }

    @Test
    fun nextplayerStabilityPatterns_areAdoptedSafely() {
        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("IDLE_MPV_CORE_GRACE_MS"))
        assertTrue(mpvSrc.contains("fun muteForTeardown()"))
        assertTrue(mpvSrc.contains("""MPVLib.setOptionString("vd-lavc-dr", "auto")"""))
        assertTrue(mpvSrc.contains("""MPVLib.setOptionString("vd-lavc-queue", "no")"""))
        assertTrue(mpvSrc.contains("""MPVLib.setOptionString("vd-lavc-film-grain", "auto")"""))
        assertTrue(mpvSrc.contains("""MPVLib.setOptionString("hls-bitrate", "no")"""))
        assertTrue(mpvSrc.contains("""MPVLib.setOptionString("http-allow-redirect", "yes")"""))

        val playerSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(playerSrc.contains("MpvEngineController.muteForTeardown()"))

        val proxySrc = VerificationTestSupport.readJavaFile("torrent/MpvxTorrentProxy.kt")
        assertTrue(proxySrc.contains("setPieceDeadline(piece, deadlineMs)"))
        assertTrue(proxySrc.contains("isMetadataProbe"))

        val engineSrc = VerificationTestSupport.readJavaFile("torrent/MpvxTorrentEngine.kt")
        assertTrue(engineSrc.contains("MAX_TORRENT_BYTES = 16L * 1024L * 1024L"))

        val hubSrc = VerificationTestSupport.readJavaFile("ui/streams/StreamingEcosystemHub.kt")
        assertTrue(hubSrc.contains("Instant Torrent Streaming Ready"))
        assertFalse(hubSrc.contains("MediaFusion"))
        assertFalse("Sample entries must not use dead HTTP 403 commondatastorage URLs", hubSrc.contains("commondatastorage.googleapis.com"))
    }

    @Test
    fun folderThumbsDefaultOff_multiSelectFilters_liquidGlassAndSettingsFixes_arePresent() {
        // 1. Folder thumbnails default OFF + top-level switch on main View Mode sheet
        val appSettingsSrc = VerificationTestSupport.readJavaFile("ui/AppSettings.kt")
        assertTrue(appSettingsSrc.contains("private val _showFolderThumbnails = MutableStateFlow(false)"))
        assertTrue(appSettingsSrc.contains("KEY_FOLDER_THUMBS_DEFAULT_V2"))
        assertTrue(appSettingsSrc.contains("commondatastorage.googleapis.com/gtv-videos-bucket/sample"))
        val sortSheetSrc = VerificationTestSupport.readJavaFile("ui/library/SortViewOptionsSheet.kt")
        assertTrue(sortSheetSrc.contains("Show Folder Thumbnails"))
        assertTrue(sortSheetSrc.contains("Multi-select"))

        // 2. Expanded multi-select Media Quality Filters (8K, 4K UHD, 2K/QHD, HDR, HEVC, AV1, etc.)
        val filters = com.cmstudio.player.library.SmartCollectionsAndStats.parseQualityFilters("UHD_8K,UHD_4K,MKV")
        assertTrue(com.cmstudio.player.library.SmartCollectionsAndStats.matchesQualityFilters("4K UHD", "Demo.mkv", filters))
        assertTrue(com.cmstudio.player.library.SmartCollectionsAndStats.matchesQualityFilters("8K", "Nature.4320p.mkv", filters))
        assertFalse(com.cmstudio.player.library.SmartCollectionsAndStats.matchesQualityFilters("4K UHD", "Demo.mp4", filters))
        assertTrue(com.cmstudio.player.library.SmartCollectionsAndStats.matchesQualityFilter("1080p FHD", "Clip.hevc.mp4", com.cmstudio.player.library.MediaQualityFilterType.HEVC))
        assertTrue(com.cmstudio.player.library.SmartCollectionsAndStats.matchesQualityFilter("2K QHD", "Clip.1440p.av1.webm", com.cmstudio.player.library.MediaQualityFilterType.AV1))

        // 3. Showcase catalog JSON has zero dead HTTP 403 commondatastorage links
        val catalogFile = java.io.File("src/main/assets/demo_showcase_catalog.json").takeIf { it.isFile }
            ?: java.io.File("app/src/main/assets/demo_showcase_catalog.json")
        val catalogJson = catalogFile.readText()
        assertFalse(catalogJson.contains("commondatastorage.googleapis.com"))
        assertTrue(catalogJson.contains("archive.org"))

        // 4. Liquid Glass blurRadius wired + Android 12+ RenderEffect safety guard
        val glassSrc = VerificationTestSupport.readJavaFile("ui/theme/GlassDesignSystem.kt")
        assertTrue(glassSrc.contains("AppSettings.glassBlurRadius.collectAsState()"))
        assertTrue(glassSrc.contains("Build.VERSION_CODES.S"))

        // 5. Settings About + Supported Codecs + Player Layout Edit sheet (nic tse 3-star fix)
        val settingsSrc = VerificationTestSupport.readJavaFile("ui/settings/SettingsScreen.kt")
        assertTrue(settingsSrc.contains("""SettingsSectionLabel("About")"""))
        assertTrue(settingsSrc.contains("""CategoryNavigationRow("About","""))
        assertTrue(settingsSrc.contains("""CategoryNavigationRow("Supported Codecs","""))
        assertTrue(settingsSrc.contains("""text = "Edit Player Layout""""))

        // 6. Built-in torrent engine always appends public trackers + DHT bootstrap + disables gzip on byte-range proxy
        val torrentEngineSrc = VerificationTestSupport.readJavaFile("torrent/MpvxTorrentEngine.kt")
        assertTrue(torrentEngineSrc.contains("dht_bootstrap_nodes"))
        assertTrue(torrentEngineSrc.contains("enable_upnp"))
        assertTrue(torrentEngineSrc.contains("it.start(PROXY_SOCKET_TIMEOUT_MS, false)"))
        assertTrue(torrentEngineSrc.contains("PROXY_SOCKET_TIMEOUT_MS = 150_000"))
        val torrentProxySrc = VerificationTestSupport.readJavaFile("torrent/MpvxTorrentProxy.kt")
        assertTrue(torrentProxySrc.contains("override fun useGzipWhenAccepted"))
    }

    @Test
    fun subtitleTranslationCircuitBreaker_mpvHdrGuard_crossEngineTrackMatch_andSheetLayout_areVerified() {
        // 1. Translation circuit-breaker + non-ASCII MyMemory source detection
        val client = com.cmstudio.player.subtitle.OnlineSubtitleClient
        client.resetTranslationProviderCooldowns()
        assertFalse(client.isTranslationProviderCooledDown("gtx", 1000L))
        client.tripTranslationProviderCooldown("gtx", 1000L)
        assertTrue(client.isTranslationProviderCooledDown("gtx", 2000L))
        assertFalse(client.isTranslationProviderCooledDown("gtx", 1000L + 16L * 60L * 1000L))
        client.resetTranslationProviderCooldowns()

        assertTrue(client.isLikelyHtmlOrChallenge("<!DOCTYPE html><html><title>Sorry...</title></html>"))
        assertTrue(client.isLikelyHtmlOrChallenge("<html>Just a moment...</html>"))
        assertFalse(client.isLikelyHtmlOrChallenge("""{"responseStatus":200,"responseData":{"translatedText":"ok"}}"""))

        assertEquals("en", client.detectSourceLangForMyMemory("You handled everything perfectly.", "hi"))
        assertEquals("hi", client.detectSourceLangForMyMemory("आपने सबकुछ बखूबी संभाला।", "en"))
        assertEquals(null, client.detectSourceLangForMyMemory("Hello world", "en"))
        assertEquals(null, client.detectSourceLangForMyMemory("नमस्ते दुनिया", "hi"))

        // 2. MPV HDR-Toys gated to gpu-next, safe tone-mapping on vo=gpu, deprecated aspect fixed, subtitle style re-applied
        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("val allowHdrToys = hdrProfile != HdrToysProfile.OFF && config.useGpuNext && activeVoInUse == \"gpu-next\""))
        assertTrue(mpvSrc.contains("""if (activeVoInUse == "gpu-next") "bt.2446a" else "mobius""""))
        assertFalse(mpvSrc.contains(""""-1"""" + "\n            }\n            MPVLib.setPropertyString(\"video-aspect-override\""))
        assertTrue(mpvSrc.contains("debandCpuFilterActive"))
        assertTrue(mpvSrc.contains("applySubtitleStyleLocked(style, controlsVisibleForSubMargin)"))
        assertTrue(mpvSrc.contains("""MPVLib.command("sub-add", path, "select")"""))

        // 3. ModernPlayerActivity: no global subtitle kill-switch, debounce + hide failed untranslated cue, cross-engine ordinal mapping
        val actSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertFalse(actSrc.contains("AppSettings.setSubtitlesEnabled(false)"))
        assertTrue(actSrc.contains("kotlinx.coroutines.delay(180L)"))
        assertTrue(actSrc.contains("outcome.succeeded && translated.isNotEmpty() && !translated.equals(cueSnapshot, ignoreCase = true)"))
        assertTrue(actSrc.contains("crossEngineToExo && saved.trackIndex >= 1 -> saved.trackIndex - 1"))
        assertTrue(actSrc.contains("onControlsVisibilityChanged = { visible ->"))
        assertTrue(actSrc.contains("appliedSubtitleOverrideForUri = null"))
        assertTrue(actSrc.contains("appliedAudioOverrideForUri = null"))

        // 6. Deferred MPV VO init (fixes 4 red Playback Logs errors), Streams tab enabled by default, torrent infoHash + webSeed safety
        assertTrue(mpvSrc.contains("""MPVLib.setOptionString("vo", "null")"""))
        assertTrue(mpvSrc.contains("""MPVLib.setOptionString("force-window", "no")"""))
        assertTrue(com.cmstudio.player.ui.NavTabRegistry.defaultEnabledIds.contains("STREAMS"))
        val torrentEngineSrc = VerificationTestSupport.readJavaFile("torrent/MpvxTorrentEngine.kt")
        assertTrue(torrentEngineSrc.contains("info.infoHash().toHex().equals(hexHash, ignoreCase = true)"))
        assertTrue(torrentEngineSrc.contains("handle.addUrlSeed(wsUrl)"))
        assertTrue(torrentEngineSrc.contains("resp.body.contentLength() > MAX_TORRENT_BYTES"))
        // Verify pure-Kotlin bencode endpoint extraction
        val sampleBencode = "d8:announce21:http://t1.example/ann13:announce-listll21:http://t2.example/annee8:url-listl25:https://cdn.example/f.mp4ee".toByteArray(Charsets.UTF_8)
        val (parsedTrackers, parsedSeeds) = com.cmstudio.player.torrent.MpvxTorrentEngine.extractTorrentEndpoints(sampleBencode)
        assertTrue(parsedTrackers.contains("http://t1.example/ann"))
        assertTrue(parsedTrackers.contains("http://t2.example/ann"))
        assertTrue(parsedSeeds.contains("https://cdn.example/f.mp4"))

        // 4. Subtitle sheet header stacked into 2 balanced rows + equal-width Tracks/Style/Sync tabs + clean overlay without word bubbles on translated subs
        val sheetSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerMediaSheets.kt")
        assertTrue(sheetSrc.contains("if (isLandscapeSheet) 4.dp else 16.dp"))
        assertTrue(sheetSrc.contains("modifier = Modifier.weight(1f)"))
        val overlaySrc = VerificationTestSupport.readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(overlaySrc.contains("translatedSubtitleText.isBlank() && !ui.isAnySheetOpen && !ui.controlsVisible"))
        assertTrue(overlaySrc.contains("effectiveSubBottomPadDp"))

        // 5. Fast archive.org showcase posters for Sintel & Big Buck Bunny
        val catalogFile = java.io.File("src/main/assets/demo_showcase_catalog.json").takeIf { it.isFile }
            ?: java.io.File("app/src/main/assets/demo_showcase_catalog.json")
        val catalogJson = catalogFile.readText()
        assertFalse(catalogJson.contains("durian.blender.org"))
        assertFalse(catalogJson.contains("peach.blender.org"))
        assertFalse(catalogJson.contains("orange.blender.org"))
    }

    @Test
    fun backgroundTeardownSeekbarRedesignAndMultiTrackAudioFixesWork() {
        // 1. Task-removed policy: video always stops on Recents swipe-away; music stops unless bg enabled
        assertTrue(com.cmstudio.player.service.MediaPlaybackService.shouldStopPlaybackOnTaskRemoved(isVideoSession = true, backgroundPlaybackEnabled = false))
        assertTrue(com.cmstudio.player.service.MediaPlaybackService.shouldStopPlaybackOnTaskRemoved(isVideoSession = true, backgroundPlaybackEnabled = true))
        assertTrue(com.cmstudio.player.service.MediaPlaybackService.shouldStopPlaybackOnTaskRemoved(isVideoSession = false, backgroundPlaybackEnabled = false))
        assertFalse(com.cmstudio.player.service.MediaPlaybackService.shouldStopPlaybackOnTaskRemoved(isVideoSession = false, backgroundPlaybackEnabled = true))

        val svcSrc = VerificationTestSupport.readJavaFile("service/MediaPlaybackService.kt")
        assertTrue(svcSrc.contains("MpvEngineController.muteForTeardown()"))
        assertTrue(svcSrc.contains("MpvxTorrentEngine.stopActiveStream()"))
        assertTrue(svcSrc.contains("setContentIntent(contentIntent)"))

        // 2. MPV language mapping + cross-engine audio track matching (no aid=1 -> Exo track #2 jump)
        assertEquals("hi,hin", com.cmstudio.player.engine.MpvBackendOptions.mapPreferredLanguageToMpvCodes("hi"))
        assertEquals("en,eng", com.cmstudio.player.engine.MpvBackendOptions.mapPreferredLanguageToMpvCodes("English"))
        assertEquals("", com.cmstudio.player.engine.MpvBackendOptions.mapPreferredLanguageToMpvCodes("Auto"))

        val exoLabels = listOf("Hindi (EAC3 • 5.1)", "English (AAC • Stereo)")
        val exoIndices = listOf(0, 0) // separate TrackGroups often both report trackIndex=0
        val mpvToExoFirst = com.cmstudio.player.engine.MpvBackendOptions.resolveCrossEngineAudioListIndex(
            savedTrackIndex = 1,
            savedOrdinal = -1,
            savedLabel = "Hindi • HI • EAC3 • 5.1",
            targetLabels = exoLabels,
            targetTrackIndices = exoIndices,
            targetIsMpv = false
        )
        assertEquals(0, mpvToExoFirst)

        val mpvLabels = listOf("Hindi • HI • EAC3 • 5.1", "English • EN • AAC • Stereo")
        val mpvIndices = listOf(1, 2)
        val exoToMpvSecond = com.cmstudio.player.engine.MpvBackendOptions.resolveCrossEngineAudioListIndex(
            savedTrackIndex = 0,
            savedOrdinal = 1,
            savedLabel = "English (AAC • Stereo)",
            targetLabels = mpvLabels,
            targetTrackIndices = mpvIndices,
            targetIsMpv = true
        )
        assertEquals(1, exoToMpvSecond)

        // Same-label multi-track audio disambiguated via explicit list ordinal
        val dupLabels = listOf("Hindi (AAC • Stereo)", "Hindi (EAC3 • 5.1)")
        val dupMatch = com.cmstudio.player.engine.MpvBackendOptions.resolveCrossEngineAudioListIndex(
            savedTrackIndex = 0,
            savedOrdinal = 1,
            savedLabel = "Hindi (EAC3 • 5.1)",
            targetLabels = dupLabels,
            targetTrackIndices = listOf(0, 0),
            targetIsMpv = false
        )
        assertEquals(1, dupMatch)

        // 3. Source invariants across MPV, Activity, Sheets, and Seekbar Preview cards
        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("""MPVLib.setOptionString("audio-channels", "auto-safe")"""))
        assertTrue(mpvSrc.contains("""MPVLib.setPropertyString("alang","""))

        val actSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(actSrc.contains("isActivityInForeground"))
        assertTrue(actSrc.contains("audioTrackOptionsState = emptyList()"))
        assertTrue(actSrc.contains("resolveCrossEngineAudioListIndex("))
        assertTrue(actSrc.contains("if (!isSupported && trackType != C.TRACK_TYPE_AUDIO) continue"))
        assertTrue(actSrc.contains("Switching to MPV engine to play this audio codec"))

        val sheetSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerMediaSheets.kt")
        assertTrue(sheetSrc.contains("if (!track.isSupported)"))
        assertTrue(sheetSrc.contains("""text = "EXT""""))

        val previewSrc = VerificationTestSupport.readJavaFile("ui/settings/PlayerSettingsDetailComponents.kt")
        assertTrue(previewSrc.contains("LIVE PREVIEW"))
        assertTrue(previewSrc.contains("detectHorizontalDragGestures"))
        assertTrue(previewSrc.contains("SEEKBAR_STYLES.chunked(2)"))

        val glassSrc = VerificationTestSupport.readJavaFile("ui/player/glass/CinematicGlassSettingsSheet.kt")
        assertTrue(glassSrc.contains("Drag to test blocks"))
    }

    @Test
    fun manifestCatalogEngineAndNextDiscoverScreenWorkSafely() {
        // 1. Zero hardcoded piracy addons in default metadata sources
        val defaultUrls = com.cmstudio.player.catalog.ManifestCatalogEngine.DEFAULT_METADATA_SOURCES.map { it.manifestUrl.lowercase() }
        assertTrue(defaultUrls.all { !it.contains("torrentio") && !it.contains("mediafusion") && !it.contains("hentaistream") && !it.contains("comet") })
        assertTrue(com.cmstudio.player.catalog.ManifestCatalogEngine.DEFAULT_METADATA_SOURCES.all { !it.hasStream })

        // 2. Manifest URL normalization (stremio://, bare base URL, trailing /manifest.json, query params)
        assertEquals(
            "https://example.com/addon/manifest.json",
            com.cmstudio.player.catalog.ManifestCatalogEngine.normalizeManifestUrl("stremio://example.com/addon/manifest.json")
        )
        assertEquals(
            "https://example.com/myaddon/manifest.json",
            com.cmstudio.player.catalog.ManifestCatalogEngine.normalizeManifestUrl("https://example.com/myaddon/")
        )
        assertEquals(
            "https://example.com/myaddon",
            com.cmstudio.player.catalog.ManifestCatalogEngine.baseUrlFromManifest("https://example.com/myaddon/manifest.json?token=1")
        )
        assertEquals(null, com.cmstudio.player.catalog.ManifestCatalogEngine.normalizeManifestUrl("not-a-host"))

        // 3. Stream parsing: direct HTTP, infoHash -> magnet with trackers, filters out static images
        val sampleStreams = org.json.JSONArray()
            .put(
                org.json.JSONObject()
                    .put("name", "4K HDR")
                    .put("title", "Sample Movie 2160p HEVC 8.4 GB 👤 142")
                    .put("infoHash", "0123456789abcdef0123456789abcdef01234567")
                    .put("fileIdx", 0)
                    .put("sources", org.json.JSONArray().put("tracker:udp://tracker.example:6969/announce"))
            )
            .put(
                org.json.JSONObject()
                    .put("name", "Direct HD")
                    .put("title", "Direct 1080p MP4")
                    .put("url", "https://cdn.example.com/video.mp4")
            )
            .put(
                org.json.JSONObject()
                    .put("name", "Snapshot")
                    .put("url", "https://cdn.example.com/thumb.jpg")
            )
        val parsed = com.cmstudio.player.catalog.ManifestCatalogEngine.parseStreamOptions(sampleStreams, "MyAddon")
        assertEquals(2, parsed.size)
        val p2p = parsed.first { !it.isDirectHttp }
        assertTrue(p2p.url.startsWith("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567"))
        assertTrue(p2p.url.contains("tracker.example"))
        assertEquals(2160, p2p.qualityRank)
        assertEquals(142, p2p.seeders)
        assertEquals("HEVC", p2p.videoCodec)
        assertEquals("8.4 GB", p2p.size)
        val direct = parsed.first { it.isDirectHttp }
        assertEquals(1080, direct.qualityRank)

        // 4. MainScreen routes STREAMS/TORRENT to NextDiscoverScreen
        val mainSrc = VerificationTestSupport.readJavaFile("ui/MainScreen.kt")
        assertTrue(mainSrc.contains("NextDiscoverScreen("))
        val discoverSrc = VerificationTestSupport.readJavaFile("ui/streams/NextDiscoverScreen.kt")
        assertTrue(discoverSrc.contains("Manifest & Catalog Setup"))
        assertTrue(discoverSrc.contains("Paste Manifest URL"))
        assertTrue(discoverSrc.contains("size(320, 480)"))
    }

    @Test
    fun batch1And2ReviewFixes_allThirteenPathsAreProperlyWired() {
        // 1. Music playlist batch folder add + reorder
        VerificationTestSupport.resetAppStateForTest()
        val mpl = AppSettings.createMusicPlaylist("Folder Mix")
        val addedCount = AppSettings.addTracksToMusicPlaylist(
            mpl.id,
            listOf("content://audio/1", "content://audio/2", "content://audio/1", " ")
        )
        assertEquals(2, addedCount)
        assertEquals(listOf("content://audio/1", "content://audio/2"), AppSettings.musicPlaylists.value.first { it.id == mpl.id }.itemUris)
        AppSettings.moveTrackInMusicPlaylist(mpl.id, 1, -1)
        assertEquals(listOf("content://audio/2", "content://audio/1"), AppSettings.musicPlaylists.value.first { it.id == mpl.id }.itemUris)

        // 2. MPV startup mute, zoom geometry restore on FILE_LOADED, ASS BorderStyle=3 bg box
        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("""MPVLib.setOptionString("mute", "yes")"""))
        assertTrue(mpvSrc.contains("lastVideoGeometry"))
        assertTrue(mpvSrc.contains("applyVideoGeometryLocked("))
        assertTrue(mpvSrc.contains("""BorderStyle=3"""))

        // 3. Exo SharpenShaderProgram binds glProgram.use() before uniforms
        val fxSrc = VerificationTestSupport.readJavaFile("engine/ExoVideoFilterEffects.kt")
        assertTrue(fxSrc.contains("glProgram.use()"))
        assertTrue(fxSrc.contains("texelStepX"))

        // 4. ModernPlayerActivity: GetContent fallback, 450ms filter debounce without pause seekTo,
        //    startup mute check, flushPendingGesturePrefs before zoom restore, MP4A-LATM -> AAC
        val playerSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        assertTrue(playerSrc.contains("ActivityResultContracts.GetContent()"))
        assertTrue(playerSrc.contains("launchDocumentPickerSafe("))
        assertTrue(playerSrc.contains("delay(450L)"))
        assertFalse(playerSrc.contains("lastExoFilterFlushMs = nowMs"))
        assertTrue(playerSrc.contains("val shouldMute = boostVal <= 0.5f || isSystemOrBoostMuted(boostVal)"))
        assertTrue(playerSrc.contains(""""MP4A-LATM", "MP4A" -> "AAC""""))
        assertTrue(playerSrc.contains("flushPendingGesturePrefs()"))

        // 5. PlayerGesturesAndOverlays: fresh latest* states & lastTapTimeMs reset
        val gestureSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(gestureSrc.contains("latestCustomSkipSec"))
        assertTrue(gestureSrc.contains("latestShowActionFeedbackPills"))
        assertTrue(gestureSrc.contains("ui.lastTapTimeMs = 0L"))

        // 6. Tablet pickers fallback in LibraryScreen, MainScreen, StreamingEcosystemHub
        val libSrc = VerificationTestSupport.readJavaFile("ui/library/LibraryScreen.kt")
        assertTrue(libSrc.contains("fallbackOpenFileLauncher"))
        assertTrue(libSrc.contains("application/x-matroska"))
        val mainSrc = VerificationTestSupport.readJavaFile("ui/MainScreen.kt")
        assertTrue(mainSrc.contains("fallbackM3uPicker"))
        assertTrue(mainSrc.contains("""addTab == "FOLDERS""""))
        val hubSrc = VerificationTestSupport.readJavaFile("ui/streams/StreamingEcosystemHub.kt")
        assertTrue(hubSrc.contains("fallbackTorrentLauncher"))

        // 7. MusicScreen path-based folder filtering + folder shuffle; MusicExtras reorder + Folders tab
        val musicSrc = VerificationTestSupport.readJavaFile("ui/music/MusicScreen.kt")
        assertTrue(musicSrc.contains("parent == folder.path"))
        assertTrue(musicSrc.contains("selectedGroupTracks.shuffled()"))
        assertTrue(musicSrc.contains("folderTracks.shuffled()"))
        val extrasSrc = VerificationTestSupport.readJavaFile("ui/music/MusicExtrasComponents.kt")
        assertTrue(extrasSrc.contains("AppSettings.moveTrackInMusicPlaylist"))
        assertTrue(extrasSrc.contains("AppSettings.addTracksToMusicPlaylist"))
        assertTrue(extrasSrc.contains("""addTab == "FOLDERS""""))

        // 8. Seekbar 2-column preview cards disable noisy yellow A-B loop dots
        val detailSrc = VerificationTestSupport.readJavaFile("ui/settings/PlayerSettingsDetailComponents.kt")
        assertTrue(detailSrc.contains("abLoopActive = false"))
    }

    @Test
    fun v111ReleaseUpgrades_manifestSubtitlesIdPrefixesSyncplayDriftAndNotices() {
        // 1. ManifestCatalogEngine: idPrefixes matching, subtitles parsing & round-trip serialization
        val src = com.cmstudio.player.catalog.ManifestCatalogSource(
            id = "sub-addon",
            name = "Public Subs",
            manifestUrl = "https://subs.example.com/manifest.json",
            hasCatalog = false,
            hasStream = false,
            hasSubtitles = true,
            idPrefixes = listOf("tt", "kitsu:")
        )
        assertTrue(com.cmstudio.player.catalog.ManifestCatalogEngine.matchesIdPrefixes(src, "tt1254207"))
        assertTrue(com.cmstudio.player.catalog.ManifestCatalogEngine.matchesIdPrefixes(src, "kitsu:1234"))
        assertFalse(com.cmstudio.player.catalog.ManifestCatalogEngine.matchesIdPrefixes(src, "custom:99"))

        val serialized = com.cmstudio.player.catalog.ManifestCatalogEngine.serializeSources(listOf(src))
        val roundTripped = com.cmstudio.player.catalog.ManifestCatalogEngine.deserializeSources(serialized).single()
        assertTrue(roundTripped.hasSubtitles)
        assertEquals(listOf("tt", "kitsu:"), roundTripped.idPrefixes)

        val subsJson = org.json.JSONArray()
            .put(org.json.JSONObject().put("id", "en1").put("url", "https://subs.example.com/en.srt").put("lang", "eng"))
            .put(org.json.JSONObject().put("id", "bad").put("url", "ftp://invalid.example/en.srt").put("lang", "eng"))
        val parsedSubs = com.cmstudio.player.catalog.ManifestCatalogEngine.parseSubtitleOptions(subsJson, "Public Subs")
        assertEquals(1, parsedSubs.size)
        assertEquals("eng", parsedSubs[0].lang)

        // 2. Syncplay smooth drift correction policy
        assertEquals(1.0f, SyncplayProtocol.resolveDriftPlaybackRate(10.0, 10.2, false))
        assertEquals(1.05f, SyncplayProtocol.resolveDriftPlaybackRate(10.0, 11.4, false))
        assertEquals(0.95f, SyncplayProtocol.resolveDriftPlaybackRate(11.4, 10.0, false))
        assertNull(SyncplayProtocol.resolveDriftPlaybackRate(10.0, 14.0, false))
        assertEquals(1.0f, SyncplayProtocol.resolveDriftPlaybackRate(10.0, 20.0, true))

        // 3. Version bump + libtorrent4j attribution notice
        val rootDir = java.io.File(".").canonicalFile.let { if (it.name == "app") it.parentFile else it }
        val notices = java.io.File(rootDir, "THIRD-PARTY-NOTICES.md").readText()
        assertTrue("libtorrent4j must be listed in THIRD-PARTY-NOTICES.md", notices.contains("libtorrent4j"))
        val gradle = java.io.File(rootDir, "app/build.gradle").readText()
        assertTrue(gradle.contains("versionCode 5"))
        assertTrue(gradle.contains("""versionName "1.1.1""""))
    }

    @Test
    fun musicDockOverlapAndTelegramLyricsCleaning_areFixed() {
        val (cleanTitle1, cleanArtist1) = com.cmstudio.player.lyrics.LyricsRepository.normalizeForSearch(
            "[@download_it_bot mp3] Arijit Singh - Tum Hi Ho (320kbps Official Video).mp3",
            "Unknown Artist"
        )
        assertEquals("Tum Hi Ho", cleanTitle1)
        assertEquals("Arijit Singh", cleanArtist1)

        val (cleanTitle2, cleanArtist2) = com.cmstudio.player.lyrics.LyricsRepository.normalizeForSearch(
            "[@download_it_bot mp3] Video Kesariya_Full_Song_HD.mp3",
            "<unknown>"
        )
        assertEquals("Kesariya", cleanTitle2)
        assertEquals("", cleanArtist2)

        val musicSrc = VerificationTestSupport.readJavaFile("ui/music/MusicScreen.kt")
        assertTrue(musicSrc.contains("bottom = 132.dp"))
        val extrasSrc = VerificationTestSupport.readJavaFile("ui/music/MusicExtrasComponents.kt")
        assertTrue(extrasSrc.contains("bottom = 132.dp"))
    }

    @Test
    fun discoverCuratedSections_classifyLatestReleasesAndTopRatedProperly() {
        assertEquals(
            listOf("Latest Releases", "Top Rated"),
            com.cmstudio.player.catalog.ManifestCatalogEngine.GLOBAL_CURATED_TABS
        )
        val recentItem = com.cmstudio.player.catalog.CatalogMediaItem(
            id = "r1", providerId = "tt1", type = com.cmstudio.player.catalog.CatalogMediaType.MOVIE,
            title = "New Blockbuster 2024", releaseYear = "2024", rating = "8.6"
        )
        val classicItem = com.cmstudio.player.catalog.CatalogMediaItem(
            id = "c1", providerId = "tt2", type = com.cmstudio.player.catalog.CatalogMediaType.MOVIE,
            title = "Old Indie Movie", releaseYear = "2010", rating = "6.5"
        )
        assertTrue(com.cmstudio.player.catalog.ManifestCatalogEngine.matchesCuratedSection(recentItem, "Latest Releases"))
        assertTrue(com.cmstudio.player.catalog.ManifestCatalogEngine.matchesCuratedSection(recentItem, "Top Rated"))
        assertFalse(com.cmstudio.player.catalog.ManifestCatalogEngine.matchesCuratedSection(classicItem, "Latest Releases"))
        assertFalse(com.cmstudio.player.catalog.ManifestCatalogEngine.matchesCuratedSection(classicItem, "Top Rated"))

        val discoverSrc = VerificationTestSupport.readJavaFile("ui/streams/NextDiscoverScreen.kt")
        assertTrue(discoverSrc.contains("fetchCuratedCatalogItems("))
        assertTrue(discoverSrc.contains("Catalog loaded"))
    }

    @Test
    fun exoNativeHwPlusStartupMuteLeak_allUnmuteAndOffloadDspGuardsArePresent() {
        val playerSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        // 1. Zero unconditional `volume = 1.0f` / `volume = 1f` resets anywhere in ModernPlayerActivity
        assertFalse(
            "Must never unconditionally reset ExoPlayer volume to 1.0f when muted",
            Regex("""\.volume\s*=\s*1(\.0)?f""").containsMatchIn(playerSrc)
        )
        // 2. HW audio offload is disabled while muted (prevents Qualcomm c2.qti.* DSP burst)
        assertTrue(playerSrc.contains("private fun syncExoAudioOffloadForMute(muted: Boolean)"))
        assertTrue(playerSrc.contains("AppSettings.audioOffload.value && !initialMuted"))
        assertTrue(playerSrc.contains("AppSettings.audioOffload.value && !muted"))
        // 3. DSP effects (LoudnessEnhancer/EQ/DynamicsProcessing) stay disabled while muted
        assertTrue(playerSrc.contains("if (shouldMute) {"))
        assertTrue(playerSrc.contains("loudnessEnhancer?.setTargetGain(0)"))
        assertTrue(playerSrc.contains("loudnessEnhancer?.enabled = false"))
        // 4. Mute re-applied synchronously on audio session change, first frame, and playing state
        assertTrue(playerSrc.contains("if (isPlaying && isSystemOrBoostMuted())"))
        assertTrue(playerSrc.contains("val startMuted = isSystemOrBoostMuted()"))
    }

    @Test
    fun edgeToEdge_allActivitiesEnableBeforeSuperOnCreateAndAvoidDeprecatedBarApis() {
        val homeSrc = VerificationTestSupport.readJavaFile("ui/ModernHomeActivity.kt")
        val settingsSrc = VerificationTestSupport.readJavaFile("ui/settings/ModernSettingsActivity.kt")
        val playerSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        val codecSrc = VerificationTestSupport.readJavaFile("codec/CodecCapabilitiesActivity.java")

        for ((name, src, call) in listOf(
            Triple("ModernHomeActivity", homeSrc, "enableEdgeToEdge("),
            Triple("ModernSettingsActivity", settingsSrc, "enableEdgeToEdge("),
            Triple("ModernPlayerActivity", playerSrc, "enableEdgeToEdge("),
            Triple("CodecCapabilitiesActivity", codecSrc, "EdgeToEdge.enable("),
        )) {
            val edgeIdx = src.indexOf(call)
            val superIdx = src.indexOf("super.onCreate(")
            assertTrue("$name must call $call before super.onCreate()", edgeIdx in 0 until superIdx)
            assertFalse("$name must not call setStatusBarColor", src.contains("statusBarColor"))
            assertFalse("$name must not call setNavigationBarColor", src.contains("navigationBarColor"))
            assertFalse("$name must not use SHORT_EDGES cutout mode", src.contains("LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES"))
        }
        assertTrue(codecSrc.contains("WindowInsetsCompat.Type.displayCutout()"))
    }

    @Test
    fun hemayetEmailFeedback_allThreeBugsAndSixFeaturesAreWiredWithToggles() {
        val themeSrc = VerificationTestSupport.readJavaFile("ui/theme/Theme.kt")
        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        val glassHudSrc = VerificationTestSupport.readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        val classicHudSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerClassicHudOverlay.kt")
        val videoScreenSrc = VerificationTestSupport.readJavaFile("ui/player/VideoPlayerScreen.kt")
        val homeSrc = VerificationTestSupport.readJavaFile("ui/library/CleanHomeScreen.kt")
        val musicSrc = VerificationTestSupport.readJavaFile("ui/music/MusicScreen.kt")
        val audioMgrSrc = VerificationTestSupport.readJavaFile("ui/music/AudioPlayerManager.kt")
        val settingsSrc = VerificationTestSupport.readJavaFile("ui/AppSettings.kt")

        // Bug 1: Custom wallpaper no longer covered by opaque overlay + toggle
        assertTrue(themeSrc.contains("LocalHasCustomWallpaper"))
        assertTrue(themeSrc.contains("if (hasWallpaper) Color.Transparent else colorScheme.background"))
        assertTrue(settingsSrc.contains("customWallpaperEnabled"))

        // Bug 2: MPV subtitle background sets BorderStyle=3 + ASS &HAABBGGRR& colors
        assertTrue(mpvSrc.contains("OutlineColour=\$assBoxColor,BackColour=\$assBoxColor,Shadow=0"))

        // Bug 3: Hidden player control icons (Background Play, Shuffle, Repeat) strictly gated
        assertTrue(settingsSrc.contains("showBackgroundPlayOverlay"))
        assertTrue(glassHudSrc.contains("isGlassTokenEnabled"))
        assertTrue(glassHudSrc.contains("if (showRepeatBtn)"))
        assertTrue(classicHudSrc.contains("\"BACKGROUND_PLAYBACK\" -> showBackgroundPlayOverlay"))
        assertTrue(videoScreenSrc.contains("showBgAudioBtn = showBackgroundPlayOverlay"))

        // Features 1–6: Quick Play on Home, Clock/Remaining Time, Dock Style, Widget, Skip Silence + Speed
        assertTrue(homeSrc.contains("ExpandableQuickPlayFab("))
        assertTrue(settingsSrc.contains("showPlayerClock"))
        assertTrue(settingsSrc.contains("showRemainingTimeByDefault"))
        assertTrue(settingsSrc.contains("\"DOCK\""))
        assertTrue(videoScreenSrc.contains("dockMode = hudTheme == \"DOCK\""))
        assertTrue(glassHudSrc.contains("formatLivePlayerClock("))
        assertTrue(settingsSrc.contains("enableAudioWidgetUpdates"))
        assertTrue(audioMgrSrc.contains("AudioPlayerWidgetProvider.requestUpdate"))
        assertTrue(audioMgrSrc.contains("skipSilenceEnabled"))
        assertTrue(musicSrc.contains("Skip Silence"))
    }
}
