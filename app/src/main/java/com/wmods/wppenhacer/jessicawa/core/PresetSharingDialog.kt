package com.wmods.wppenhacer.jessicawa.core

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.wmods.wppenhacer.R

/**
 * Dialog workflows for exporting and importing JessicaWA Preset Bundles (JSON file, QR code, or clipboard code).
 */
object PresetSharingDialog {

    fun showExportDialog(
        context: Context,
        onSaveJsonRequested: (suggestedFileName: String, jsonPayload: String) -> Unit
    ) {
        val dp = context.resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
        }

        val nameInput = EditText(context).apply {
            hint = context.getString(R.string.jessicawa_preset_name_hint)
            setText(context.getString(R.string.jessicawa_preset_default_name))
            setSingleLine(true)
        }
        val privacyCheck = CheckBox(context).apply {
            text = context.getString(R.string.jessicawa_preset_include_privacy)
            isChecked = true
        }
        val appearanceCheck = CheckBox(context).apply {
            text = context.getString(R.string.jessicawa_preset_include_appearance)
            isChecked = true
        }

        container.addView(nameInput)
        container.addView(privacyCheck)
        container.addView(appearanceCheck)

        fun buildPayloadOrToast(): Pair<String, String>? {
            val sections = buildSet {
                if (privacyCheck.isChecked) add(PresetConfigManager.Section.PRIVACY)
                if (appearanceCheck.isChecked) add(PresetConfigManager.Section.APPEARANCE)
            }
            if (sections.isEmpty()) {
                Toast.makeText(context, R.string.jessicawa_preset_empty_selection, Toast.LENGTH_SHORT).show()
                return null
            }
            val presetName = nameInput.text?.toString().orEmpty().trim()
                .ifEmpty { context.getString(R.string.jessicawa_preset_default_name) }
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val json = PresetConfigManager.exportToJson(prefs.all, presetName, sections)
            val safeFileName = presetName.replace(Regex("[^a-zA-Z0-9._-]+"), "_") + ".jessicawa.json"
            return safeFileName to json
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.jessicawa_preset_export)
            .setView(container)
            .setPositiveButton(R.string.jessicawa_preset_save_json) { _, _ ->
                val (fileName, json) = buildPayloadOrToast() ?: return@setPositiveButton
                onSaveJsonRequested(fileName, json)
            }
            .setNeutralButton(R.string.jessicawa_preset_show_qr) { _, _ ->
                val (_, json) = buildPayloadOrToast() ?: return@setNeutralButton
                showQrCodeDialog(context, json)
            }
            .setNegativeButton(R.string.jessicawa_preset_copy_code) { _, _ ->
                val (_, json) = buildPayloadOrToast() ?: return@setNegativeButton
                val qrCode = PresetConfigManager.encodeForQr(json)
                val count = PresetConfigManager.parseBundle(json).values.size
                copyToClipboard(context, qrCode)
                Toast.makeText(
                    context,
                    context.getString(R.string.jessicawa_preset_copied, count),
                    Toast.LENGTH_SHORT
                ).show()
            }
            .show()
    }

    fun showImportMethodDialog(
        context: Context,
        onPickJsonFileRequested: () -> Unit,
        onApplied: (Int) -> Unit
    ) {
        val options = arrayOf(
            context.getString(R.string.jessicawa_preset_import_file),
            context.getString(R.string.jessicawa_preset_import_paste)
        )
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.jessicawa_preset_import)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> onPickJsonFileRequested()
                    1 -> showPasteImportDialog(context, onApplied)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun confirmAndApplyRaw(context: Context, rawPayload: String, onApplied: (Int) -> Unit) {
        val bundle = runCatching { PresetConfigManager.parseBundle(rawPayload) }.getOrElse {
            Toast.makeText(context, R.string.jessicawa_preset_invalid, Toast.LENGTH_LONG).show()
            return
        }

        val sectionsLabel = bundle.sections.joinToString(", ") { it.id.replaceFirstChar(Char::uppercase) }
            .ifBlank { "General" }

        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.jessicawa_preset_confirm_import_title, bundle.name))
            .setMessage(
                context.getString(
                    R.string.jessicawa_preset_confirm_import_msg,
                    sectionsLabel,
                    bundle.values.size
                )
            )
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val prefs = PreferenceManager.getDefaultSharedPreferences(context)
                val appliedCount = PresetConfigManager.applyBundle(prefs, bundle)
                Toast.makeText(
                    context,
                    context.getString(R.string.jessicawa_preset_applied, appliedCount),
                    Toast.LENGTH_SHORT
                ).show()
                onApplied(appliedCount)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun readUriText(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    }.getOrNull()

    fun writeUriText(context: Context, uri: Uri, content: String): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
        true
    }.getOrDefault(false)

    private fun showQrCodeDialog(context: Context, jsonText: String) {
        val qrPayload = PresetConfigManager.encodeForQr(jsonText)
        if (qrPayload.length > PresetConfigManager.MAX_QR_PAYLOAD_LENGTH) {
            Toast.makeText(context, R.string.jessicawa_preset_qr_too_large, Toast.LENGTH_LONG).show()
            return
        }

        val fg = ContextCompat.getColor(context, R.color.obsidian_ink)
        val bg = ContextCompat.getColor(context, R.color.surface_color)
        val bitmap = runCatching {
            PresetQrGenerator.generateBitmap(qrPayload, sizePx = 640, foregroundColor = fg, backgroundColor = bg)
        }.getOrElse {
            Toast.makeText(context, R.string.jessicawa_preset_qr_too_large, Toast.LENGTH_LONG).show()
            return
        }

        val dp = context.resources.displayMetrics.density
        val imageView = ImageView(context).apply {
            setImageBitmap(bitmap)
            adjustViewBounds = true
            val padding = (20 * dp).toInt()
            setPadding(padding, padding, padding, (8 * dp).toInt())
        }
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(imageView)
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.jessicawa_preset_qr_title)
            .setView(wrapper)
            .setPositiveButton(R.string.jessicawa_preset_copy_code) { _, _ ->
                copyToClipboard(context, qrPayload)
                val count = PresetConfigManager.parseBundle(jsonText).values.size
                Toast.makeText(
                    context,
                    context.getString(R.string.jessicawa_preset_copied, count),
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNeutralButton(android.R.string.copy) { _, _ ->
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, qrPayload)
                }
                context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.jessicawa_preset_title)))
            }
            .setNegativeButton(android.R.string.ok, null)
            .show()
    }

    private fun showPasteImportDialog(context: Context, onApplied: (Int) -> Unit) {
        val dp = context.resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val input = EditText(context).apply {
            hint = context.getString(R.string.jessicawa_preset_paste_hint)
            minLines = 3
            maxLines = 8
        }
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
            addView(input)
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.jessicawa_preset_import_paste)
            .setView(wrapper)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                confirmAndApplyRaw(context, input.text?.toString().orEmpty(), onApplied)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("JessicaWA Preset", text))
    }
}
