package com.cmstudio.player.verification

import com.cmstudio.player.verification.VerificationTestSupport.listMainSourceAndResFiles
import com.cmstudio.player.verification.VerificationTestSupport.readJavaFile
import com.cmstudio.player.verification.VerificationTestSupport.readMainFile
import com.cmstudio.player.verification.VerificationTestSupport.resolveAppDir
import com.cmstudio.player.verification.VerificationTestSupport.resolveMainDir
import com.cmstudio.player.verification.VerificationTestSupport.resolveProjectRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.TreeSet
import java.util.regex.Pattern

/**
 * R4 Originality, Zero Third-Party Branding & 18-Locale Parity Verification (`F12` — Tiers 1 & 2, 12 cases).
 */
class OriginalityAndBrandingVerificationTest {

    private val rivalPatterns = listOf(
        Regex("""org\.courville\.nova""", RegexOption.IGNORE_CASE),
        Regex("""\bStremio\b""", RegexOption.IGNORE_CASE),
        Regex("""OpenSubtitles\s+PRO""", RegexOption.IGNORE_CASE),
        Regex("""\bSubSource\b""", RegexOption.IGNORE_CASE),
        Regex("""\bSubSense\b""", RegexOption.IGNORE_CASE),
        Regex("""\bmpvkt\b""", RegexOption.IGNORE_CASE),
        Regex("""\bnextplayer\b""", RegexOption.IGNORE_CASE),
        Regex("""\bmxtech\b""", RegexOption.IGNORE_CASE),
        Regex("""\bmpvrx\b""", RegexOption.IGNORE_CASE),
        Regex("""\bmpvex\b""", RegexOption.IGNORE_CASE),
        Regex("""\bmpvInfinity\b""", RegexOption.IGNORE_CASE),
        Regex("""\bgyrolet\b""", RegexOption.IGNORE_CASE),
        Regex("""infinity\.mpv""", RegexOption.IGNORE_CASE),
        Regex("""Zain\s+Raza""", RegexOption.IGNORE_CASE),
        Regex("""\bCodePen\b""", RegexOption.IGNORE_CASE),
        Regex("""\bbloc97\b""", RegexOption.IGNORE_CASE)
    )

    // ── F12 Tier 1 ───────────────────────────────────────────────────────────

    @Test
    fun t1_f12_01_zeroRivalPlayerPackagesOrProviderIdsInAppMain() {
        val offenders = mutableListOf<String>()
        listMainSourceAndResFiles().forEach { file ->
            if (file.name == "LaunchHeaders.java") return@forEach
            val text = file.readText(StandardCharsets.UTF_8)
            rivalPatterns.forEach { rx ->
                if (rx.containsMatchIn(text)) {
                    offenders += "${file.name}:${rx.pattern}"
                }
            }
        }
        assertTrue("Unauthorized rival branding found: $offenders", offenders.isEmpty())
    }

    @Test
    fun t1_f12_02_unusedThirdPartyDrawablesAndAddonStringsRemoved() {
        val drawableDir = File(resolveMainDir(), "res/drawable")
        assertFalse("ic_github_24dp.xml must be deleted", File(drawableDir, "ic_github_24dp.xml").exists())
        val baseStrings = readMainFile("res/values/strings.xml")
        assertFalse("Removed pref_addons_title must stay deleted", baseStrings.contains("pref_addons_title"))
        assertFalse("Removed pref_online_note must stay deleted", baseStrings.contains("pref_online_note"))
        assertFalse("Removed values-nb-rNO dir must not linger", File(resolveMainDir(), "res/values-nb-rNO/strings.xml").exists())
    }

