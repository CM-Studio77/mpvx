package com.cmstudio.player.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

enum class OnboardingStepId {
    WELCOME,
    VIDEO_MEDIA,
    AUDIO_MEDIA,
    NOTIFICATIONS,
    READY
}

data class OnboardingStepSpec(
    val id: OnboardingStepId,
    val title: String,
    val shortLabel: String,
    val description: String,
    val isOptional: Boolean,
    val permissions: List<String>
)

/**
 * Pure-JVM testable persistence & step planning for the guided fresh-install
 * onboarding & permission wizard.
 */
object OnboardingPermissionsManager {
    private const val PREFS_NAME = "mpvx_onboarding"
    private const val KEY_COMPLETED_VERSION = "completed_version"
    const val CURRENT_ONBOARDING_VERSION = 1

    fun shouldShowOnboarding(
        completedVersion: Int,
        isExternalMediaLaunch: Boolean
    ): Boolean {
        if (isExternalMediaLaunch) return false
        return completedVersion < CURRENT_ONBOARDING_VERSION
    }

    fun isOnboardingCompleted(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_COMPLETED_VERSION, 0) >= CURRENT_ONBOARDING_VERSION
    }

    fun markOnboardingCompleted(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_COMPLETED_VERSION, CURRENT_ONBOARDING_VERSION).apply()
    }

    fun buildSteps(sdkInt: Int): List<OnboardingStepSpec> {
        val steps = mutableListOf(
            OnboardingStepSpec(
                id = OnboardingStepId.WELCOME,
                title = "Welcome to MPVX",
                shortLabel = "Start",
                description = "A quick guided setup prepares your videos, music, synced lyrics, and playback controls.",
                isOptional = false,
                permissions = emptyList()
            )
        )
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            val videoPerms = buildList {
                add(Manifest.permission.READ_MEDIA_VIDEO)
                if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                }
            }
            steps += OnboardingStepSpec(
                id = OnboardingStepId.VIDEO_MEDIA,
                title = "Video Library Access",
                shortLabel = "Videos",
                description = "Find and play 4K, HDR, MKV, and offline videos stored on your device instantly.",
                isOptional = false,
                permissions = videoPerms
            )
            steps += OnboardingStepSpec(
                id = OnboardingStepId.AUDIO_MEDIA,
                title = "Music & Lyrics Access",
                shortLabel = "Music",
                description = "Browse MP3, FLAC, and lossless songs with inline synced lyrics and gapless playback.",
                isOptional = true,
                permissions = listOf(Manifest.permission.READ_MEDIA_AUDIO)
            )
            steps += OnboardingStepSpec(
                id = OnboardingStepId.NOTIFICATIONS,
                title = "Playback & Downloads",
                shortLabel = "Alerts",
                description = "Show lock-screen media controls and live download progress without interrupting playback.",
                isOptional = true,
                permissions = listOf(Manifest.permission.POST_NOTIFICATIONS)
            )
        } else {
            steps += OnboardingStepSpec(
                id = OnboardingStepId.VIDEO_MEDIA,
                title = "Media Storage Access",
                shortLabel = "Storage",
                description = "Index videos, music, and local subtitles stored on your device for instant offline playback.",
                isOptional = false,
                permissions = listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            )
        }
        steps += OnboardingStepSpec(
            id = OnboardingStepId.READY,
            title = "You're All Set",
            shortLabel = "Ready",
            description = "Review your setup summary below. You can change any permission anytime in Android Settings.",
            isOptional = false,
            permissions = emptyList()
        )
        return steps
    }

    fun isStepGranted(context: Context, step: OnboardingStepSpec): Boolean {
        if (step.permissions.isEmpty()) return true
        return when (step.id) {
            OnboardingStepId.VIDEO_MEDIA -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val full = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_MEDIA_VIDEO
                    ) == PackageManager.PERMISSION_GRANTED
                    val partial = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                        ) == PackageManager.PERMISSION_GRANTED
                    full || partial
                } else {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                }
            }
            else -> step.permissions.all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    fun isStepLimited(context: Context, step: OnboardingStepSpec): Boolean {
        if (step.id != OnboardingStepId.VIDEO_MEDIA) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val full = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VIDEO
        ) == PackageManager.PERMISSION_GRANTED
        val partial = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ) == PackageManager.PERMISSION_GRANTED
        return !full && partial
    }
}
