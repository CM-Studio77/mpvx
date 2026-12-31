package com.cmstudio.player

import com.cmstudio.player.engine.MpvAudioTrackMeta
import com.cmstudio.player.engine.MpvRuntimeSnapshot
import com.cmstudio.player.mediainfo.AudioTrackInfo
import com.cmstudio.player.mediainfo.ContainerMetadataParser
import com.cmstudio.player.mediainfo.MediaInfoAnalyzer
import com.cmstudio.player.player.LocalClipTrimmer
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.NavTabRegistry
import com.cmstudio.player.ui.player.GestureTapZone
import com.cmstudio.player.ui.player.isConsecutiveMultiTap
import com.cmstudio.player.verification.VerificationTestSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class PlayStoreFeedbackFixesTest {

    @Test
    fun consecutiveMultiTap_acceptsRapidTapsInSameSideZoneEvenAboveTightSlop() {
        // Same LEFT zone with slight finger drift within 420ms -> consecutive double/triple tap
        assertTrue(
            isConsecutiveMultiTap(
                elapsedSinceLastTapMs = 240L,
                tapDistancePx = 220f,
                maxTapSlopPx = 140f,
                currentZone = GestureTapZone.LEFT,
                lastZone = GestureTapZone.LEFT
            )
        )
        // Cross-zone tap (LEFT -> RIGHT) should NOT chain even if timing is short
        assertFalse(
            isConsecutiveMultiTap(
                elapsedSinceLastTapMs = 200L,
                tapDistancePx = 500f,
                maxTapSlopPx = 140f,
                currentZone = GestureTapZone.RIGHT,
                lastZone = GestureTapZone.LEFT
            )
        )
        // Expired tap window (>420ms) should NOT chain
        assertFalse(
            isConsecutiveMultiTap(
                elapsedSinceLastTapMs = 450L,
                tapDistancePx = 20f,
                maxTapSlopPx = 140f,
                currentZone = GestureTapZone.RIGHT,
                lastZone = GestureTapZone.RIGHT
            )
        )
    }

    @Test
    fun mp4ContainerParser_readsTrueAudioChannelsSampleRateBitrateAndV1Language() {
        fun box(type: String, payload: ByteArray): ByteArray {
            val out = ByteBuffer.allocate(8 + payload.size)
            out.putInt(8 + payload.size)
            out.put(type.toByteArray(Charsets.US_ASCII))
            out.put(payload)
            return out.array()
        }

        // ftyp
        val ftyp = box("ftyp", ByteArray(12))

        // mvhd v0 (duration 60s @ 1000Hz)
        val mvhdPayload = ByteBuffer.allocate(100).apply {
            putInt(0) // ver + flags
            putInt(0); putInt(0)
            putInt(1000) // timescale
            putInt(60_000) // duration
        }.array()
        val mvhd = box("mvhd", mvhdPayload)

        // mdhd v1 with ISO-639-2 packed "eng"
        val engPacked = (((('e' - '`') and 0x1F) shl 10) or ((('n' - '`') and 0x1F) shl 5) or (('g' - '`') and 0x1F))
        val mdhdPayload = ByteBuffer.allocate(36).apply {
            put(1.toByte()); put(0); put(0); put(0) // ver 1 + flags
            putLong(0L); putLong(0L) // creation/mod times (16B)
            putInt(48000) // timescale (4B) -> +20
            putLong(2_880_000L) // duration (8B) -> +24
            putShort(engPacked.toShort()) // language at +32
            putShort(0) // pre_defined
        }.array()
        val mdhd = box("mdhd", mdhdPayload)

        // hdlr ("soun")
        val hdlrPayload = ByteBuffer.allocate(24).apply {
            putInt(0) // ver + flags
            putInt(0) // pre_defined
            put("soun".toByteArray(Charsets.US_ASCII))
        }.array()
        val hdlr = box("hdlr", hdlrPayload)

        // esds child box with tag 0x04 DecoderConfigDescriptor (avgBitrate = 384_000)
        val esdsPayload = ByteArrayOutputStream().apply {
            write(byteArrayOf(0, 0, 0, 0)) // version/flags
            write(0x03) // ES_DescrTag
            write(18)
            write(byteArrayOf(0x00, 0x01, 0x00)) // ES_ID + flags
            write(0x04) // DecoderConfigDescrTag
            write(13)
            write(0x40) // objectType (AAC)
            write(0x15) // streamType (audio)
            write(byteArrayOf(0x00, 0x18, 0x00)) // bufferSizeDB
            val brBuf = ByteBuffer.allocate(8).apply {
                putInt(512_000) // maxBitrate
                putInt(384_000) // avgBitrate
            }.array()
            write(brBuf)
        }.toByteArray()
        val esds = box("esds", esdsPayload)

        // AudioSampleEntry "mp4a": 6ch, 48000Hz + child esds
        val entryPayload = ByteBuffer.allocate(28 + esds.size).apply {
            put(ByteArray(6)) // reserved
            putShort(1) // data_reference_index
            putShort(0); putShort(0) // version + revision
            putInt(0) // vendor
            putShort(6) // channelCount = 6
            putShort(16) // sampleSize = 16
            putInt(0) // pre_defined + reserved
            putInt(48000 shl 16) // sampleRate 16.16 fixed
            put(esds)
        }.array()
        val sampleEntry = box("mp4a", entryPayload)

        val stsdPayload = ByteBuffer.allocate(8 + sampleEntry.size).apply {
            putInt(0) // ver + flags
            putInt(1) // entry_count
            put(sampleEntry)
        }.array()
        val stsd = box("stsd", stsdPayload)
        val stbl = box("stbl", stsd)
        val minf = box("minf", stbl)
        val mdia = box("mdia", mdhd + hdlr + minf)
        val trak = box("trak", mdia)
        val moov = box("moov", mvhd + trak)

        val info = ContainerMetadataParser.parseMp4BytesForTest(ftyp + moov)
        assertEquals(60_000L, info.durationMs)
        val audio = info.tracks.single { it.trackType == 2 }
        assertEquals("mp4a", audio.codecId)
        assertEquals(6, audio.channels)
        assertEquals(48_000, audio.sampleRate)
        assertEquals(384_000L, audio.bitrateBps)
        assertEquals("eng", audio.language)
    }

    @Test
    fun mediaInfo_doesNotFabricateAudioBitrateOrAtmosOrOverwriteSampleRate() {
        // Real track has AAC 2ch 44.1kHz with unknown bitrate (0L), even though filename has DDP5.1.Atmos
        val realAudio = AudioTrackInfo(
            index = 0,
            codec = "AAC",
            language = "English",
            channelCount = 2,
            sampleRateHz = 44100,
            bitrateBps = 0L,
            isDefault = true,
            title = "Stereo AAC"
        )
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Movie.2026.1080p.DDP5.1.Atmos.H.264.mkv",
            audioTracks = listOf(realAudio)
        )
        val track = report.audioTracks.single()
        assertEquals("AAC", track.codec)
        assertEquals(2, track.channelCount)
        assertEquals(44100, track.sampleRateHz)
        assertEquals(0L, track.bitrateBps)
        assertFalse("Real AAC track must not be mislabeled Atmos from filename", track.commercialName.contains("Atmos"))
        assertFalse(report.rawMediaInfoText.contains("48.0 kHz"))
    }

    @Test
    fun mediaInfo_usesDetailedMpvAudioTrackMetadataWhenAvailable() {
        val snap = MpvRuntimeSnapshot(
            initialized = true,
            isFileLoaded = true,
            videoWidth = 1920,
            videoHeight = 1080,
            codecName = "hevc",
            audioTrackDetails = listOf(
                MpvAudioTrackMeta(
                    id = 1,
                    title = "Commentary",
                    language = "en",
                    codec = "AAC",
                    channelCount = 2,
                    channelLayout = "Stereo",
                    sampleRateHz = 44100,
                    bitrateBps = 192_000L,
                    isDefault = true,
                    isSelected = true
                )
            )
        )
        val report = MediaInfoAnalyzer.buildReportFromSnapshot(
            displayName = "Video.mkv",
            liveSnapshot = snap
        )
        val track = report.audioTracks.single()
        assertEquals("AAC", track.codec)
        assertEquals(2, track.channelCount)
        assertEquals(44100, track.sampleRateHz)
        assertEquals(192_000L, track.bitrateBps)
    }

    @Test
    fun pinchZoomPersistence_savesAndResetsSafelyInAppSettings() {
        VerificationTestSupport.resetAppStateForTest()
        assertTrue(AppSettings.rememberPinchZoom.value)
        assertEquals(1.0f, AppSettings.savedPinchZoomScale.value, 0.001f)

        AppSettings.setSavedPinchZoomScale(2.35f)
        assertEquals(2.35f, AppSettings.savedPinchZoomScale.value, 0.001f)

        // Clamps out-of-range zoom values cleanly
        AppSettings.setSavedPinchZoomScale(9.0f)
        assertEquals(4.0f, AppSettings.savedPinchZoomScale.value, 0.001f)

        AppSettings.setRememberPinchZoom(false)
        assertFalse(AppSettings.rememberPinchZoom.value)

        // Brightness boost up to 200% (2.0f) persists symmetrically with Audio
        AppSettings.setSavedPlayerBrightness(1.75f)
        assertEquals(1.75f, AppSettings.savedPlayerBrightness.value, 0.001f)
        AppSettings.setSavedPlayerBrightness(4.0f)
        assertEquals(2.0f, AppSettings.savedPlayerBrightness.value, 0.001f)

        // Syncs double-tap interval & seek interval
        AppSettings.setDoubleTapSeconds(15)
        assertEquals(15, AppSettings.doubleTapSeconds.value)
        assertEquals(15, AppSettings.seekIntervalSeconds.value)
    }

    @Test
    fun localClipTrimmer_validatesInputsAndSanitizesClipNames() {
        assertEquals("No active video loaded.", LocalClipTrimmer.validateTrimRequest("", 0L, 1000L))
        assertTrue(LocalClipTrimmer.validateTrimRequest("https://example.com/stream.m3u8", 0L, 5000L)!!.contains("downloaded"))
        assertTrue(LocalClipTrimmer.validateTrimRequest("file:///storage/video.mp4", 5000L, 5000L)!!.contains("0.2s"))
        assertEquals(null, LocalClipTrimmer.validateTrimRequest("content://media/external/video/media/42", 1000L, 6000L))

        val fileName = LocalClipTrimmer.buildClipFileName("My Cool/Movie: 1080p.mkv")
        assertTrue(fileName.endsWith(".mp4"))
        assertFalse(fileName.contains("/"))
        assertFalse(fileName.contains(":"))
    }

    @Test
    fun sourceContracts_confirmPlayStoreFixesInPlace() {
        val libSrc = VerificationTestSupport.readJavaFile("ui/library/LibraryScreen.kt")
        assertFalse(libSrc.contains("home_continue_watching_hero"))
        assertFalse(libSrc.contains("home_recently_played_carousel"))

        // Home renders Library directly; LIBRARY tab is optional alias disabled by default
        assertTrue("HOME" in NavTabRegistry.defaultEnabledIds)
        assertFalse("LIBRARY" in NavTabRegistry.defaultEnabledIds)

        val mainSrc = VerificationTestSupport.readJavaFile("ui/MainScreen.kt")
        assertTrue(mainSrc.contains("MainNavDestination.HOME, MainNavDestination.LIBRARY"))
        assertTrue(mainSrc.contains("showNetworkDownloadsSheet"))
        assertTrue(mainSrc.contains("More Network Options"))

        val themeCompSrc = VerificationTestSupport.readJavaFile("ui/theme/ThemeComponents.kt")
        assertTrue(themeCompSrc.contains("StaticThemePhonePreviewCard"))
        assertTrue(themeCompSrc.contains("Custom Primary Accent"))

        val settingsSrc = VerificationTestSupport.readJavaFile("ui/settings/SettingsScreen.kt")
        assertTrue(settingsSrc.contains("StaticThemePhonePreviewCard"))
        assertTrue(settingsSrc.contains("Controls Animation Style"))
        assertTrue(settingsSrc.contains("Tap Thumbnail to Select"))

        val appSettingsSrc = VerificationTestSupport.readJavaFile("ui/AppSettings.kt")
        assertTrue(appSettingsSrc.contains("KEY_REMEMBER_PINCH_ZOOM"))
        assertTrue(appSettingsSrc.contains("KEY_SAVED_PINCH_ZOOM"))
        assertTrue(appSettingsSrc.contains("KEY_SHOW_VIDEO_THUMBNAILS"))
        assertTrue(appSettingsSrc.contains("KEY_CONTROL_ANIMATION_STYLE"))

        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("nativeSurfaceAttached"))
        assertTrue(mpvSrc.contains("vo-passes"))

        val glassHudSrc = VerificationTestSupport.readJavaFile("ui/player/glass/CinematicGlassHud.kt")
        assertFalse(glassHudSrc.contains("visible = showVolumeHud"))
        assertFalse(glassHudSrc.contains("visible = showBrightnessHud"))

        val sheetsSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerMediaSheets.kt")
        assertTrue(sheetsSrc.contains("Fresh Pass"))
        assertTrue(sheetsSrc.contains("Redraw Pass"))
        assertTrue(sheetsSrc.contains("VSync Jitter"))

        val specCompSrc = VerificationTestSupport.readJavaFile("ui/mediainfo/SpecBadgeComponents.kt")
        assertTrue(specCompSrc.contains("horizontalScroll(rememberScrollState())"))

        val proguard = java.io.File(VerificationTestSupport.resolveAppDir(), "proguard-rules.pro")
        assertTrue(proguard.readText().contains("androidx.media3.effect.**"))

        val manifestText = java.io.File(VerificationTestSupport.resolveAppDir(), "src/main/AndroidManifest.xml").readText()
        val manifestNoComments = Regex("""<!--[\s\S]*?-->""").replace(manifestText, "")
        val httpFilters = manifestNoComments.split("<intent-filter>")
            .drop(1)
            .map { it.substringBefore("</intent-filter>") }
            .filter { it.contains("""android:scheme="http"""") || it.contains("""android:scheme="https"""") }
        assertTrue("Expected at least one http/https streaming intent-filter", httpFilters.isNotEmpty())
        httpFilters.forEach { block ->
            assertFalse("http/https streaming filter must not declare android:host (App Link warning)", block.contains("android:host="))
            assertFalse("http/https streaming filter must not declare pathPattern (App Link warning)", block.contains("android:pathPattern="))
            assertTrue("http/https streaming filter must restrict by mimeType", block.contains("android:mimeType="))
        }
    }

    @Test
    fun mpvStatsPagesAndBitDepth_parseAndClampCleanly() {
        VerificationTestSupport.resetAppStateForTest()
        assertEquals(10, com.cmstudio.player.engine.MpvEngineController.inferBitDepthFromPixelFormat("yuv420p10le"))
        assertEquals(10, com.cmstudio.player.engine.MpvEngineController.inferBitDepthFromPixelFormat("p010"))
        assertEquals(12, com.cmstudio.player.engine.MpvEngineController.inferBitDepthFromPixelFormat("yuv422p12le"))
        assertEquals(16, com.cmstudio.player.engine.MpvEngineController.inferBitDepthFromPixelFormat("p016"))
        assertEquals(8, com.cmstudio.player.engine.MpvEngineController.inferBitDepthFromPixelFormat("nv12"))
        assertEquals(0, com.cmstudio.player.engine.MpvEngineController.inferBitDepthFromPixelFormat(""))

        AppSettings.setStatsOverlayPage(2)
        assertEquals(2, AppSettings.statsOverlayPage.value)
        assertEquals("PAGE_2", AppSettings.statsOverlayPageKey())

        AppSettings.setStatsOverlayPage("6")
        assertEquals(5, AppSettings.statsOverlayPage.value)
        assertEquals("PAGE_5", AppSettings.statsOverlayPageKey())

        AppSettings.setStatsOverlayPage("OFF")
        assertEquals(0, AppSettings.statsOverlayPage.value)
        assertEquals("OFF", AppSettings.statsOverlayPageKey())
    }

    @Test
    fun renderPresetsHdrBoostSyncAndShowcaseHub_workEndToEnd() {
        VerificationTestSupport.resetAppStateForTest()
        AppSettings.applyRenderPreset(com.cmstudio.player.engine.PlayerRenderPreset.ANIME_CRISP)
        assertEquals("high-quality", AppSettings.mpvProfile.value)
        assertEquals("MODE_A", AppSettings.anime4kMode.value)
        assertTrue(AppSettings.anime4k.value)
        assertEquals("HW_ONLY", AppSettings.decoderPriority.value)

        AppSettings.applyRenderPreset(com.cmstudio.player.engine.PlayerRenderPreset.LOW_BATTERY_ECO)
        assertEquals("fast", AppSettings.mpvProfile.value)
        assertEquals("OFF", AppSettings.anime4kMode.value)
        assertFalse(AppSettings.smoothMotion120fps.value)

        AppSettings.setAutoHdrBrightnessBoost(true)
        assertTrue(AppSettings.autoHdrBrightnessBoost.value)

        // Jellyfin & Navidrome stream progress URL target parsing
        val jfTarget = com.cmstudio.player.ui.servers.MediaServerPlaybackSync.parseJellyfinStreamTarget(
            "http://192.168.1.50:8096/Videos/item-991/stream?static=true&MediaSourceId=item-991&api_key=tok123"
        )
        assertEquals("http://192.168.1.50:8096", jfTarget?.baseUrl)
        assertEquals("item-991", jfTarget?.itemId)
        assertEquals("tok123", jfTarget?.token)

        val ndTarget = com.cmstudio.player.ui.servers.MediaServerPlaybackSync.parseNavidromeStreamTarget(
            "https://music.example.com/rest/stream.view?id=song42&u=alice&t=hash&s=salt&v=1.16.1"
        )
        assertEquals("https://music.example.com", ndTarget?.baseUrl)
        assertEquals("song42", ndTarget?.id)

        // Torrent Hub & editable Showcase catalog JSON parsing
        assertTrue("TORRENT" in AppSettings.OPTIONAL_SERVER_TABS)
        val parsed = com.cmstudio.player.ui.servers.ShowcaseCatalogStore.parseJson(
            """[{"id":"a1","title":"Movie A","category":"Latest Releases","year":2024,"rating":8.5,"quality":"4K HDR10","streamUrl":"https://example.com/a.mp4","featured":true},{"id":"b1","title":"Movie B","category":"Top Rated","year":2023,"rating":8.1,"streamUrl":"https://example.com/b.mp4"}]"""
        )
        assertEquals(2, parsed.size)
        assertEquals("Latest Releases", parsed[0].category)
        assertEquals("Top Rated", parsed[1].category)
        assertTrue(parsed[0].featured)

        AppSettings.setTorrentShowcaseJson("[]")
        assertEquals("[]", AppSettings.torrentShowcaseJson.value)

        // Ensure zero third-party app credits/mentions in updated UI files
        listOf(
            "ui/streams/StreamingEcosystemHub.kt",
            "ui/player/PlayerMediaSheets.kt",
            "ui/settings/SettingsScreen.kt",
            "ui/theme/ThemeComponents.kt"
        ).forEach { rel ->
            val src = VerificationTestSupport.readJavaFile(rel)
            assertFalse("$rel must not contain third-party credit", src.contains("mpvEx", ignoreCase = true))
            assertFalse("$rel must not contain third-party credit", src.contains("mpvInfinity", ignoreCase = true))
            assertFalse("$rel must not contain third-party credit", src.contains("mpvRx", ignoreCase = true))
        }
        // Ensure manifest deep links have zero unverified web links & Home/Menu optimizations exist
        val menuSrc = VerificationTestSupport.readJavaFile("ui/dashboard/DashboardMenuSheet.kt")
        assertTrue(menuSrc.contains("Torrent Hub Tab"))
        assertTrue(menuSrc.contains("Jellyfin Tab"))
        assertTrue(menuSrc.contains("Clean Folders-Only Home"))

        val libHomeSrc = VerificationTestSupport.readJavaFile("ui/library/LibraryScreen.kt")
        assertTrue(libHomeSrc.contains("val showDashboardHero = !cleanHomeLayout"))

        val specBadgeSrc = VerificationTestSupport.readJavaFile("ui/mediainfo/SpecBadgeComponents.kt")
        assertTrue(specBadgeSrc.contains("DolbyPlateEmblem"))
        assertTrue(specBadgeSrc.contains("FULL HD"))
        assertTrue(specBadgeSrc.contains("ULTRA HD"))
    }

    @Test
    fun torrentCinemaGroupingNormalizationAndIntentRouting_workEndToEnd() {
        VerificationTestSupport.resetAppStateForTest()
        val hexHash = "0123456789abcdef0123456789abcdef01234567"
        assertEquals(
            "magnet:?xt=urn:btih:$hexHash",
            com.cmstudio.player.ui.servers.TorrentMagnetParser.normalizeSource(hexHash.uppercase())
        )
        assertEquals(
            "magnet:?xt=urn:btih:$hexHash",
            com.cmstudio.player.ui.servers.TorrentMagnetParser.normalizeSource("torrent://$hexHash")
        )
        val parsed = com.cmstudio.player.ui.servers.TorrentMagnetParser.parse(
            "magnet:?xt=urn:btih:$hexHash&dn=Show.Name.S01.1080p&fileIdx=3"
        )
        assertEquals(hexHash, parsed.infoHash)
        assertEquals(3, parsed.fileIndex)

        assertEquals(
            "S01E05",
            com.cmstudio.player.torrent.TorrentGroupStorage.extractSeasonEpisodeBadge(
                "My.Show.S01E05.1080p.WEB-DL.mkv"
            )
        )
        assertEquals(
            "Dune Part Two 2024",
            com.cmstudio.player.torrent.TorrentGroupStorage.prettyTorrentTitle(
                "Dune.Part.Two.2024.2160p.WEB-DL.HEVC.mkv"
            )
        )

        val files = listOf(
            com.cmstudio.player.torrent.BuiltInTorrentFile(0, "Show/S01E01.mkv", "S01E01.mkv", 1_500_000_000L, "video/x-matroska"),
            com.cmstudio.player.torrent.BuiltInTorrentFile(1, "Show/S01E02.mkv", "S01E02.mkv", 1_400_000_000L, "video/x-matroska")
        )
        val merged = com.cmstudio.player.torrent.TorrentGroupStorage.mergeResolvedTorrentGroup(
            existing = emptyList(),
            canonicalSourceUri = "magnet:?xt=urn:btih:$hexHash",
            infoHash = hexHash,
            rawTitle = "Show",
            files = files
        )
        assertEquals(1, merged.size)
        assertEquals(2, merged[0].files.size)
        assertEquals(2_900_000_000L, merged[0].totalSizeBytes)
        val roundTrip = com.cmstudio.player.torrent.TorrentGroupStorage.deserializeGroups(
            com.cmstudio.player.torrent.TorrentGroupStorage.serializeGroups(merged)
        )
        assertEquals(1, roundTrip.size)
        assertEquals(2, roundTrip[0].files.size)

        val trimmed = com.cmstudio.player.torrent.TorrentGroupStorage.removeTorrentFile(
            roundTrip,
            roundTrip[0].files[0].stableKey
        )
        assertEquals(1, trimmed.size)
        assertEquals(1, trimmed[0].files.size)

        val wyzieMatches = com.cmstudio.player.subtitle.OnlineSubtitleClient.parseWyzieCatalogJson(
            """{"results":[{"id":550,"title":"Fight Club","releaseYear":"1999","poster_path":"/p.jpg","backdrop_path":"/b.jpg","overview":"Insomnia.","mediaType":"movie"}]}"""
        )
        assertEquals(1, wyzieMatches.size)
        assertEquals("Insomnia.", wyzieMatches[0].overview)
        assertEquals("https://image.tmdb.org/t/p/w1280/b.jpg", wyzieMatches[0].backdropUrl)

        val manifestText = java.io.File(VerificationTestSupport.resolveAppDir(), "src/main/AndroidManifest.xml").readText()
        val manifestNoComments = Regex("""<!--[\s\S]*?-->""").replace(manifestText, "")
        assertTrue(manifestNoComments.contains("""android:scheme="magnet""""))
        assertTrue(manifestNoComments.contains("""android:scheme="torrent""""))
        val httpFilters = manifestNoComments.split("<intent-filter>")
            .drop(1)
            .map { it.substringBefore("</intent-filter>") }
            .filter { it.contains("""android:scheme="http"""") || it.contains("""android:scheme="https"""") }
        assertTrue(httpFilters.isNotEmpty())
        httpFilters.forEach { block ->
            assertFalse(block.contains("android:host="))
            assertFalse(block.contains("android:pathPattern="))
            assertTrue(block.contains("android:mimeType="))
        }
    }

    @Test
    fun homeNavDefaultsStickyHeaderAndSingleDoubleTapHud_matchSpec() {
        VerificationTestSupport.resetAppStateForTest()
        assertEquals(listOf("HOME", "MUSIC", "RECENTS", "PLAYLISTS", "STREAMS", "NETWORK"), NavTabRegistry.defaultEnabledIds)
        assertFalse("LIBRARY" in NavTabRegistry.allIds)
        assertTrue(NavTabRegistry.allIds.indexOf("MUSIC") < NavTabRegistry.allIds.indexOf("RECENTS"))
        assertTrue(NavTabRegistry.allIds.indexOf("RECENTS") < NavTabRegistry.allIds.indexOf("PLAYLISTS"))
        assertTrue(AppSettings.onlyShowFoldersInHome.value)
        assertTrue(AppSettings.cleanHomeLayout.value)
        assertTrue(AppSettings.enabledServerTabs.value.isEmpty())

        val libSrc = VerificationTestSupport.readJavaFile("ui/library/LibraryScreen.kt")
        assertFalse(libSrc.contains("Icons.Rounded.Menu"))
        assertTrue(libSrc.contains("Pinned Sticky Top Header + Expandable Search Bar"))
        assertTrue(libSrc.contains("showCountBadge = false"))

        val gesturesSrc = VerificationTestSupport.readJavaFile("ui/player/PlayerGesturesAndOverlays.kt")
        assertTrue(gesturesSrc.contains("if (!isGlassHudActive && ui.doubleTapRippleSide != null)"))

        val bufferSrc = VerificationTestSupport.readJavaFile("ui/player/SeekThumbnailPreviewBubble.kt")
        assertTrue(bufferSrc.contains("text: String = \"Buffering\""))
    }

    @Test
    fun rendererPolicyVisualizersYtdlpAndAdvancedSettings_workCleanly() {
        VerificationTestSupport.resetAppStateForTest()

        // RendererBackendPolicy checks Vulkan + gpu-next safety
        assertFalse(com.cmstudio.player.engine.RendererBackendPolicy.canUseVulkan(false, true, false))
        assertTrue(com.cmstudio.player.engine.RendererBackendPolicy.canUseVulkan(true, true, false))
        assertFalse(com.cmstudio.player.engine.RendererBackendPolicy.canUseVulkan(true, true, true))
        assertTrue(com.cmstudio.player.engine.RendererBackendPolicy.shouldWarnOnGpuNextEnable(true, false, false))
        assertFalse(com.cmstudio.player.engine.RendererBackendPolicy.shouldWarnOnGpuNextEnable(true, false, true))
        assertTrue(com.cmstudio.player.engine.RendererBackendPolicy.isAnime4kCompatibleWithGpuNext(false, false))
        assertTrue(com.cmstudio.player.engine.RendererBackendPolicy.isAnime4kCompatibleWithGpuNext(true, true))
        assertFalse(com.cmstudio.player.engine.RendererBackendPolicy.isAnime4kCompatibleWithGpuNext(true, false))

        // Granular Anime4K shader resolver (MIT)
        val shaders = com.cmstudio.player.engine.MpvBackendOptions.resolveAnime4kShaderNames(
            enabled = true,
            mode = "MODE_A",
            quality = "HQ",
            darken = true,
            thin = true,
            deblur = true,
            in4k = false
        )
        assertTrue(shaders.contains("Anime4K_Clamp_Highlights.glsl"))
        assertTrue(shaders.contains("Anime4K_Deblur_DoG.glsl"))
        assertTrue(shaders.contains("Anime4K_Darken_HQ.glsl"))
        assertTrue(shaders.contains("Anime4K_Thin_HQ.glsl"))
        assertTrue(shaders.contains("Anime4K_Upscale_CNN_x2_S.glsl"))

        // Visualizer style normalization & AppSettings persistence
        assertEquals(
            setOf("WAVE", "ONEUI_WAVE", "BARS", "RING", "BLOB", "GALAXY", "CUBOID", "PARTICLES", "OFF"),
            com.cmstudio.player.ui.music.MusicVisualizerCatalog.validIds
        )
        AppSettings.setMusicVisualizerStyle("oneui_wave")
        assertEquals("ONEUI_WAVE", AppSettings.musicVisualizerStyle.value)
        AppSettings.setMusicVisualizerStyle("galaxy")
        assertEquals("GALAXY", AppSettings.musicVisualizerStyle.value)
        AppSettings.setMusicVisualizerStyle("unknown_style")
        assertEquals("WAVE", AppSettings.musicVisualizerStyle.value)

        // Extended AppSettings controls & resets
        AppSettings.setAnime4kIn4k(false)
        assertFalse(AppSettings.anime4kIn4k.value)
        AppSettings.setThumbnailMode("PERCENT")
        AppSettings.setThumbnailPositionPct(42)
        assertEquals("PERCENT", AppSettings.thumbnailMode.value)
        assertEquals(42, AppSettings.thumbnailPositionPct.value)
        AppSettings.setTreeFlattenDepth(2)
        AppSettings.setDeleteFolderAllContents(true)
        AppSettings.setAutoScrollToLastPlayed(false)
        AppSettings.setPinchZoomSubtitles(false)
        assertEquals(2, AppSettings.treeFlattenDepth.value)
        assertTrue(AppSettings.deleteFolderAllContents.value)
        assertFalse(AppSettings.autoScrollToLastPlayed.value)
        assertFalse(AppSettings.pinchZoomSubtitles.value)

        // yt-dlp format selector & raw options
        assertEquals("bestaudio/best", com.cmstudio.player.ytdlp.YtdlpManager.buildYtdlFormatSelector(0, "AV1", true))
        val hdrSelector = com.cmstudio.player.ytdlp.YtdlpManager.buildYtdlFormatSelector(1080, "AV1", true)
        assertTrue(hdrSelector.contains("[vcodec^=av01]"))
        assertTrue(hdrSelector.contains("[dynamic_range!=SDR]"))
        assertTrue(hdrSelector.contains("[height<=1080]"))
        val rawYtdl = com.cmstudio.player.ytdlp.YtdlpManager.buildMpvRawYtdlOptions(
            userAgent = "CustomUA",
            allowPlaylist = false,
            writeSubs = true,
            writeAutoSubs = true,
            geoBypass = true,
            proxyUrl = "http://127.0.0.1:8080"
        )
        assertTrue(rawYtdl.contains("no-playlist="))
        assertTrue(rawYtdl.contains("write-subs="))
        assertTrue(rawYtdl.contains("write-auto-subs="))
        assertTrue(rawYtdl.contains("geo-bypass="))
        assertTrue(rawYtdl.contains("proxy=http://127.0.0.1:8080"))
    }

    @Test
    fun autoCropLuaScriptsCustomButtonsCookiesAndSelectiveMpvConf_workEndToEnd() {
        VerificationTestSupport.resetAppStateForTest()
        val tempRoot = java.nio.file.Files.createTempDirectory("mpvx_lua_test").toFile()

        // 1. AutoCropAnalyzer math & conservative IMAX guard
        val edges = com.cmstudio.player.player.AutoCropEdges(left = 0.0f, top = 0.125f, right = 0.0f, bottom = 0.125f)
        val nonCroppedImax = com.cmstudio.player.player.AutoCropEdges(left = 0.0f, top = 0.0f, right = 0.0f, bottom = 0.0f)
        assertEquals(null, com.cmstudio.player.player.AutoCropAnalyzer.combine(listOf(edges, edges, nonCroppedImax)))
        val combined = com.cmstudio.player.player.AutoCropAnalyzer.combine(listOf(edges, edges, edges))!!
        assertTrue(combined.hasCrop)
        assertEquals("1920x810+0+135", com.cmstudio.player.player.AutoCropAnalyzer.formatMpvVideoCrop(combined, 1920, 1080))
        assertTrue(com.cmstudio.player.player.AutoCropAnalyzer.computeNormalizedZoom(combined) > 1.3f)

        // 2. Lua scripts manager create / enable / stage / delete
        val scriptsDir = com.cmstudio.player.engine.MpvLuaScriptManager.scriptsDirFromRoot(tempRoot)
        val savedScript = com.cmstudio.player.engine.MpvLuaScriptManager.saveScriptInDir(
            scriptsDir,
            "my tool test",
            com.cmstudio.player.engine.MpvLuaScriptManager.STARTER_LUA_TEMPLATE
        )
        assertEquals("my_tool_test.lua", savedScript.name)
        AppSettings.setEnabledLuaScripts(setOf(savedScript.name))
        val listed = com.cmstudio.player.engine.MpvLuaScriptManager.listScriptsInDir(scriptsDir, AppSettings.enabledLuaScripts.value)
        assertTrue(listed.any { it.name == savedScript.name && it.enabled })
        val staged = com.cmstudio.player.engine.MpvLuaScriptManager.syncEnabledScriptsFromRoot(tempRoot, true, AppSettings.enabledLuaScripts.value)
        assertTrue(staged.any { it.endsWith("my_tool_test.lua") })
        assertTrue(com.cmstudio.player.engine.MpvLuaScriptManager.deleteScriptFromRoot(tempRoot, savedScript.name))
        tempRoot.deleteRecursively()

        // 3. Custom player command buttons validation & serialization
        assertEquals(null, com.cmstudio.player.ui.player.CustomPlayerButtonCatalog.parseCommandArgs("run /system/bin/sh"))
        assertEquals(null, com.cmstudio.player.ui.player.CustomPlayerButtonCatalog.parseCommandArgs("subprocess ls"))
        assertEquals(listOf("cycle", "deband"), com.cmstudio.player.ui.player.CustomPlayerButtonCatalog.parseCommandArgs("cycle deband"))
        val btn = com.cmstudio.player.ui.player.CustomPlayerButton(id = "b1", title = "Deband", commandText = "cycle deband", enabled = true)
        val encoded = com.cmstudio.player.ui.player.CustomPlayerButtonCatalog.serialize(listOf(btn))
        AppSettings.setCustomPlayerButtonsJson(encoded)
        val decoded = com.cmstudio.player.ui.player.CustomPlayerButtonCatalog.deserialize(AppSettings.customPlayerButtonsJson.value)
        assertEquals(1, decoded.size)
        assertEquals("Deband", decoded[0].title)

        // 4. Netscape cookie formatter
        val cookieTxt = com.cmstudio.player.ui.settings.NetscapeCookiesFormatter.buildCookiesTxt(
            "https://www.example.com/watch?v=1",
            "sessionid=abc123; csrf=xyz"
        )
        assertTrue(cookieTxt.contains("# Netscape HTTP Cookie File"))
        assertTrue(cookieTxt.contains(".example.com\tTRUE\t/\tTRUE\t2147483647\tsessionid\tabc123"))

        // 5. Selective mpv.conf group ownership
        AppSettings.setMpvConfEnabled(true)
        AppSettings.setMpvConfText("profile=gpu-hq\ndeband=yes\nsub-scale=1.2\n")
        assertTrue("profile" in AppSettings.getMpvConfOwnedOptions())
        assertTrue("deband" in AppSettings.getMpvConfOwnedOptions())
        AppSettings.setMpvConfPausedGroups(setOf("DECODER"))
        assertFalse("profile" in AppSettings.getMpvConfOwnedOptions())
        assertTrue("deband" in AppSettings.getMpvConfOwnedOptions())

        // 6. MediaTreeResolver flattenSegments
        val segs = com.cmstudio.player.ui.library.MediaTreeResolver.splitPathSegments("Movies/Anime/Show", "Show")
        assertEquals(listOf("Show"), com.cmstudio.player.ui.library.MediaTreeResolver.flattenSegments(segs, 2))
        assertEquals(listOf("Movies", "Anime", "Show"), com.cmstudio.player.ui.library.MediaTreeResolver.flattenSegments(segs, 0))
    }

    @Test
    fun playConsoleVitalsFixes_nonBlockingMpvSurfaceAndBoundedIoAndModernEdgeToEdge() {
        // 1. Bounded text & file readers reject oversized inputs cleanly instead of triggering OOM
        val smallBytes = "Hello MPVX UTF-8".toByteArray(Charsets.UTF_8)
        assertEquals(
            "Hello MPVX UTF-8",
            Utils.readTextBounded(java.io.ByteArrayInputStream(smallBytes), 2048)
        )

        val oversizedBytes = ByteArray(2049) { 'a'.code.toByte() }
        var threwOomGuard = false
        try {
            Utils.readTextBounded(java.io.ByteArrayInputStream(oversizedBytes), 1024)
        } catch (_: java.io.IOException) {
            threwOomGuard = true
        }
        assertTrue("Oversized text stream must throw IOException rather than exhausting heap", threwOomGuard)

        // 2. MpvEngineController never blocks the Android Main Thread in attach/detach/release
        val mpvSrc = VerificationTestSupport.readJavaFile("engine/MpvEngineController.kt")
        assertTrue(mpvSrc.contains("private fun detachSurfaceLocked"))
        assertTrue(mpvSrc.contains("private fun attachSurfaceLocked"))
        assertTrue(mpvSrc.contains("private fun releaseEngineLocked"))
        val detachSection = mpvSrc.substringAfter("fun detachSurface(").substringBefore("private fun detachSurfaceLocked")
        assertTrue("detachSurface must dispatch off Main Thread", detachSection.contains("isMainThread()") && detachSection.contains("engineExecutor.execute"))
        assertFalse("detachSurface Main Thread path must not use blocking nativeLock.withLock", detachSection.contains("nativeLock.withLock"))

        // 3. Modern Android 15+ edge-to-edge compliance across Activities & themes (zero deprecated bar colors / SHORT_EDGES)
        val homeSrc = VerificationTestSupport.readJavaFile("ui/ModernHomeActivity.kt")
        val playerSrc = VerificationTestSupport.readJavaFile("ui/player/ModernPlayerActivity.kt")
        val settingsSrc = VerificationTestSupport.readJavaFile("ui/settings/ModernSettingsActivity.kt")
        assertTrue(homeSrc.contains("enableEdgeToEdge("))
        assertTrue(playerSrc.contains("enableEdgeToEdge("))
        assertTrue(settingsSrc.contains("enableEdgeToEdge("))
        assertFalse(homeSrc.contains("setDecorFitsSystemWindows(window"))
        assertFalse(playerSrc.contains("setDecorFitsSystemWindows(window"))
        assertFalse(homeSrc.contains("SHORT_EDGES"))
        assertFalse(playerSrc.contains("SHORT_EDGES"))

        // 4. Play Store bundle configuration preserves in-app locales & pre-API 31 backup rules
        val manifestSrc = VerificationTestSupport.readMainFile("AndroidManifest.xml")
        assertTrue(manifestSrc.contains("android:fullBackupContent=\"@xml/backup_rules\""))
        assertTrue(manifestSrc.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
    }

    @Test
    fun dumpLogsPipeline_redactsSecretsParsesLogcatFormatsAndRoutesViewer() {
        val log = com.cmstudio.player.diagnostics.PlaybackDiagnosticsLog
        log.clear()
        log.info("MPV", "AUTH", "Loaded https://alice:s3cr3t@media.example.com/stream.mkv?token=abc123&apikey=xyz987")
        val entries = log.snapshotEntries()
        assertEquals(1, entries.size)
        val sanitized = entries.first().message
        assertFalse(sanitized.contains("s3cr3t"))
        assertFalse(sanitized.contains("abc123"))
        assertFalse(sanitized.contains("xyz987"))
        assertTrue(sanitized.contains("***"))

        // Multi-format logcat parser handles threadtime, MIUI slash, and classic time formats
        val sampleLogcat = """
            12-14 07:55:55.985  7600  7600 E mpv     : sample threadtime message
            07:55:56.100 7600/7647 W/AudioTrack: sample slash warning
            12-14 07:55:57.001 I/ExoPlayerImpl( 7600): sample classic info
        """.trimIndent()
        val parsed = log.parseProcessLogLines(sampleLogcat)
        assertEquals(3, parsed.size)
        assertEquals("ERROR", parsed[0].level)
        assertEquals("mpv", parsed[0].category)
        assertEquals("WARN", parsed[1].level)
        assertEquals("AudioTrack", parsed[1].category)
        assertEquals("INFO", parsed[2].level)
        assertEquals("ExoPlayerImpl", parsed[2].category)

        assertTrue(log.buildDumpFileName(0L).startsWith("mpvx_logs_"))
        assertTrue(log.buildDumpFileName(0L).endsWith(".txt"))

        val searchResults = com.cmstudio.player.ui.settings.DeepSettingsSearchIndex.search("dump logs")
        assertTrue(searchResults.any { it.page == com.cmstudio.player.ui.settings.SettingsDestinationPage.DUMP_LOGS })

        val dumpScreenSrc = VerificationTestSupport.readJavaFile("ui/settings/DumpLogsScreen.kt")
        assertTrue(dumpScreenSrc.contains("DumpLogsDetailScreen"))
        assertTrue(dumpScreenSrc.contains("ShareDiagnosticLogFile", ignoreCase = true))
        assertTrue(dumpScreenSrc.contains("CreateDocument(\"text/plain\")"))
    }
}
