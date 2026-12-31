package com.cmstudio.player.review

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.concurrent.TimeUnit

/**
 * Policy-compliant rating prompt scheduler (no review gating).
 * Shows the prompt only after genuine positive milestones during a crash-free session,
 * with strict cooldowns, a lifetime cap, and a permanent opt-out.
 */
object ReviewPromptManager {
    private const val PREFS_NAME = "mpvx_review_prompt"
    private const val KEY_FIRST_LAUNCH_MS = "first_launch_ms"
    private const val KEY_SUCCESS_PLAYBACKS = "success_playbacks"
    private const val KEY_LAST_PROMPT_MS = "last_prompt_ms"
    private const val KEY_LAST_PROMPT_ACTION = "last_prompt_action"
    private const val KEY_PROMPT_COUNT = "prompt_count"
    private const val KEY_NEVER_ASK = "never_ask"
    private const val KEY_LAST_PROMPTED_VERSION = "last_prompted_version"

    const val ACTION_NONE = "NONE"
    const val ACTION_LATER = "LATER"
    const val ACTION_RATED_FLOW = "RATED_FLOW"

    const val MIN_DAYS_SINCE_INSTALL = 3L
    const val MIN_SUCCESSFUL_PLAYBACKS = 6
    const val SNOOZE_COOLDOWN_DAYS = 14L
    const val RATED_FLOW_COOLDOWN_DAYS = 90L
    const val MAX_TOTAL_PROMPTS = 3

    data class Snapshot(
        val firstLaunchMs: Long,
        val successfulPlaybacks: Int,
        val lastPromptMs: Long,
        val lastPromptAction: String,
        val promptCount: Int,
        val neverAskAgain: Boolean,
        val lastPromptedVersionCode: Int
    )

    fun shouldShowPrompt(
        snapshot: Snapshot,
        nowMs: Long,
        currentVersionCode: Int,
        hadErrorOrCrashThisSession: Boolean
    ): Boolean {
        if (snapshot.neverAskAgain) return false
        if (hadErrorOrCrashThisSession) return false
        if (snapshot.promptCount >= MAX_TOTAL_PROMPTS) return false
        if (snapshot.firstLaunchMs <= 0L) return false

        val ageMs = nowMs - snapshot.firstLaunchMs
        if (ageMs < TimeUnit.DAYS.toMillis(MIN_DAYS_SINCE_INSTALL)) return false
        if (snapshot.successfulPlaybacks < MIN_SUCCESSFUL_PLAYBACKS) return false

        if (snapshot.lastPromptMs > 0L) {
            val elapsedMs = nowMs - snapshot.lastPromptMs
            val isNewMajorVersion = currentVersionCode > snapshot.lastPromptedVersionCode && snapshot.lastPromptedVersionCode > 0
            val requiredCooldownDays = when (snapshot.lastPromptAction) {
                ACTION_RATED_FLOW -> if (isNewMajorVersion) SNOOZE_COOLDOWN_DAYS else RATED_FLOW_COOLDOWN_DAYS
                else -> SNOOZE_COOLDOWN_DAYS
            }
            if (elapsedMs < TimeUnit.DAYS.toMillis(requiredCooldownDays)) return false
        }
        return true
    }

    fun recordLaunch(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_FIRST_LAUNCH_MS)) {
            prefs.edit().putLong(KEY_FIRST_LAUNCH_MS, nowMs).apply()
        }
    }

    fun recordSuccessfulPlayback(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = (prefs.getInt(KEY_SUCCESS_PLAYBACKS, 0) + 1).coerceAtMost(100_000)
        prefs.edit().putInt(KEY_SUCCESS_PLAYBACKS, next).apply()
    }

    fun readSnapshot(context: Context): Snapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return Snapshot(
            firstLaunchMs = prefs.getLong(KEY_FIRST_LAUNCH_MS, 0L),
            successfulPlaybacks = prefs.getInt(KEY_SUCCESS_PLAYBACKS, 0),
            lastPromptMs = prefs.getLong(KEY_LAST_PROMPT_MS, 0L),
            lastPromptAction = prefs.getString(KEY_LAST_PROMPT_ACTION, ACTION_NONE) ?: ACTION_NONE,
            promptCount = prefs.getInt(KEY_PROMPT_COUNT, 0),
            neverAskAgain = prefs.getBoolean(KEY_NEVER_ASK, false),
            lastPromptedVersionCode = prefs.getInt(KEY_LAST_PROMPTED_VERSION, 0)
        )
    }

    fun markPromptAction(
        context: Context,
        action: String,
        currentVersionCode: Int,
        neverAskAgain: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val count = prefs.getInt(KEY_PROMPT_COUNT, 0)
        prefs.edit()
            .putLong(KEY_LAST_PROMPT_MS, nowMs)
            .putString(KEY_LAST_PROMPT_ACTION, action)
            .putInt(KEY_PROMPT_COUNT, (count + 1).coerceAtMost(MAX_TOTAL_PROMPTS))
            .putInt(KEY_LAST_PROMPTED_VERSION, currentVersionCode)
            .putBoolean(KEY_NEVER_ASK, neverAskAgain || prefs.getBoolean(KEY_NEVER_ASK, false))
            .apply()
    }

    fun openPlayStoreListing(context: Context, packageName: String = "com.cmstudio.player"): Boolean {
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedMarket = runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)
        if (openedMarket) return true

        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(webIntent)
            true
        }.getOrDefault(false)
    }
}
