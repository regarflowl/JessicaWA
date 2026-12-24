package com.wmods.wppenhacer.jessicawa.diagnostics

import android.content.Context
import android.os.Bundle
import androidx.core.content.edit
import com.wmods.wppenhacer.jessicawa.bridge.JessicaWABridgeProvider

/**
 * Anti-crash guard for the hooked WhatsApp process.
 * Automatically enters Safe Mode if 3 uncaught crashes occur within 60 seconds after module load.
 */
object CrashGuard {

    const val CRASH_THRESHOLD = 3
    const val CRASH_WINDOW_MS = 60_000L

    private const val PREFS_NAME = "jessicawa_crash_guard"
    private const val KEY_TIMESTAMPS = "crash_timestamps"
    private const val KEY_SAFE_MODE = "safe_mode_active"
    private const val KEY_LAST_REASON = "last_crash_reason"

    private val essentialSimpleNames = setOf(
        "PropsHook",
        "MinorFixes",
        "AntiWa"
    )

    data class EvaluationResult(
        val recentTimestamps: List<Long>,
        val shouldEnableSafeMode: Boolean
    )

    fun evaluateCrashWindow(
        existingTimestamps: List<Long>,
        nowMs: Long,
        threshold: Int = CRASH_THRESHOLD,
        windowMs: Long = CRASH_WINDOW_MS
    ): EvaluationResult {
        val recent = existingTimestamps
            .filter { nowMs - it in 0..windowMs }
            .plus(nowMs)
            .takeLast(threshold)
        return EvaluationResult(
            recentTimestamps = recent,
            shouldEnableSafeMode = recent.size >= threshold
        )
    }

    fun isEssentialFeature(featureSimpleName: String): Boolean =
        featureSimpleName in essentialSimpleNames

    fun isSafeModeActive(context: Context): Boolean {
        val local = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SAFE_MODE, false)
        if (local) return true

        // Also check Manager override (e.g. if user cleared/toggled Safe Mode in Manager UI).
        return runCatching {
            val result = context.contentResolver.call(
                JessicaWABridgeProvider.CONTENT_URI,
                JessicaWABridgeProvider.METHOD_GET_SAFE_MODE,
                null,
                null
            )
            result?.getBoolean(JessicaWABridgeProvider.KEY_SAFE_MODE, false) ?: false
        }.getOrDefault(false)
    }

    fun onUncaughtCrash(context: Context, throwable: Throwable, nowMs: Long = System.currentTimeMillis()) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existing = prefs.getString(KEY_TIMESTAMPS, "")
                .orEmpty()
                .split(",")
                .mapNotNull { it.trim().toLongOrNull() }

            val eval = evaluateCrashWindow(existing, nowMs)
            val reason = "${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}".take(200)
            prefs.edit(commit = true) {
                putString(KEY_TIMESTAMPS, eval.recentTimestamps.joinToString(","))
                putString(KEY_LAST_REASON, reason)
                if (eval.shouldEnableSafeMode) {
                    putBoolean(KEY_SAFE_MODE, true)
                }
            }

            if (eval.shouldEnableSafeMode) {
                val extras = Bundle().apply {
                    putBoolean(JessicaWABridgeProvider.KEY_SAFE_MODE, true)
                    putString(JessicaWABridgeProvider.KEY_REASON, reason)
                }
                context.contentResolver.call(
                    JessicaWABridgeProvider.CONTENT_URI,
                    JessicaWABridgeProvider.METHOD_SET_SAFE_MODE,
                    null,
                    extras
                )
            }
        }
    }

    fun clearSafeModeInManager(context: Context) {
        context.getSharedPreferences(JessicaWABridgeProvider.PREFS_BRIDGE, Context.MODE_PRIVATE).edit {
            putBoolean(JessicaWABridgeProvider.KEY_SAFE_MODE, false)
            putString(JessicaWABridgeProvider.KEY_REASON, "")
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_SAFE_MODE, false)
            putString(KEY_TIMESTAMPS, "")
        }
    }
}
