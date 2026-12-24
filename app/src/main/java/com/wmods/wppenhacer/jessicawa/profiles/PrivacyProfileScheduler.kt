package com.wmods.wppenhacer.jessicawa.profiles

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import java.util.Calendar

/**
 * Optional time-window auto-scheduler for JessicaWA Privacy Profiles
 * (e.g. auto-enable Focus Mode from 22:00 to 07:00, then restore Normal).
 */
object PrivacyProfileScheduler {

    private const val PREF_SCHED_ENABLED = "jessicawa_profile_sched_enabled"
    private const val PREF_SCHED_PROFILE_ID = "jessicawa_profile_sched_target"
    private const val PREF_SCHED_FALLBACK_ID = "jessicawa_profile_sched_fallback"
    private const val PREF_SCHED_START_HOUR = "jessicawa_profile_sched_start_h"
    private const val PREF_SCHED_START_MIN = "jessicawa_profile_sched_start_m"
    private const val PREF_SCHED_END_HOUR = "jessicawa_profile_sched_end_h"
    private const val PREF_SCHED_END_MIN = "jessicawa_profile_sched_end_m"

    private const val REQ_START = 4101
    private const val REQ_END = 4102

    const val ACTION_APPLY_SCHEDULED_PROFILE = "org.jessicawa.action.APPLY_SCHEDULED_PROFILE"
    const val EXTRA_PROFILE_ID = "profile_id"

    data class ScheduleConfig(
        val enabled: Boolean,
        val targetProfileId: String,
        val fallbackProfileId: String,
        val startHour: Int,
        val startMinute: Int,
        val endHour: Int,
        val endMinute: Int
    )

    fun loadConfig(context: Context): ScheduleConfig {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return ScheduleConfig(
            enabled = prefs.getBoolean(PREF_SCHED_ENABLED, false),
            targetProfileId = prefs.getString(PREF_SCHED_PROFILE_ID, PrivacyProfileManager.FOCUS_MODE.id)
                ?: PrivacyProfileManager.FOCUS_MODE.id,
            fallbackProfileId = prefs.getString(PREF_SCHED_FALLBACK_ID, PrivacyProfileManager.NORMAL.id)
                ?: PrivacyProfileManager.NORMAL.id,
            startHour = prefs.getInt(PREF_SCHED_START_HOUR, 22),
            startMinute = prefs.getInt(PREF_SCHED_START_MIN, 0),
            endHour = prefs.getInt(PREF_SCHED_END_HOUR, 7),
            endMinute = prefs.getInt(PREF_SCHED_END_MIN, 0)
        )
    }

    fun saveAndSchedule(context: Context, config: ScheduleConfig) {
        PreferenceManager.getDefaultSharedPreferences(context).edit {
            putBoolean(PREF_SCHED_ENABLED, config.enabled)
            putString(PREF_SCHED_PROFILE_ID, config.targetProfileId)
            putString(PREF_SCHED_FALLBACK_ID, config.fallbackProfileId)
            putInt(PREF_SCHED_START_HOUR, config.startHour.coerceIn(0, 23))
            putInt(PREF_SCHED_START_MIN, config.startMinute.coerceIn(0, 59))
            putInt(PREF_SCHED_END_HOUR, config.endHour.coerceIn(0, 23))
            putInt(PREF_SCHED_END_MIN, config.endMinute.coerceIn(0, 59))
        }
        if (config.enabled) {
            scheduleAlarms(context, config)
        } else {
            cancelAlarms(context)
        }
    }

    fun isInsideWindow(
        nowHour: Int,
        nowMinute: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Boolean {
        val nowTotal = nowHour * 60 + nowMinute
        val startTotal = startHour * 60 + startMinute
        val endTotal = endHour * 60 + endMinute
        if (startTotal == endTotal) return false
        return if (startTotal < endTotal) {
            nowTotal in startTotal until endTotal
        } else {
            nowTotal >= startTotal || nowTotal < endTotal
        }
    }

    fun scheduleAlarms(context: Context, config: ScheduleConfig = loadConfig(context)) {
        if (!config.enabled) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        scheduleSingle(
            context = context,
            alarmManager = alarmManager,
            requestCode = REQ_START,
            hour = config.startHour,
            minute = config.startMinute,
            profileId = config.targetProfileId
        )
        scheduleSingle(
            context = context,
            alarmManager = alarmManager,
            requestCode = REQ_END,
            hour = config.endHour,
            minute = config.endMinute,
            profileId = config.fallbackProfileId
        )
    }

    fun cancelAlarms(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildPendingIntent(context, REQ_START, PrivacyProfileManager.FOCUS_MODE.id))
        alarmManager.cancel(buildPendingIntent(context, REQ_END, PrivacyProfileManager.NORMAL.id))
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        hour: Int,
        minute: Int,
        profileId: String
    ) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val pi = buildPendingIntent(context, requestCode, profileId)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
    }

    private fun buildPendingIntent(context: Context, requestCode: Int, profileId: String): PendingIntent {
        val intent = Intent(context, PrivacyScheduleReceiver::class.java).apply {
            action = ACTION_APPLY_SCHEDULED_PROFILE
            putExtra(EXTRA_PROFILE_ID, profileId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class PrivacyScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != PrivacyProfileScheduler.ACTION_APPLY_SCHEDULED_PROFILE) return
        val profileId = intent.getStringExtra(PrivacyProfileScheduler.EXTRA_PROFILE_ID) ?: return
        PrivacyProfileManager.applyProfile(context, profileId)
        PrivacyProfileScheduler.scheduleAlarms(context)
    }
}
