package com.cmstudio.player.engine

import android.content.Context
import java.io.File

data class MpvUserScript(
    val name: String,
    val file: File,
    val sizeBytes: Long,
    val isJavascript: Boolean,
    val enabled: Boolean
)

/**
 * Manages user-authored `.lua` and `.js` scripts inside `filesDir/mpv/scripts` cleanly.
 */
object MpvLuaScriptManager {
    private val supportedExtensions = setOf("lua", "js")

    fun scriptsDir(context: Context): File =
        scriptsDirFromRoot(context.applicationContext.filesDir)

    fun scriptsDirFromRoot(filesDir: File): File =
        File(filesDir, "mpv/scripts").apply { mkdirs() }

    fun activeScriptsDir(context: Context): File =
        activeScriptsDirFromRoot(context.applicationContext.filesDir)

    fun activeScriptsDirFromRoot(filesDir: File): File =
        File(filesDir, "mpv/active_scripts").apply { mkdirs() }

    fun sanitizeScriptFileName(rawName: String, defaultExt: String = "lua"): String {
        val cleaned = rawName.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trimStart('.')
            .ifBlank { "custom_script" }
        val lower = cleaned.lowercase()
        return if (lower.endsWith(".lua") || lower.endsWith(".js")) cleaned
        else "$cleaned.${defaultExt.lowercase()}"
    }

    fun listScripts(context: Context, enabledSet: Set<String>): List<MpvUserScript> =
        listScriptsInDir(scriptsDir(context), enabledSet)

    fun listScriptsInDir(dir: File, enabledSet: Set<String>): List<MpvUserScript> {
        dir.mkdirs()
        return (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.extension.lowercase() in supportedExtensions }
            .sortedBy { it.name.lowercase() }
            .map { file ->
                MpvUserScript(
                    name = file.name,
                    file = file,
                    sizeBytes = file.length(),
                    isJavascript = file.extension.equals("js", ignoreCase = true),
                    enabled = file.name in enabledSet
                )
            }
    }

    fun readScript(context: Context, fileName: String): String {
        val safeName = sanitizeScriptFileName(fileName)
        val file = File(scriptsDir(context), safeName)
        return if (file.isFile) {
            runCatching { com.cmstudio.player.Utils.readFileTextBounded(file, 512 * 1024) }.getOrDefault("")
        } else ""
    }

    fun saveScript(context: Context, rawFileName: String, content: String): File =
        saveScriptInDir(scriptsDir(context), rawFileName, content)

    fun saveScriptInDir(dir: File, rawFileName: String, content: String): File {
        dir.mkdirs()
        val safeName = sanitizeScriptFileName(rawFileName)
        val out = File(dir, safeName)
        out.writeText(content)
        return out
    }

    fun deleteScript(context: Context, fileName: String): Boolean =
        deleteScriptFromRoot(context.applicationContext.filesDir, fileName)

    fun deleteScriptFromRoot(filesDir: File, fileName: String): Boolean {
        val safeName = sanitizeScriptFileName(fileName)
        val target = File(scriptsDirFromRoot(filesDir), safeName)
        val activeCopy = File(activeScriptsDirFromRoot(filesDir), safeName)
        runCatching { activeCopy.delete() }
        return !target.exists() || target.delete()
    }

    /**
     * Stages only enabled user scripts into `mpv/active_scripts` so disabled scripts
     * stay safely stored without executing in libmpv. Returns staged file paths.
     */
    fun syncEnabledScripts(
        context: Context,
        scriptsEnabled: Boolean,
        enabledSet: Set<String>
    ): List<String> = syncEnabledScriptsFromRoot(context.applicationContext.filesDir, scriptsEnabled, enabledSet)

    fun syncEnabledScriptsFromRoot(
        filesDir: File,
        scriptsEnabled: Boolean,
        enabledSet: Set<String>
    ): List<String> {
        val stageDir = activeScriptsDirFromRoot(filesDir)
        stageDir.listFiles()?.forEach { runCatching { it.delete() } }
        if (!scriptsEnabled || enabledSet.isEmpty()) return emptyList()

        val sourceDir = scriptsDirFromRoot(filesDir)
        val staged = mutableListOf<String>()
        enabledSet.sorted().forEach { name ->
            val safe = sanitizeScriptFileName(name)
            val src = File(sourceDir, safe)
            if (src.isFile && src.extension.lowercase() in supportedExtensions) {
                val dst = File(stageDir, src.name)
                runCatching {
                    src.copyTo(dst, overwrite = true)
                    staged += dst.absolutePath
                }
            }
        }
        return staged
    }

    const val STARTER_LUA_TEMPLATE: String =
        "-- MPVX Custom Lua Script\n" +
            "-- Runs inside libmpv when enabled in Settings -> Advanced -> Lua & JS Scripts\n" +
            "mp.register_event(\"file-loaded\", function()\n" +
            "    mp.osd_message(\"Custom script active\", 1.5)\n" +
            "end)\n"
}
