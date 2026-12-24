package com.wmods.wppenhacer.jessicawa.profiles

import android.content.Context
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.wmods.wppenhacer.R

/**
 * Dialog for configuring optional auto-schedule window for JessicaWA Privacy Profiles.
 */
object PrivacyScheduleDialog {

    fun show(context: Context, onSaved: () -> Unit = {}) {
        val config = PrivacyProfileScheduler.loadConfig(context)
        val dp = context.resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
        }

        val enableCheck = CheckBox(context).apply {
            text = context.getString(R.string.jessicawa_profile_schedule_enable)
            isChecked = config.enabled
        }

        val profiles = PrivacyProfileManager.BUILT_IN_PROFILES.filterNot { it.id == PrivacyProfileManager.NORMAL.id }
        val profileSpinner = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                profiles.map { it.name }
            )
            val idx = profiles.indexOfFirst { it.id == config.targetProfileId }.coerceAtLeast(0)
            setSelection(idx)
        }

        val windowLabel = TextView(context).apply {
            text = context.getString(R.string.jessicawa_profile_schedule_window_hint)
            setPadding(0, (10 * dp).toInt(), 0, (4 * dp).toInt())
        }

        val startInput = EditText(context).apply {
            hint = "22:00"
            setText(String.format("%02d:%02d", config.startHour, config.startMinute))
            setSingleLine(true)
        }
        val endInput = EditText(context).apply {
            hint = "07:00"
            setText(String.format("%02d:%02d", config.endHour, config.endMinute))
            setSingleLine(true)
        }

        container.addView(enableCheck)
        container.addView(profileSpinner)
        container.addView(windowLabel)
        container.addView(startInput)
        container.addView(endInput)

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.jessicawa_profile_schedule_title)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val (sh, sm) = parseTime(startInput.text?.toString().orEmpty(), 22, 0)
                val (eh, em) = parseTime(endInput.text?.toString().orEmpty(), 7, 0)
                val selected = profiles.getOrElse(profileSpinner.selectedItemPosition) {
                    PrivacyProfileManager.FOCUS_MODE
                }
                PrivacyProfileScheduler.saveAndSchedule(
                    context,
                    PrivacyProfileScheduler.ScheduleConfig(
                        enabled = enableCheck.isChecked,
                        targetProfileId = selected.id,
                        fallbackProfileId = PrivacyProfileManager.NORMAL.id,
                        startHour = sh,
                        startMinute = sm,
                        endHour = eh,
                        endMinute = em
                    )
                )
                Toast.makeText(context, R.string.jessicawa_profile_schedule_saved, Toast.LENGTH_SHORT).show()
                onSaved()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun parseTime(raw: String, defH: Int, defM: Int): Pair<Int, Int> {
        val parts = raw.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: defH
        val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: defM
        return h to m
    }
}
