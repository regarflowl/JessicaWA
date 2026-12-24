package com.wmods.wppenhacer.jessicawa.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wmods.wppenhacer.BuildConfig
import java.util.concurrent.Executors

/**
 * Local AlarmManager dispatcher for JessicaWA scheduled messages.
 * Enforces anti-spam rate limiting before sending broadcast to the WhatsApp module hook.
 */
object MessageSchedulerDispatcher {

    const val ACTION_DISPATCH_SCHEDULED = "org.jessicawa.action.DISPATCH_SCHEDULED_MESSAGE"
    const val ACTION_WPP_SEND_MESSAGE = "${BuildConfig.APPLICATION_ID}.JWA_SEND_MESSAGE"
    const val EXTRA_MESSAGE_ID = "scheduled_message_id"
    const val EXTRA_NUMBER = "number"
    const val EXTRA_MESSAGE = "message"

    private const val MIN_INTERVAL_BETWEEN_SENDS_MS = 5_000L

    @Volatile
    private var lastDispatchedAtMs = 0L

    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "JWA-SchedulerIO").apply { isDaemon = true }
    }

    fun schedule(context: Context, entity: ScheduledMessageEntity) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = buildPendingIntent(context, entity.id)
        val triggerAt = entity.scheduledAtMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
    }

    fun cancel(context: Context, id: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildPendingIntent(context, id))
    }

    fun dispatchNow(context: Context, messageId: Long) {
        val appCtx = context.applicationContext
        ioExecutor.execute {
            val dao = AutomationDatabase.getInstance(appCtx).scheduledMessageDao()
            val item = dao.getById(messageId) ?: return@execute
            if (item.status != ScheduledMessageEntity.STATUS_PENDING) return@execute

            val now = System.currentTimeMillis()
            val elapsed = now - lastDispatchedAtMs
            if (elapsed in 0 until MIN_INTERVAL_BETWEEN_SENDS_MS) {
                runCatching { Thread.sleep(MIN_INTERVAL_BETWEEN_SENDS_MS - elapsed) }
            }
            lastDispatchedAtMs = System.currentTimeMillis()

            val digits = item.targetNumber.replace(Regex("\\D"), "")
            if (digits.isBlank() || item.messageText.isBlank()) {
                dao.updateStatus(item.id, ScheduledMessageEntity.STATUS_FAILED)
                return@execute
            }

            val sendIntent = Intent(ACTION_WPP_SEND_MESSAGE).apply {
                putExtra(EXTRA_NUMBER, digits)
                putExtra(EXTRA_MESSAGE, item.messageText)
            }
            appCtx.sendBroadcast(sendIntent)
            dao.updateStatus(item.id, ScheduledMessageEntity.STATUS_SENT)
        }
    }

    private fun buildPendingIntent(context: Context, id: Long): PendingIntent {
        val intent = Intent(context, ScheduledMessageReceiver::class.java).apply {
            action = ACTION_DISPATCH_SCHEDULED
            putExtra(EXTRA_MESSAGE_ID, id)
        }
        return PendingIntent.getBroadcast(
            context,
            (50_000 + (id % 10_000)).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class ScheduledMessageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != MessageSchedulerDispatcher.ACTION_DISPATCH_SCHEDULED) return
        val id = intent.getLongExtra(MessageSchedulerDispatcher.EXTRA_MESSAGE_ID, -1L)
        if (id > 0L) {
            MessageSchedulerDispatcher.dispatchNow(context, id)
        }
    }
}
