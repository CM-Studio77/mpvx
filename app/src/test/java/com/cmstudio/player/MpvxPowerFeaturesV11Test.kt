package com.cmstudio.player

import com.cmstudio.player.security.MpvxEncryptedBackupCrypto
import com.cmstudio.player.subtitle.SrtCueItem
import com.cmstudio.player.subtitle.SubtitleLearningAndBatchEngine
import com.cmstudio.player.syncplay.SyncplayProtocol
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.FolderPlaybackProfile
import com.cmstudio.player.ui.VocabFlashcard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MpvxPowerFeaturesV11Test {

    @Before
    fun setUp() {
        AppSettings.resetPreferencesOnly()
        AppSettings.clearVaultPin()
        AppSettings.clearDecoyVaultPin()
        AppSettings.clearVocabCards()
        AppSettings.setVaultUnlocked(unlocked = false, isDecoySession = false)
    }

    @After
    fun tearDown() {
        AppSettings.resetPreferencesOnly()
        AppSettings.clearVaultPin()
        AppSettings.clearDecoyVaultPin()
        AppSettings.clearVocabCards()
        AppSettings.setVaultUnlocked(unlocked = false, isDecoySession = false)
    }

    @Test
    fun encryptedBackupRoundTripAndTamperRejection() {
        val sampleJson = """{"version":4,"theme":"obsidian","crossfade":3}"""
        val encrypted = MpvxEncryptedBackupCrypto.encryptBackupJson(sampleJson, "my-secret-pass")

        assertTrue(MpvxEncryptedBackupCrypto.isEncryptedBackup(encrypted))
        assertFalse(MpvxEncryptedBackupCrypto.isEncryptedBackup(sampleJson))
        assertNotEquals(sampleJson, encrypted)
        assertFalse(encrypted.contains("obsidian"))

        val decrypted = MpvxEncryptedBackupCrypto.decryptBackupJson(encrypted, "my-secret-pass")
        assertEquals(sampleJson, decrypted)

        val wrongPass = MpvxEncryptedBackupCrypto.decryptBackupJson(encrypted, "wrong-password")
        assertNull(wrongPass)

        val corrupted = encrypted.replace('a', 'b')
        if (corrupted != encrypted) {
            assertNull(MpvxEncryptedBackupCrypto.decryptBackupJson(corrupted, "my-secret-pass"))
        }
    }

    @Test
    fun webDavTargetNormalizationAppendsBackupFilenameForDirectoryUrls() {
        val dirNormalized = MpvxEncryptedBackupCrypto.normalizeWebDavBackupTarget("https://cloud.example.com/dav/mpvx")
        assertTrue(dirNormalized.startsWith("https://cloud.example.com/dav/mpvx/"))
        assertTrue(dirNormalized.endsWith(".mpvxbackup"))

        val explicitNormalized = MpvxEncryptedBackupCrypto.normalizeWebDavBackupTarget(
            "https://cloud.example.com/dav/custom_backup.mpvxbackup"
        )
        assertEquals("https://cloud.example.com/dav/custom_backup.mpvxbackup", explicitNormalized)
    }

    @Test
    fun subtitleTokenizationAndSrtVttParsingWorkCleanly() {
        assertEquals("Hello", SubtitleLearningAndBatchEngine.cleanLookupWord("\"Hello,\""))
        assertEquals("don't", SubtitleLearningAndBatchEngine.cleanLookupWord("(don't!)"))
        assertEquals(
            listOf("don't", "amigo"),
            SubtitleLearningAndBatchEngine.extractTappableWords("<i>(don't!)</i> amigo?")
        )

        val words = SubtitleLearningAndBatchEngine.extractTappableWords("Wait — did you see that, amigo?")
        assertEquals(listOf("Wait", "did", "you", "see", "that", "amigo"), words)

        val sampleVtt = """
            WEBVTT

            1
            00:00:01.000 --> 00:00:03.500
            <i>Hello world!</i>

            00:00:04.200 --> 00:00:06.800
            Line one
            Line two
        """.trimIndent()

        val cues = SubtitleLearningAndBatchEngine.parseSrtOrVttCues(sampleVtt)
        assertEquals(2, cues.size)
        assertTrue(cues[0].timingLine.contains("00:00:01"))
        assertTrue(cues[1].text.contains("Line one"))

        val exportedSrt = SubtitleLearningAndBatchEngine.formatAsSrt(
            listOf(
                SrtCueItem(1, "00:00:01,000 --> 00:00:03,000", "Hola mundo"),
                SrtCueItem(2, "00:00:04,000 --> 00:00:06,000", "Segunda linea")
            )
        )
        assertTrue(exportedSrt.contains("1\n00:00:01,000 --> 00:00:03,000\nHola mundo"))
        assertTrue(exportedSrt.contains("2\n00:00:04,000 --> 00:00:06,000\nSegunda linea"))
    }

    @Test
    fun syncplayInviteUriAndChatProtocolRoundTrip() {
        val uri = SyncplayProtocol.buildInviteUri("syncplay.pl", 8999, "movie night #1")
        assertTrue(uri.startsWith("mpvx://syncplay"))

        val parsedInvite = SyncplayProtocol.parseInviteUri(uri)
        assertNotNull(parsedInvite)
        assertEquals("syncplay.pl", parsedInvite!!.host)
        assertEquals(8999, parsedInvite.port)
        assertEquals("movie night #1", parsedInvite.room)

        assertNull(SyncplayProtocol.parseInviteUri("https://example.com/other"))

        val chatPacket = SyncplayProtocol.buildChatJson("Popcorn ready!")
        assertTrue(chatPacket.contains("\"Chat\""))
        assertTrue(chatPacket.contains("Popcorn ready!"))

        val parsedChat = SyncplayProtocol.parseMessage("""{"Chat":{"username":"alex","message":"Let's go"}}""")
        val chat = requireNotNull(parsedChat?.chatMessage)
        assertEquals("alex", chat.sender)
        assertEquals("Let's go", chat.message)
    }

    @Test
    fun decoyVaultPinDistinguishesRealDecoyAndInvalidSessions() {
        AppSettings.setVaultPin("1234")
        AppSettings.setDecoyVaultPin("9876")
        assertTrue(AppSettings.hasDecoyVaultPin.value)

        // Rejects identical decoy PIN matching real PIN
        AppSettings.clearDecoyVaultPin()
        AppSettings.setDecoyVaultPin("1234")
        assertFalse(AppSettings.hasDecoyVaultPin.value)

        AppSettings.setDecoyVaultPin("9876")
        assertEquals("REAL", AppSettings.verifyVaultPinMode("1234"))
        assertEquals("DECOY", AppSettings.verifyVaultPinMode("9876"))
        assertEquals("INVALID", AppSettings.verifyVaultPinMode("0000"))

        AppSettings.setVaultUnlocked(unlocked = true, isDecoySession = true)
        assertTrue(AppSettings.isVaultUnlocked.value)
        assertTrue(AppSettings.vaultDecoySessionActive.value)

        AppSettings.setVaultUnlocked(unlocked = true, isDecoySession = false)
        assertFalse(AppSettings.vaultDecoySessionActive.value)
    }

    @Test
    fun folderProfilesVocabCardsAudiobookBookmarksAndCrossfadePersistAndReset() {
        val profile = FolderPlaybackProfile(
            folderId = "Movies_4K",
            decoderPriority = "HW_PLUS",
            speed = 1.25f,
            translateSubtitles = true,
            hdrPreset = "BT_2100_PQ"
        )
        AppSettings.setFolderProfile(profile)
        val resolved = AppSettings.resolveFolderProfileForMedia(
            rawPathOrUri = "/storage/emulated/0/Movies_4K/film.mkv",
            folderHint = "Movies_4K"
        )
        assertNotNull(resolved)
        assertEquals("HW_PLUS", resolved!!.decoderPriority)
        assertEquals(1.25f, resolved.speed, 0.001f)
        assertEquals(true, resolved.translateSubtitles)

        AppSettings.removeFolderProfile("Movies_4K")
        assertNull(AppSettings.resolveFolderProfileForMedia("/storage/emulated/0/Movies_4K/film.mkv", "Movies_4K"))

        AppSettings.addVocabCard(VocabFlashcard("serendipity", "happy accident", "en", "What serendipity!"))
        AppSettings.addVocabCard(VocabFlashcard("SERENDIPITY", "fortunate discovery", "en", "Updated context"))
        assertEquals(1, AppSettings.savedVocabCards.value.size)
        assertEquals("fortunate discovery", AppSettings.savedVocabCards.value.first().translation)

        AppSettings.removeVocabCard("serendipity", "en")
        assertTrue(AppSettings.savedVocabCards.value.isEmpty())

        AppSettings.addAudiobookBookmark("book_42", 185_000L, "Chapter 3 climax")
        assertEquals(1, AppSettings.audiobookBookmarks.value.size)
        val bmId = AppSettings.audiobookBookmarks.value.first().id
        assertEquals("Chapter 3 climax", AppSettings.audiobookBookmarks.value.first().note)
        AppSettings.removeAudiobookBookmark(bmId)
        assertTrue(AppSettings.audiobookBookmarks.value.isEmpty())

        AppSettings.setAudiobookSpeed("book_42", 4.5f)
        assertEquals(3.0f, AppSettings.getAudiobookSpeed("book_42"), 0.001f)
        AppSettings.setAudiobookSpeed("book_42", 1.5f)
        assertEquals(1.5f, AppSettings.getAudiobookSpeed("book_42"), 0.001f)

        AppSettings.setAudioCrossfadeSec(12)
        assertEquals(8, AppSettings.audioCrossfadeSec.value)
        AppSettings.setAudioCrossfadeSec(4)
        assertEquals(4, AppSettings.audioCrossfadeSec.value)
        AppSettings.resetAudioPreferences()
        assertEquals(0, AppSettings.audioCrossfadeSec.value)
    }
}
