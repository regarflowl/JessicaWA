package com.wmods.wppenhacer.jessicawa.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.activities.base.BaseActivity

/**
 * Diagnostics screen showing per-feature Xposed hook status (ACTIVE / FALLBACK / FAILED)
 * and Crash Guard Safe Mode recovery controls, styled in Soft Sculptural Minimalism.
 */
class HookHealthActivity : BaseActivity() {

    private var currentSnapshot: HookHealthRegistry.Snapshot? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_hook_health)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.jessicawa_hook_health_title)
        }

        findViewById<MaterialButton>(R.id.copyReportBtn).setOnClickListener {
            val snap = currentSnapshot ?: return@setOnClickListener
            val report = HookHealthRegistry.buildDiagnosticsReport(snap)
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("JessicaWA Hook Health", report))
            Toast.makeText(this, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
        }

        findViewById<MaterialButton>(R.id.resetSafeModeBtn).setOnClickListener {
            CrashGuard.clearSafeModeInManager(this)
            Toast.makeText(this, R.string.jessicawa_safe_mode_cleared, Toast.LENGTH_SHORT).show()
            renderSnapshot()
        }

        renderSnapshot()
    }

    private fun renderSnapshot() {
        val snap = HookHealthRegistry.readFromManager(this)
        currentSnapshot = snap

        val safeModeBanner = findViewById<MaterialCardView>(R.id.safeModeBanner)
        val summaryText = findViewById<TextView>(R.id.hookHealthSummary)
        val versionText = findViewById<TextView>(R.id.hookHealthVersion)
        val emptyView = findViewById<TextView>(R.id.hookHealthEmpty)
        val recycler = findViewById<RecyclerView>(R.id.hookHealthList)

        if (snap == null || snap.records.isEmpty()) {
            safeModeBanner.visibility = View.GONE
            versionText.text = getString(R.string.jessicawa_hook_health_no_data)
            summaryText.text = ""
            emptyView.visibility = View.VISIBLE
            recycler.visibility = View.GONE
            return
        }

        safeModeBanner.visibility = if (snap.safeModeActive) View.VISIBLE else View.GONE
        versionText.text = getString(R.string.jessicawa_hook_health_version, snap.whatsAppVersion)
        summaryText.text = getString(
            R.string.jessicawa_hook_health_counts,
            snap.activeCount,
            snap.fallbackCount,
            snap.failedCount
        )
        emptyView.visibility = View.GONE
        recycler.visibility = View.VISIBLE
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = HookHealthAdapter(snap.records)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private class HookHealthAdapter(
        private val items: List<HookHealthRegistry.HookRecord>
    ) : RecyclerView.Adapter<HookHealthAdapter.VH>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_hook_health, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])
        override fun getItemCount(): Int = items.size

        class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val title: TextView = itemView.findViewById(R.id.hookName)
            private val meta: TextView = itemView.findViewById(R.id.hookMeta)
            private val reason: TextView = itemView.findViewById(R.id.hookReason)
            private val badge: TextView = itemView.findViewById(R.id.hookStatusBadge)

            fun bind(record: HookHealthRegistry.HookRecord) {
                val ctx = itemView.context
                title.text = record.featureName
                meta.text = "${record.group} • ${record.durationMs}ms"

                if (record.reason.isNotBlank()) {
                    reason.text = record.reason
                    reason.visibility = View.VISIBLE
                } else {
                    reason.visibility = View.GONE
                }

                val (fgRes, bgRes) = when (record.status) {
                    HookHealthRegistry.Status.ACTIVE -> R.color.status_active to R.color.status_active_tint
                    HookHealthRegistry.Status.FALLBACK -> R.color.status_warning to R.color.status_warning_tint
                    HookHealthRegistry.Status.FAILED -> R.color.status_inactive to R.color.status_inactive_tint
                }
                badge.text = record.status.name
                badge.setTextColor(ContextCompat.getColor(ctx, fgRes))
                badge.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = ctx.resources.getDimension(R.dimen.radius_pill)
                    setColor(ContextCompat.getColor(ctx, bgRes))
                }
            }
        }
    }
}