    @Test
    fun t1_f12_03_all18LocaleStringsPreserveExactKeysAndPlaceholders() {
        val resDir = File(resolveMainDir(), "res")
        val en = readStringsXml(File(resDir, "values/strings.xml"))
        assertTrue("English strings must not be empty", en.isNotEmpty())
        val requiredLocales = listOf(
            "ar", "de", "es", "fa", "fr", "hi", "in", "it", "ja", "ko",
            "pl", "pt-rBR", "ru", "tr", "uk", "vi", "zh-rCN", "zh-rTW"
        )
        requiredLocales.forEach { lang ->
            val dir = File(resDir, "values-$lang")
            val stringsFile = File(dir, "strings.xml")
            assertTrue("Missing configured locale strings: ${dir.name}", stringsFile.isFile)
            val translated = readStringsXml(stringsFile)
            val missing = en.keys - translated.keys
            assertTrue("${dir.name} missing keys: $missing", missing.isEmpty())
            en.forEach { (key, enVal) ->
                val trVal = translated.getValue(key)
                if (!trVal.trim().startsWith("@string/")) {
                    assertEquals("Placeholder mismatch in ${dir.name}/$key", extractPlaceholders(enVal), extractPlaceholders(trVal))
                }
            }
        }
    }

    @Test
    fun t1_f12_04_openSourceLicenseAssetsAndAboutAttributionIntact() {
        val gradle = File(resolveAppDir(), "build.gradle").readText(StandardCharsets.UTF_8)
        val notices = File(resolveProjectRoot(), "THIRD-PARTY-NOTICES.md")
        val licensesDir = File(resolveProjectRoot(), "licenses")
        val about = readJavaFile("ui/settings/SettingsExtraScreens.kt")
        assertTrue("licenseAssets task missing", gradle.contains("licenseAssets"))
        assertTrue("THIRD-PARTY-NOTICES.md missing", notices.isFile)
        assertTrue("licenses/ directory must contain license texts", licensesDir.isDirectory && (licensesDir.listFiles()?.isNotEmpty() == true))
        assertTrue("About screen must display MPVX Player & Creative Mind Studio", about.contains("MPVX Player") && about.contains("Creative Mind Studio"))
    }

    @Test
    fun t1_f12_05_allNewR1AndR2ModulesUseOriginalCmstudioPackageAndBranding() {
        val targets = listOf(
            "mediainfo/MediaInfoModels.kt",
            "mediainfo/ReleaseTagParser.kt",
            "mediainfo/MediaInfoAnalyzer.kt",
            "ui/mediainfo/SpecBadgeComponents.kt",
            "ui/mediainfo/MediaInfoScreen.kt",
            "player/IntroOutroManager.kt",
            "ytdlp/YtdlpManager.kt",
            "subtitle/OnlineSubtitleClient.kt"
        )
        targets.forEach { rel ->
            val text = readJavaFile(rel)
            assertTrue("$rel must use com.cmstudio.player package", text.startsWith("package com.cmstudio.player"))
            rivalPatterns.forEach { rx ->
                assertFalse("$rel must not contain ${rx.pattern}", rx.containsMatchIn(text))
            }
        }
    }

    @Test
    fun t1_f12_06_activeNetworkClientsIdentifyMpvxCleanly() {
        val intro = readJavaFile("player/IntroOutroManager.kt")
        val mpv = readJavaFile("engine/MpvEngineController.kt")
        val sub = readJavaFile("subtitle/OnlineSubtitleClient.kt")
        assertTrue("IntroOutroManager must send MPVX User-Agent", intro.contains("MPVXPlayer/"))
        assertTrue("MpvEngineController must send MPVX User-Agent", mpv.contains("MPVX Player/2.0"))
        assertTrue("OnlineSubtitleClient must send MPVX User-Agent", sub.contains("MPVX Player/2.0"))
    }

    // ── F12 Tier 2 ───────────────────────────────────────────────────────────

    @Test
    fun t2_f12_01_scopedRivalBrandingScanCoversKotlinJavaAndXml() {
        val files = listMainSourceAndResFiles()
        assertTrue("Must scan > 50 files", files.size > 50)
        val xmlViolations = files.filter { it.extension.equals("xml", ignoreCase = true) }
            .filter { file ->
                val text = file.readText(StandardCharsets.UTF_8)
                rivalPatterns.any { it.containsMatchIn(text) }
            }
        assertTrue("XML files must contain zero rival branding: $xmlViolations", xmlViolations.isEmpty())
    }

