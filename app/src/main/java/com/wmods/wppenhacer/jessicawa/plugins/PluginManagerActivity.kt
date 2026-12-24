package com.wmods.wppenhacer.jessicawa.plugins

import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.activities.base.BaseActivity
import java.util.concurrent.Executors

/**
 * Soft Sculptural Minimalism UI for managing installed `.jwaplugin` extensions
 * and browsing the remote GitHub `plugins.json` store.
 */
class PluginManagerActivity : BaseActivity() {

    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "JWA-PluginStoreIO").apply { isDaemon = true }
    }

    private val pickPluginLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                val plugin = PluginPackageLoader.loadFromZipStream(stream)
                PluginPackageLoader.savePlugin(this, plugin)
                Toast.makeText(
                    this,
                    getString(R.string.jessicawa_plugin_installed, plugin.manifest.name),
                    Toast.LENGTH_SHORT
                ).show()
                renderInstalledPlugins()
            }
        }.onFailure { err ->
            Toast.makeText(
                this,
                getString(R.string.jessicawa_plugin_install_failed, err.message.orEmpty()),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_plugin_manager)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.jessicawa_plugins_title)
        }

        findViewById<MaterialButton>(R.id.installLocalPluginBtn).setOnClickListener {
            pickPluginLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
        }

        findViewById<MaterialButton>(R.id.browseStoreBtn).setOnClickListener {
            showStoreUrlDialog()
        }

        renderInstalledPlugins()
    }

    private fun renderInstalledPlugins() {
        val container = findViewById<LinearLayout>(R.id.pluginListContainer)
        container.removeAllViews()
        val plugins = PluginPackageLoader.getAllPlugins(this)
        val dp = resources.displayMetrics.density

        for (plugin in plugins) {
            val card = MaterialCardView(this).apply {
                radius = resources.getDimension(R.dimen.radius_card)
                cardElevation = resources.getDimension(R.dimen.card_elevation_low)
                setCardBackgroundColor(getColor(R.color.surface_color))
                strokeWidth = 0
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * dp).toInt() }
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                val pad = (16 * dp).toInt()
                setPadding(pad, pad, pad, pad)
            }

            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(TextView(this).apply {
                text = "${plugin.manifest.name} v${plugin.manifest.version}"
                setTextColor(getColor(R.color.text_primary))
                textSize = 15f
            })
            info.addView(TextView(this).apply {
                val perms = plugin.manifest.permissions.joinToString(", ").ifBlank { "none" }
                text = "${plugin.manifest.author} • perms: $perms"
                setTextColor(getColor(R.color.text_secondary))
                textSize = 12f
            })

            val toggle = MaterialSwitch(this).apply {
                isChecked = plugin.enabled
                setOnCheckedChangeListener { _, checked ->
                    PluginPackageLoader.setPluginEnabled(this@PluginManagerActivity, plugin.manifest.id, checked)
                }
            }

            row.addView(info)
            row.addView(toggle)
            card.addView(row)
            if (!plugin.builtIn) {
                card.setOnLongClickListener {
                    MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.jessicawa_plugin_remove_title)
                        .setMessage(plugin.manifest.name)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            PluginPackageLoader.removePlugin(this, plugin.manifest.id)
                            renderInstalledPlugins()
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                    true
                }
            }
            container.addView(card)
        }
    }

    private fun showStoreUrlDialog() {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val input = EditText(this).apply {
            setText(PluginStoreClient.DEFAULT_REGISTRY_URL)
            setSingleLine(true)
        }
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
            addView(input)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.jessicawa_plugin_store_title)
            .setView(wrapper)
            .setPositiveButton(R.string.jessicawa_plugin_store_fetch) { _, _ ->
                val url = input.text?.toString().orEmpty().trim()
                if (url.isBlank()) return@setPositiveButton
                fetchAndShowStore(url)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun fetchAndShowStore(url: String) {
        ioExecutor.execute {
            val result = runCatching { PluginStoreClient.fetchRegistry(url) }
            runOnUiThread {
                result.onSuccess { entries ->
                    if (entries.isEmpty()) {
                        Toast.makeText(this, R.string.jessicawa_plugin_store_empty, Toast.LENGTH_SHORT).show()
                        return@onSuccess
                    }
                    val labels = entries.map { "${it.name} v${it.version} — ${it.author}" }.toTypedArray()
                    MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.jessicawa_plugin_store_title)
                        .setItems(labels) { _, idx ->
                            val chosen = entries[idx]
                            ioExecutor.execute {
                                val dl = runCatching { PluginStoreClient.downloadPlugin(chosen.downloadUrl) }
                                runOnUiThread {
                                    dl.onSuccess { plugin ->
                                        PluginPackageLoader.savePlugin(this, plugin)
                                        renderInstalledPlugins()
                                        Toast.makeText(
                                            this,
                                            getString(R.string.jessicawa_plugin_installed, plugin.manifest.name),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            this,
                                            getString(R.string.jessicawa_plugin_install_failed, err.message.orEmpty()),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }.onFailure { err ->
                    Toast.makeText(
                        this,
                        getString(R.string.jessicawa_plugin_store_error, err.message.orEmpty()),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
