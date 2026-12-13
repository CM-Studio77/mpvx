package com.cmstudio.player.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

data class VulkanSupportReport(
    val supported: Boolean,
    val apiLevelOk: Boolean,
    val openGlEsOk: Boolean,
    val vulkan13FeaturePresent: Boolean,
    val summary: String
)

/**
 * Checks device eligibility for libmpv's Vulkan (`androidvk`) backend.
 * Requires Android 13+ (API 33), OpenGL ES 3.1+, and Vulkan 1.3 hardware support.
 */
object VulkanCapabilities {
    private const val MIN_OPEN_GL_ES_VERSION = 0x00030001
    private const val MIN_VULKAN_1_3_VERSION = 0x00403000

    fun isDeviceSupported(context: Context): Boolean = inspect(context).supported

    fun inspect(context: Context): VulkanSupportReport {
        val apiOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        if (!apiOk) {
            return VulkanSupportReport(
                supported = false,
                apiLevelOk = false,
                openGlEsOk = false,
                vulkan13FeaturePresent = false,
                summary = "Requires Android 13+ (API 33); using OpenGL ES"
            )
        }
        return runCatching {
            val pm = context.packageManager
            val configInfo = pm.systemAvailableFeatures.firstOrNull { it.name == null }
            val glesVersion = configInfo?.reqGlEsVersion ?: 0
            val glesOk = glesVersion >= MIN_OPEN_GL_ES_VERSION
            val vk13 = pm.hasSystemFeature(
                PackageManager.FEATURE_VULKAN_HARDWARE_VERSION,
                MIN_VULKAN_1_3_VERSION
            )
            val supported = glesOk && vk13
            val summary = when {
                supported -> "Vulkan 1.3 hardware detected (auto-falls back to OpenGL on init errors)"
                !glesOk -> "OpenGL ES 3.1+ required; using OpenGL ES"
                else -> "Vulkan 1.3 hardware feature unavailable on this GPU; using OpenGL ES"
            }
            VulkanSupportReport(
                supported = supported,
                apiLevelOk = true,
                openGlEsOk = glesOk,
                vulkan13FeaturePresent = vk13,
                summary = summary
            )
        }.getOrElse {
            VulkanSupportReport(
                supported = false,
                apiLevelOk = apiOk,
                openGlEsOk = false,
                vulkan13FeaturePresent = false,
                summary = "Unable to query Vulkan capabilities; using OpenGL ES"
            )
        }
    }
}