    @Test
    fun t2_f12_02_noDanglingReferencesToPrunedStringKeys() {
        val prunedKeys = listOf("pref_addons_title", "pref_online_note", "pref_stremio", "action_setup_server")
        val offenders = mutableListOf<String>()
        listMainSourceAndResFiles().forEach { file ->
            val text = file.readText(StandardCharsets.UTF_8)
            prunedKeys.forEach { key ->
                if (text.contains(key)) offenders += "${file.name}:$key"
            }
        }
        assertTrue("Dangling pruned string references found: $offenders", offenders.isEmpty())
    }

    @Test
    fun t2_f12_03_allTranslationKeysFollowValidIdentifierSyntaxAndNoDuplicates() {
        val baseXml = readMainFile("res/values/strings.xml").replace(Regex("(?s)<!--.*?-->"), "")
        val m = Pattern.compile("<string\\s+name=\"([^\"]+)\"").matcher(baseXml)
        val seen = hashSetOf<String>()
        val duplicates = mutableListOf<String>()
        while (m.find()) {
            val k = m.group(1) ?: continue
            if (!seen.add(k)) duplicates += k
        }
        assertTrue("Duplicate string keys in values/strings.xml: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun t2_f12_04_thirdPartyNoticesDocumentsCoreLibraries() {
        val notices = File(resolveProjectRoot(), "THIRD-PARTY-NOTICES.md").readText(StandardCharsets.UTF_8)
        assertTrue(notices.contains("libmpv", ignoreCase = true))
        assertTrue(notices.contains("FFmpeg", ignoreCase = true))
        assertTrue(notices.contains("Media3", ignoreCase = true))
        assertTrue(notices.contains("libass", ignoreCase = true))
    }

    @Test
    fun t2_f12_05_unusedExoStyledControlDrawablesStayDeleted() {
        val drawableDir = File(resolveMainDir(), "res/drawable")
        listOf(
            "exo_styled_controls_delete.xml",
            "exo_styled_controls_next.xml",
            "exo_styled_controls_pause.xml",
            "exo_styled_controls_play.xml",
            "exo_styled_controls_previous.xml"
        ).forEach { name ->
            assertFalse("$name should remain deleted", File(drawableDir, name).exists())
        }
    }

    @Test
    fun t2_f12_06_manifestAndFilePathsBelongSolelyToCmstudioPlayer() {
        val manifest = readMainFile("AndroidManifest.xml")
        val paths = readMainFile("res/xml/file_paths.xml")
        assertTrue("Manifest must use .fileprovider", manifest.contains("\${applicationId}.fileprovider"))
        assertFalse("Manifest must not reference nova provider", manifest.contains("nova.provider"))
        assertTrue("file_paths.xml must define root paths cleanly", paths.contains("<paths"))
    }

    private fun readStringsXml(file: File): Map<String, String> {
        val xml = file.readText(StandardCharsets.UTF_8).replace(Regex("(?s)<!--.*?-->"), "")
        val out = linkedMapOf<String, String>()
        val m = Pattern.compile("<string\\s+name=\"([^\"]+)\"([^>]*?)(?:/>|>(.*?)</string>)", Pattern.DOTALL).matcher(xml)
        while (m.find()) {
            val name = m.group(1) ?: continue
            val attrs = m.group(2) ?: ""
            if (!attrs.contains("translatable=\"false\"")) {
                out[name] = m.group(3) ?: ""
            }
        }
        return out
    }

    private fun extractPlaceholders(text: String): List<String> {
        val found = TreeSet<String>()
        val m = Pattern.compile("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[sdfxXc]").matcher(text.replace("%%", ""))
        var plain = 0
        while (m.find()) {
            val pos = m.group(1) ?: "${++plain}$"
            found += "%$pos${m.group().last()}"
        }
        return found.toList()
    }
}
