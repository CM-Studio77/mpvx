package com.cmstudio.player

import android.Manifest
import com.cmstudio.player.ui.onboarding.OnboardingPermissionsManager
import com.cmstudio.player.ui.onboarding.OnboardingStepId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OnboardingAndStartupTest {

    @Test
    fun onboardingShownOnlyOnFreshInstallAndNeverBlocksExternalPlayback() {
        assertTrue(OnboardingPermissionsManager.shouldShowOnboarding(completedVersion = 0, isExternalMediaLaunch = false))
        assertFalse(OnboardingPermissionsManager.shouldShowOnboarding(completedVersion = 0, isExternalMediaLaunch = true))
        assertFalse(
            OnboardingPermissionsManager.shouldShowOnboarding(
                completedVersion = OnboardingPermissionsManager.CURRENT_ONBOARDING_VERSION,
                isExternalMediaLaunch = false
            )
        )
    }

    @Test
    fun buildStepsMatchesAndroidApiPermissionModel() {
        val api36 = OnboardingPermissionsManager.buildSteps(36)
        assertEquals(
            listOf(
                OnboardingStepId.WELCOME,
                OnboardingStepId.VIDEO_MEDIA,
                OnboardingStepId.AUDIO_MEDIA,
                OnboardingStepId.NOTIFICATIONS,
                OnboardingStepId.READY
            ),
            api36.map { it.id }
        )
        assertTrue(api36[1].permissions.contains(Manifest.permission.READ_MEDIA_VIDEO))
        assertTrue(api36[1].permissions.contains(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
        assertTrue(api36[2].isOptional)
        assertTrue(api36[3].isOptional)

        val api33 = OnboardingPermissionsManager.buildSteps(33)
        assertEquals(5, api33.size)
        assertFalse(api33[1].permissions.contains(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))

        val api30 = OnboardingPermissionsManager.buildSteps(30)
        assertEquals(
            listOf(OnboardingStepId.WELCOME, OnboardingStepId.VIDEO_MEDIA, OnboardingStepId.READY),
            api30.map { it.id }
        )
        assertEquals(listOf(Manifest.permission.READ_EXTERNAL_STORAGE), api30[1].permissions)
    }

    @Test
    fun mediaViewModelAndLibrarySuppressColdStartEmptyFlash() {
        val vmFile = listOf(
            File("src/main/java/com/cmstudio/player/ui/MediaViewModel.kt"),
            File("app/src/main/java/com/cmstudio/player/ui/MediaViewModel.kt")
        ).first { it.isFile }.readText()
        assertTrue(vmFile.contains("private val _isLoading = MutableStateFlow(true)"))
        assertTrue(vmFile.contains("_hasCompletedInitialLoad"))

        val libFile = listOf(
            File("src/main/java/com/cmstudio/player/ui/library/LibraryScreen.kt"),
            File("app/src/main/java/com/cmstudio/player/ui/library/LibraryScreen.kt")
        ).first { it.isFile }.readText()
        assertTrue(libFile.contains("isInitialHomeScan"))
        assertTrue(libFile.contains("Loading your videos..."))
        assertFalse(libFile.contains("\"No Local Videos Found\""))
    }
}
