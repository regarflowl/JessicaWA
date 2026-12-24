package com.wmods.wppenhacer.jessicawa.diagnostics

import android.content.Context
import android.os.Bundle
import com.wmods.wppenhacer.jessicawa.bridge.JessicaWABridgeProvider
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Thread-safe registry recording hook installation health (ACTIVE, FALLBACK, FAILED)
 * per feature inside the WhatsApp process, synced asynchronously to JessicaWA Manager.
 */
object HookHealthRegistry {

    enum class Status {
        ACTIVE,
        FALLBACK,
        FAILED
    }

    data class HookRecord(
        val featureName: String,
        val group: String,
        val status: Status,
        val reason: String = "",
        val durationMs: Long = 0L
    )

    data class Snapshot(
        val whatsAppVersion: String,
        val safeModeActive: Boolean,
        val updatedAt: Long,
        val records: List<HookRecord>
    ) {
        val activeCount: Int get() = records.count { it.status == Status.ACTIVE }
        val fallbackCount: Int get() = records.count { it.status == Status.FALLBACK }
        val failedCount: Int get() = records.count { it.status == Status.FAILED }
    }

    private val records = ConcurrentHashMap<String, HookRecord>()

    @Volatile
    private var whatsAppVersion: String = "unknown"

    @Volatile
    private var safeModeActive: Boolean = false

    private val syncExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "JWA-HookHealthSync").apply { isDaemon = true }
    }

    fun beginSession(version: String, safeMode: Boolean) {
        records.clear()
        whatsAppVersion = version.ifBlank { "unknown" }
        safeModeActive = safeMode
    }

    fun recordActive(featureName: String, group: String, durationMs: Long) {
        records[featureName] = HookRecord(featureName, group, Status.ACTIVE, "", durationMs)
    }

    fun recordFallback(featureName: String, group: String, reason: String, durationMs: Long = 0L) {
        records[featureName] = HookRecord(featureName, group, Status.FALLBACK, reason.take(180), durationMs)
    }

    fun recordFailed(featureName: String, group: String, error: Throwable?, durationMs: Long = 0L) {
        val reason = error?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }.orEmpty()
        records[featureName] = HookRecord(featureName, group, Status.FAILED, reason.take(220), durationMs)
    }

    fun inferGroup(featureClassName: String): String = when {
        featureClassName.contains(".privacy.") -> "Privacy"
        featureClassName.contains(".customization.") -> "Appearance"
        featureClassName.contains(".media.") -> "Media"
        featureClassName.contains(".jessicawa.") -> "JessicaWA"
        else -> "General"
    }

    fun snapshot(nowMs: Long = System.currentTimeMillis()): Snapshot = Snapshot(
        whatsAppVersion = whatsAppVersion,
        safeModeActive = safeModeActive,
        updatedAt = nowMs,
        records = records.values.sortedWith(compareBy<HookRecord> { it.status.ordinal }.reversed().thenBy { it.featureName })
    )

    fun serialize(snapshot: Snapshot = snapshot()): String {
        val arr = JSONArray()
        for (rec in snapshot.records) {
            arr.put(
                JSONObject()
                    .put("name", rec.featureName)
                    .put("group", rec.group)
                    .put("status", rec.status.name)
                    .put("reason", rec.reason)
                    .put("durationMs", rec.durationMs)
            )
        }
        return JSONObject()
            .put("waVersion", snapshot.whatsAppVersion)
            .put("safeMode", snapshot.safeModeActive)
            .put("updatedAt", snapshot.updatedAt)
            .put("records", arr)
            .toString()
    }

    fun deserialize(json: String?): Snapshot? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(json)
            val arr = root.optJSONArray("records") ?: JSONArray()
            val list = ArrayList<HookRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val status = runCatching { Status.valueOf(obj.optString("status", "ACTIVE")) }
                    .getOrDefault(Status.ACTIVE)
                list.add(
                    HookRecord(
                        featureName = obj.optString("name"),
                        group = obj.optString("group", "General"),
                        status = status,
                        reason = obj.optString("reason", ""),
                        durationMs = obj.optLong("durationMs", 0L)
                    )
                )
            }
            Snapshot(
                whatsAppVersion = root.optString("waVersion", "unknown"),
                safeModeActive = root.optBoolean("safeMode", false),
                updatedAt = root.optLong("updatedAt", 0L),
                records = list
            )
        }.getOrNull()
    }

    fun buildDiagnosticsReport(snapshot: Snapshot): String = buildString {
        appendLine("=== JessicaWA Hook Health Report ===")
        appendLine("WhatsApp Version: ${snapshot.whatsAppVersion}")
        appendLine("Safe Mode: ${if (snapshot.safeModeActive) "ENABLED" else "OFF"}")
        appendLine("Summary: ${snapshot.activeCount} Active | ${snapshot.fallbackCount} Fallback | ${snapshot.failedCount} Failed")
        appendLine()
        for (rec in snapshot.records) {
            val detail = if (rec.reason.isNotBlank()) " — ${rec.reason}" else ""
            appendLine("[${rec.status.name}] ${rec.featureName} (${rec.group}, ${rec.durationMs}ms)$detail")
        }
    }.trimEnd()

    fun syncToManagerAsync(context: Context) {
        val payload = serialize()
        val appCtx = context.applicationContext
        syncExecutor.execute {
            runCatching {
                val extras = Bundle().apply { putString(JessicaWABridgeProvider.KEY_PAYLOAD, payload) }
                appCtx.contentResolver.call(
                    JessicaWABridgeProvider.CONTENT_URI,
                    JessicaWABridgeProvider.METHOD_SYNC_HOOK_HEALTH,
                    null,
                    extras
                )
            }
        }
    }

    fun readFromManager(context: Context): Snapshot? {
        val prefs = context.getSharedPreferences(JessicaWABridgeProvider.PREFS_BRIDGE, Context.MODE_PRIVATE)
        val raw = prefs.getString("hook_health_json", null)
        return deserialize(raw)
    }
}
