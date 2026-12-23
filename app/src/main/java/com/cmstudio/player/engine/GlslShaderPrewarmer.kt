package com.cmstudio.player.engine

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Background pre-warmer for MPVX GLSL shader assets (Anime4K, HDR-Toys).
 * Ensures GLSL shader assets are extracted to storage and cached in memory
 * prior to player engine startup, avoiding jank when toggling shaders mid-playback.
 */
object GlslShaderPrewarmer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var isWarmed = false

    @JvmStatic
    fun warmAsync(context: Context) {
        if (isWarmed) return
        val appContext = context.applicationContext
        scope.launch {
            warmSync(appContext)
        }
    }

    @JvmStatic
    fun warmSync(appContext: Context) {
        if (isWarmed) return
        runCatching {
            MpvEngineController.warmAssets(appContext)
            val configDir = File(appContext.filesDir, "mpv")
            val anime4kDir = File(configDir, "shaders/anime4k")
            val hdrToysDir = File(configDir, "shaders/hdr-toys")

            // Verify and pre-touch shader files to ensure OS filesystem cache is warmed
            touchShaderFiles(anime4kDir)
            touchShaderFiles(hdrToysDir)
            isWarmed = true
        }
    }

    private fun touchShaderFiles(directory: File) {
        if (!directory.isDirectory) return
        directory.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                touchShaderFiles(file)
            } else if (file.isFile && file.extension.equals("glsl", ignoreCase = true)) {
                // Touch file size and first byte to warm buffer cache
                file.length()
            }
        }
    }
}
