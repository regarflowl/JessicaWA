package com.wmods.wppenhacer.activities

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
import androidx.core.app.ActivityOptionsCompat
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.navigation.NavigationBarView
import com.waseemsabir.betterypermissionhelper.BatteryPermissionHelper
import com.wmods.wppenhacer.App
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.activities.base.BaseActivity
import com.wmods.wppenhacer.adapter.MainPagerAdapter
import com.wmods.wppenhacer.databinding.ActivityMainBinding
import com.wmods.wppenhacer.ui.fragments.GeneralFragment
import com.wmods.wppenhacer.ui.fragments.HomeFragment
import com.wmods.wppenhacer.ui.fragments.base.BasePreferenceFragment
import com.wmods.wppenhacer.utils.FilePicker
import java.io.File
import kotlin.math.abs

class MainActivity : BaseActivity() {
    private lateinit var binding: ActivityMainBinding
    private val batteryPermissionHelper = BatteryPermissionHelper.getInstance()
    private var pendingScrollToPreference: String? = null
    private var pendingScrollToFragment = -1
    private var pendingParentKey: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        App.changeLanguage(this)
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        binding.viewPager.adapter = MainPagerAdapter(this)
        val pageCount = binding.viewPager.adapter?.itemCount ?: 5
        binding.viewPager.offscreenPageLimit = (pageCount - 1).coerceAtLeast(1)
        (binding.viewPager.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView)?.apply {
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            setItemViewCacheSize(pageCount)
            isNestedScrollingEnabled = true
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        if (!prefs.getBoolean("call_recording_enable", false)) {
            binding.navView.menu.findItem(R.id.navigation_recordings).isVisible = false
        }

        binding.navView.setOnItemSelectedListener(NavigationBarView.OnItemSelectedListener { item ->
            val targetIndex = when (item.itemId) {
                R.id.navigation_home -> 0
                R.id.navigation_chat -> 1
                R.id.navigation_privacy -> 2
                R.id.navigation_media -> 3
                R.id.navigation_colors -> 4
                R.id.navigation_recordings -> 5
                else -> return@OnItemSelectedListener false
            }
            val currentIndex = binding.viewPager.currentItem
            if (targetIndex == currentIndex) return@OnItemSelectedListener true

            binding.viewPager.animate().cancel()
            binding.viewPager.alpha = 1f

            if (abs(targetIndex - currentIndex) > 1) {
                binding.viewPager.setCurrentItem(targetIndex, false)
                binding.viewPager.alpha = 0.92f
                binding.viewPager.animate()
                    .alpha(1f)
                    .setDuration(110L)
                    .setInterpolator(androidx.interpolator.view.animation.FastOutSlowInInterpolator())
                    .start()
            } else {
                binding.viewPager.setCurrentItem(targetIndex, true)
            }
            true
        })

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                binding.navView.menu.getItem(position).isChecked = true
                supportFragmentManager.findFragmentByTag("f$position")?.view?.apply {
                    alpha = 1f
                    translationX = 0f
                    scaleX = 1f
                    scaleY = 1f
                }
                (binding.viewPager.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView)?.let { rv ->
                    for (i in 0 until rv.childCount) {
                        rv.getChildAt(i)?.apply {
                            alpha = 1f
                            translationX = 0f
                            scaleX = 1f
                            scaleY = 1f
                        }
                    }
                }

                val scrollKey = pendingScrollToPreference
                if (pendingScrollToFragment == position && scrollKey != null) {
                    val parentKey = pendingParentKey
                    pendingScrollToPreference = null
                    pendingScrollToFragment = -1
                    pendingParentKey = null
                    binding.viewPager.postDelayed({
                        scrollToPreferenceInCurrentFragment(scrollKey, parentKey)
                    }, 300)
                }
            }
        })

        binding.viewPager.setCurrentItem(0, false)
        createMainDir()
        FilePicker.registerFilePicker(this)
        handleIncomingIntent(intent)
    }

    private fun createMainDir() {
        val nomedia = File(App.waEnhancerFolder, ".nomedia")
        if (nomedia.exists()) nomedia.delete()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return

        val fragmentPosition = intent.getIntExtra("navigate_to_fragment", -1)
        val preferenceKey = intent.getStringExtra("scroll_to_preference")
        val parentKey = intent.getStringExtra("parent_preference")

        if (fragmentPosition >= 0 && preferenceKey != null) {
            pendingScrollToPreference = preferenceKey
            pendingScrollToFragment = fragmentPosition
            pendingParentKey = parentKey
            binding.viewPager.setCurrentItem(fragmentPosition, false)
            intent.removeExtra("navigate_to_fragment")
            intent.removeExtra("scroll_to_preference")
            intent.removeExtra("parent_preference")
        } else if (fragmentPosition >= 0) {
            binding.viewPager.setCurrentItem(fragmentPosition, true)
        }
    }

    private fun scrollToPreferenceInCurrentFragment(preferenceKey: String, parentKey: String?) {
        val currentItem = binding.viewPager.currentItem
        val fragment = supportFragmentManager.findFragmentByTag("f$currentItem") ?: return

        if (fragment is GeneralFragment || fragment is HomeFragment) {
            if (!parentKey.isNullOrEmpty()) {
                navigateToSubFragmentAndScroll(fragment, parentKey, preferenceKey)
            } else {
                scrollInChildFragment(fragment, preferenceKey)
            }
        } else if (fragment is BasePreferenceFragment) {
            fragment.scrollToPreference(preferenceKey)
        }
    }

    private fun navigateToSubFragmentAndScroll(
        parentFragment: Fragment,
        parentKey: String,
        childPreferenceKey: String
    ) {
        val subFragment = when (parentKey) {
            "general_home" -> GeneralFragment.HomeGeneralPreference()
            "homescreen" -> GeneralFragment.HomeScreenGeneralPreference()
            "conversation" -> GeneralFragment.ConversationGeneralPreference()
            else -> null
        } ?: return

        val parentView = parentFragment.view ?: return
        parentFragment.childFragmentManager.beginTransaction()
            .replace(R.id.frag_container, subFragment)
            .commitNow()

        parentView.postDelayed({
            (subFragment as? BasePreferenceFragment)?.scrollToPreference(childPreferenceKey)
        }, 400)
    }

    private fun scrollInChildFragment(parentFragment: Fragment, preferenceKey: String) {
        val childFragment =
            parentFragment.childFragmentManager.findFragmentById(R.id.frag_container)
        (childFragment as? BasePreferenceFragment)?.scrollToPreference(preferenceKey)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        supportFragmentManager.fragments.forEach {
            it.onActivityResult(
                requestCode,
                resultCode,
                data
            )
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.header_menu, menu)
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        if (powerManager.isIgnoringBatteryOptimizations(packageName)) {
            menu.findItem(R.id.batteryoptimization).isVisible = false
        }
        return true
    }

    @SuppressLint("BatteryLife")
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_search -> {
                val options = ActivityOptionsCompat.makeCustomAnimation(
                    this,
                    R.anim.slide_in_right,
                    R.anim.slide_out_left
                )
                startActivity(Intent(this, SearchActivity::class.java), options.toBundle())
                return true
            }

            R.id.menu_about -> {
                val options = ActivityOptionsCompat.makeCustomAnimation(
                    this,
                    R.anim.slide_in_right,
                    R.anim.slide_out_left
                )
                startActivity(Intent(this, AboutActivity::class.java), options.toBundle())
                return true
            }

            R.id.batteryoptimization -> {
                if (batteryPermissionHelper.isBatterySaverPermissionAvailable(this, true)) {
                    batteryPermissionHelper.getPermission(this, true, true)
                } else {
                    val batteryIntent = Intent().apply {
                        action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                        data = Uri.parse("package:$packageName")
                    }
                    @Suppress("DEPRECATION")
                    startActivityForResult(batteryIntent, 0)
                }
            }
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return super.onSupportNavigateUp()
    }


}
