package com.shuddhatype.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.shuddhatype.core.common.SafeLog
import com.shuddhatype.data.storage.ShuddhaStorage
import com.shuddhatype.feature.settings.SettingsActivity
import com.shuddhatype.feature.settings.ShuddhaTheme
import java.io.IOException
import kotlinx.coroutines.launch

/**
 * The app's first screen: walks the user through switching the keyboard on and choosing it,
 * then offers a place to try it and the way into the settings.
 */
class MainActivity : ComponentActivity() {
    private var step by mutableStateOf(SetupStep.ENABLE)
    private var onboardingRecorded = false

    /** The phone's keyboard choice can change while this screen is showing (the picker is a dialog). */
    private val keyboardObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Draws behind the status and navigation bars; the screen pads itself with the insets.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ShuddhaTheme {
                SetupScreen(
                    step = step,
                    onEnable = ::openKeyboardList,
                    onSelect = ::showKeyboardPicker,
                    onSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        contentResolver.registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD), false, keyboardObserver)
        contentResolver.registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_INPUT_METHODS), false, keyboardObserver)
    }

    override fun onStop() {
        contentResolver.unregisterContentObserver(keyboardObserver)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // The keyboard picker is a dialog over this screen: focus comes back when it closes.
        if (hasFocus) refresh()
    }

    private fun refresh() {
        val enabled = getSystemService(InputMethodManager::class.java)?.enabledInputMethodList.orEmpty().map { it.id }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        step = SetupRules.stepFor(enabled, current, packageName)
        if (step == SetupStep.DONE) recordOnboarding()
    }

    private fun recordOnboarding() {
        if (onboardingRecorded) return
        onboardingRecorded = true
        lifecycleScope.launch {
            try {
                ShuddhaStorage.get(applicationContext).settings.update { if (it.onboardingDone) it else it.copy(onboardingDone = true) }
            } catch (e: IOException) {
                SafeLog.w(TAG, e) { "Could not record that set-up finished" }
            }
        }
    }

    private fun openKeyboardList() {
        try {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            // A few phones hide this screen; tell the user where to look instead of doing nothing.
            Toast.makeText(this, R.string.setup_no_keyboard_list, Toast.LENGTH_LONG).show()
        }
    }

    private fun showKeyboardPicker() {
        getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}
