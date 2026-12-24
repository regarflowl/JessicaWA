package com.wmods.wppenhacer.jessicawa.ai

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.activities.base.BaseActivity

/**
 * Soft Sculptural Minimalism settings screen for BYOK AI Companion.
 * Saves user API keys strictly in EncryptedSharedPreferences.
 */
class AiSettingsActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ai_settings)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.jessicawa_ai_title)
        }

        val current = AiConfigStore.load(this)
        val enableSwitch = findViewById<MaterialSwitch>(R.id.aiEnableSwitch)
        val providerSpinner = findViewById<Spinner>(R.id.aiProviderSpinner)
        val baseUrlInput = findViewById<EditText>(R.id.aiBaseUrlInput)
        val modelInput = findViewById<EditText>(R.id.aiModelInput)
        val apiKeyInput = findViewById<EditText>(R.id.aiApiKeyInput)

        enableSwitch.isChecked = current.enabled
        baseUrlInput.setText(current.baseUrl)
        modelInput.setText(current.model)
        apiKeyInput.setText(current.apiKey)

        val providers = AiConfigStore.Provider.entries
        providerSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            providers.map { it.displayName }
        )
        var initialSelection = true
        providerSpinner.setSelection(providers.indexOf(current.provider).coerceAtLeast(0))
        providerSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (initialSelection) {
                    initialSelection = false
                    return
                }
                val chosen = providers[position]
                baseUrlInput.setText(chosen.defaultBaseUrl)
                modelInput.setText(chosen.defaultModel)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        findViewById<MaterialButton>(R.id.aiSaveBtn).setOnClickListener {
            val provider = providers[providerSpinner.selectedItemPosition]
            val config = AiConfigStore.AiConfig(
                enabled = enableSwitch.isChecked,
                provider = provider,
                baseUrl = baseUrlInput.text?.toString().orEmpty().ifBlank { provider.defaultBaseUrl },
                model = modelInput.text?.toString().orEmpty().ifBlank { provider.defaultModel },
                apiKey = apiKeyInput.text?.toString().orEmpty()
            )
            AiConfigStore.save(this, config)
            Toast.makeText(this, R.string.jessicawa_ai_saved, Toast.LENGTH_SHORT).show()
        }

        findViewById<MaterialButton>(R.id.aiClearKeyBtn).setOnClickListener {
            AiConfigStore.clearApiKey(this)
            apiKeyInput.setText("")
            enableSwitch.isChecked = false
            Toast.makeText(this, R.string.jessicawa_ai_cleared, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
