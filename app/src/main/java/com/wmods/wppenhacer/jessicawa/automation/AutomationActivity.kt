package com.wmods.wppenhacer.jessicawa.automation

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.activities.base.BaseActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Manager UI for JessicaWA Phase 2B:
 * Message Scheduler (Room DB), Rule-Based Auto-Reply, and Smart Media Organizer.
 */
class AutomationActivity : BaseActivity() {

    private val dbExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "JWA-AutoUiIO").apply { isDaemon = true }
    }
    private val timeFormat = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_automation)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.jessicawa_automation_title)
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)

        val smartMediaSwitch = findViewById<MaterialSwitch>(R.id.smartMediaSwitch)
        smartMediaSwitch.isChecked = prefs.getBoolean(SmartMediaOrganizer.PREF_SMART_MEDIA_ORGANIZER, false)
        smartMediaSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.edit { putBoolean(SmartMediaOrganizer.PREF_SMART_MEDIA_ORGANIZER, checked) }
        }

        val autoReplySwitch = findViewById<MaterialSwitch>(R.id.autoReplySwitch)
        autoReplySwitch.isChecked = prefs.getBoolean(AutoReplyEngine.PREF_AUTOREPLY_ENABLED, false)
        autoReplySwitch.setOnCheckedChangeListener { _, checked ->
            prefs.edit { putBoolean(AutoReplyEngine.PREF_AUTOREPLY_ENABLED, checked) }
        }

        findViewById<MaterialButton>(R.id.addScheduledBtn).setOnClickListener { showAddScheduleDialog() }
        findViewById<MaterialButton>(R.id.addAutoReplyRuleBtn).setOnClickListener { showAddRuleDialog() }

        refreshScheduledList()
        refreshAutoReplyList()
    }

    private fun refreshScheduledList() {
        val container = findViewById<LinearLayout>(R.id.scheduledListContainer)
        dbExecutor.execute {
            val items = AutomationDatabase.getInstance(this).scheduledMessageDao().getAll()
            runOnUiThread {
                container.removeAllViews()
                if (items.isEmpty()) {
                    container.addView(TextView(this).apply {
                        text = getString(R.string.jessicawa_scheduler_empty)
                        setTextColor(getColor(R.color.text_secondary))
                        textSize = 13f
                    })
                    return@runOnUiThread
                }
                for (item in items) {
                    val row = TextView(this).apply {
                        val whenStr = timeFormat.format(Date(item.scheduledAtMillis))
                        text = "[${item.status}] ${item.targetLabel.ifBlank { item.targetNumber }} • $whenStr\n${item.messageText}"
                        setTextColor(getColor(R.color.text_primary))
                        textSize = 13f
                        setPadding(0, 10, 0, 10)
                        setOnClickListener {
                            if (item.status == ScheduledMessageEntity.STATUS_PENDING) {
                                MaterialAlertDialogBuilder(this@AutomationActivity)
                                    .setTitle(R.string.jessicawa_scheduler_cancel_title)
                                    .setMessage(item.messageText)
                                    .setPositiveButton(android.R.string.ok) { _, _ ->
                                        MessageSchedulerDispatcher.cancel(this@AutomationActivity, item.id)
                                        dbExecutor.execute {
                                            AutomationDatabase.getInstance(this@AutomationActivity)
                                                .scheduledMessageDao()
                                                .updateStatus(item.id, ScheduledMessageEntity.STATUS_CANCELLED)
                                            refreshScheduledList()
                                        }
                                    }
                                    .setNegativeButton(android.R.string.cancel, null)
                                    .show()
                            }
                        }
                    }
                    container.addView(row)
                }
            }
        }
    }

    private fun refreshAutoReplyList() {
        val container = findViewById<LinearLayout>(R.id.autoReplyListContainer)
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val rules = AutoReplyEngine.parseRules(prefs.getString(AutoReplyEngine.PREF_AUTOREPLY_RULES_JSON, null))
        container.removeAllViews()
        if (rules.isEmpty()) {
            container.addView(TextView(this).apply {
                text = getString(R.string.jessicawa_autoreply_empty)
                setTextColor(getColor(R.color.text_secondary))
                textSize = 13f
            })
            return
        }
        for (rule in rules) {
            container.addView(TextView(this).apply {
                text = "[${rule.matchType.name} • ${rule.scope.name}] \"${rule.pattern}\" → \"${rule.replyText}\" (${rule.cooldownSeconds}s)"
                setTextColor(getColor(R.color.text_primary))
                textSize = 13f
                setPadding(0, 10, 0, 10)
                setOnClickListener {
                    MaterialAlertDialogBuilder(this@AutomationActivity)
                        .setTitle(R.string.jessicawa_autoreply_delete_title)
                        .setMessage(rule.pattern)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            val updated = rules.filterNot { it.id == rule.id }
                            prefs.edit {
                                putString(
                                    AutoReplyEngine.PREF_AUTOREPLY_RULES_JSON,
                                    AutoReplyEngine.serializeRules(updated)
                                )
                            }
                            refreshAutoReplyList()
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }
            })
        }
    }

    private fun showAddScheduleDialog() {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
        }
        val numberInput = EditText(this).apply {
            hint = getString(R.string.jessicawa_scheduler_number_hint)
            setSingleLine(true)
        }
        val msgInput = EditText(this).apply {
            hint = getString(R.string.jessicawa_scheduler_message_hint)
        }
        val delayMinInput = EditText(this).apply {
            hint = getString(R.string.jessicawa_scheduler_delay_hint)
            setText("5")
            setSingleLine(true)
        }
        layout.addView(numberInput)
        layout.addView(msgInput)
        layout.addView(delayMinInput)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.jessicawa_scheduler_add)
            .setView(layout)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val number = numberInput.text?.toString().orEmpty().replace(Regex("\\D"), "")
                val message = msgInput.text?.toString().orEmpty().trim()
                val delayMin = delayMinInput.text?.toString()?.toLongOrNull()?.coerceAtLeast(1L) ?: 5L
                if (number.isBlank() || message.isBlank()) {
                    Toast.makeText(this, R.string.jessicawa_scheduler_invalid, Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val scheduledAt = System.currentTimeMillis() + delayMin * 60_000L
                val entity = ScheduledMessageEntity(
                    targetNumber = number,
                    targetLabel = number,
                    messageText = message,
                    scheduledAtMillis = scheduledAt
                )
                dbExecutor.execute {
                    val id = AutomationDatabase.getInstance(this).scheduledMessageDao().insert(entity)
                    MessageSchedulerDispatcher.schedule(this, entity.copy(id = id))
                    refreshScheduledList()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showAddRuleDialog() {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
        }
        val patternInput = EditText(this).apply {
            hint = getString(R.string.jessicawa_autoreply_pattern_hint)
            setSingleLine(true)
        }
        val replyInput = EditText(this).apply {
            hint = getString(R.string.jessicawa_autoreply_reply_hint)
        }
        val matchSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@AutomationActivity,
                android.R.layout.simple_spinner_dropdown_item,
                AutoReplyEngine.MatchType.entries.map { it.name }
            )
            setSelection(1) // CONTAINS
        }
        val scopeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@AutomationActivity,
                android.R.layout.simple_spinner_dropdown_item,
                AutoReplyEngine.TargetScope.entries.map { it.name }
            )
            setSelection(1) // CONTACTS_ONLY
        }
        layout.addView(patternInput)
        layout.addView(replyInput)
        layout.addView(matchSpinner)
        layout.addView(scopeSpinner)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.jessicawa_autoreply_add)
            .setView(layout)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val pattern = patternInput.text?.toString().orEmpty().trim()
                val reply = replyInput.text?.toString().orEmpty().trim()
                if (pattern.isBlank() || reply.isBlank()) return@setPositiveButton
                val prefs = PreferenceManager.getDefaultSharedPreferences(this)
                val existing = AutoReplyEngine.parseRules(
                    prefs.getString(AutoReplyEngine.PREF_AUTOREPLY_RULES_JSON, null)
                )
                val newRule = AutoReplyEngine.AutoReplyRule(
                    id = UUID.randomUUID().toString().take(8),
                    enabled = true,
                    pattern = pattern,
                    matchType = AutoReplyEngine.MatchType.entries[matchSpinner.selectedItemPosition],
                    replyText = reply,
                    scope = AutoReplyEngine.TargetScope.entries[scopeSpinner.selectedItemPosition],
                    cooldownSeconds = 120
                )
                prefs.edit {
                    putString(
                        AutoReplyEngine.PREF_AUTOREPLY_RULES_JSON,
                        AutoReplyEngine.serializeRules(existing + newRule)
                    )
                }
                refreshAutoReplyList()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
