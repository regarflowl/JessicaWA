package com.wmods.wppenhacer.jessicawa.core

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.wmods.wppenhacer.R

/**
 * Registry mapping preference keys to account-safety risk tiers (SAFE, MODERATE, HIGH_RISK).
 * Uses existing Soft Sculptural Minimalism semantic color tokens from colors.xml.
 */
object FeatureRiskRegistry {

    enum class RiskTier(
        val label: String,
        @ColorRes val textColorRes: Int,
        @ColorRes val backgroundColorRes: Int,
        val searchTokens: List<String>
    ) {
        SAFE(
            label = "SAFE",
            textColorRes = R.color.status_active,
            backgroundColorRes = R.color.status_active_tint,
            searchTokens = listOf("safe", "aman", "low risk", "risk:safe")
        ),
        MODERATE(
            label = "MODERATE",
            textColorRes = R.color.status_warning,
            backgroundColorRes = R.color.status_warning_tint,
            searchTokens = listOf("moderate", "sedang", "medium risk", "risk:moderate")
        ),
        HIGH_RISK(
            label = "HIGH RISK",
            textColorRes = R.color.status_inactive,
            backgroundColorRes = R.color.status_inactive_tint,
            searchTokens = listOf("high", "high risk", "high_risk", "berisiko", "ban risk", "risk:high")
        )
    }

    data class RiskMeta(
        val tier: RiskTier,
        val reason: String
    )

    private val highRiskEntries: Map<String, String> = mapOf(
        "bootloader_spoofer_custom" to "Modifies Play Integrity / attestation signals; misuse may trigger account flags.",
        "bypass_version_check" to "Runs hooks on unverified WhatsApp builds where obfuscation changes can break behavior.",
        "disable_expiration" to "Forces outdated WhatsApp versions to stay active beyond server support windows.",
        "antiwa" to "Alters anti-tamper / telemetry checks; aggressive blocking can be detected.",
        "tasker" to "Automates incoming/outgoing message broadcasts; high-frequency automation risks spam flags.",
        "chatlimit" to "Bypasses WhatsApp chat/message limits enforced on client and server.",
        "sharelimit" to "Bypasses forward/share recipient limits monitored for spam prevention.",
        "pinnedlimit" to "Overrides the maximum pinned chat count synced with WhatsApp servers.",
        "sendlimit" to "Removes media/message send limits that WhatsApp monitors for abuse.",
        "hidereceipt" to "Suppresses delivery receipts at protocol level; may cause sync anomalies.",
        "hidereceipt_unknown" to "Suppresses delivery receipts for unknown contacts at protocol level.",
        "always_online" to "Continuously sends presence heartbeats to keep the account online.",
        "call_privacy" to "Intercepts and rejects incoming call signaling packets.",
        "call_type" to "Overrides call rejection signaling protocol.",
        "dndmode" to "Blocks WhatsApp network/message handling while active."
    )

    private val moderateRiskEntries: Map<String, String> = mapOf(
        "hideread" to "Withholds read receipts (blue ticks) until manually triggered.",
        "hideread_group" to "Withholds group read receipts.",
        "freezelastseen" to "Suppresses presence updates to freeze Last Seen timestamp.",
        "ghostmode" to "Combines multiple receipt/presence suppression hooks.",
        "ghostmode_t" to "Suppresses typing indicator packets.",
        "ghostmode_r" to "Suppresses audio recording indicator packets.",
        "hidestatusview" to "Blocks status viewed receipts from being sent.",
        "hideonceseen" to "Prevents View Once opened receipts from being sent.",
        "hideaudioseen" to "Prevents Voice Note played receipts from being sent.",
        "viewonce" to "Overrides View Once expiration behavior locally.",
        "antirevoke" to "Intercepts incoming message revocation packets and preserves content locally.",
        "antirevokestatus" to "Intercepts status revocation packets locally.",
        "deleted_message_capture" to "Stores revoked message snapshots in a local database.",
        "showeditmessage" to "Captures and displays prior versions of edited messages.",
        "downloadviewonce" to "Saves View Once media locally; use responsibly.",
        "downloadstatus" to "Saves status media locally.",
        "blueonreply" to "Delays read receipt transmission until a reply is sent.",
        "seentick" to "Sends manual read receipts on demand.",
        "custom_privacy_type" to "Applies per-contact receipt/presence overrides.",
        "lockedchats_enhancer" to "Hooks locked chat visibility and authentication flow.",
        "toast_viewed_message" to "Monitors receipt database insertions for viewed notifications.",
        "toast_viewed_status" to "Monitors status view receipts for notifications.",
        "call_recording_enable" to "Captures call audio streams locally; verify local privacy laws.",
        "typearchive" to "Modifies archived chat visibility behavior."
    )

    private const val DEFAULT_SAFE_REASON =
        "Local UI, appearance, or utility setting with minimal account ban risk."

    fun resolve(key: String?): RiskMeta {
        if (key.isNullOrBlank()) {
            return RiskMeta(RiskTier.SAFE, DEFAULT_SAFE_REASON)
        }
        highRiskEntries[key]?.let { return RiskMeta(RiskTier.HIGH_RISK, it) }
        moderateRiskEntries[key]?.let { return RiskMeta(RiskTier.MODERATE, it) }
        return RiskMeta(RiskTier.SAFE, DEFAULT_SAFE_REASON)
    }

    fun applyBadge(badgeView: TextView, key: String?, interactiveTooltip: Boolean = true) {
        if (key.isNullOrBlank()) {
            badgeView.visibility = View.GONE
            return
        }
        val meta = resolve(key)
        applyBadge(badgeView, meta, interactiveTooltip)
    }

    fun applyBadge(badgeView: TextView, meta: RiskMeta, interactiveTooltip: Boolean = true) {
        val context = badgeView.context
        badgeView.visibility = View.VISIBLE
        badgeView.text = meta.tier.label
        badgeView.setTextColor(ContextCompat.getColor(context, meta.tier.textColorRes))

        val pillRadius = context.resources.getDimension(R.dimen.radius_pill)
        val background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = pillRadius
            setColor(ContextCompat.getColor(context, meta.tier.backgroundColorRes))
        }
        badgeView.background = background
        badgeView.contentDescription = "${meta.tier.label}: ${meta.reason}"

        if (interactiveTooltip) {
            badgeView.isClickable = true
            badgeView.isFocusable = false
            badgeView.setOnClickListener {
                showRiskTooltip(context, meta)
            }
        } else {
            badgeView.setOnClickListener(null)
            badgeView.isClickable = false
        }
    }

    private fun showRiskTooltip(context: Context, meta: RiskMeta) {
        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.jessicawa_risk_dialog_title, meta.tier.label))
            .setMessage(meta.reason)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }
}
