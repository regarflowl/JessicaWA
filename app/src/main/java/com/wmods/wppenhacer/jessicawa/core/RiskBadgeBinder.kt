package com.wmods.wppenhacer.jessicawa.core

import android.annotation.SuppressLint
import android.view.View
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceViewHolder
import com.wmods.wppenhacer.R

/**
 * Lightweight PreferenceGroupAdapter that binds a compact risk-tier badge on every preference row
 * without modifying individual upstream Preference subclasses.
 */
@SuppressLint("RestrictedApi")
class RiskBadgePreferenceAdapter(preferenceGroup: PreferenceGroup) :
    PreferenceGroupAdapter(preferenceGroup) {

    override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
        super.onBindViewHolder(holder, position)
        val preference = getItem(position)
        val badgeView = holder.findViewById(R.id.risk_badge) as? TextView ?: return

        if (preference == null || preference is PreferenceCategory || preference.key.isNullOrBlank()) {
            badgeView.visibility = View.GONE
            return
        }
        FeatureRiskRegistry.applyBadge(badgeView, preference.key, interactiveTooltip = true)
    }
}
