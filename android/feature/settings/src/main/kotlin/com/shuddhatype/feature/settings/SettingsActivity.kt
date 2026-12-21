package com.shuddhatype.feature.settings

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shuddhatype.core.ime.ImeIntents

/**
 * The settings screen. Opened from the app's first screen and from the keyboard's tools row,
 * which can ask for the shortcuts page directly.
 */
class SettingsActivity : ComponentActivity() {
    private val model: SettingsViewModel by viewModels()
    private var startPage by mutableStateOf(SettingsPage.HOME)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Draws behind the status and navigation bars; the screen pads itself with the insets.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        startPage = pageFor(intent)
        setContent {
            ShuddhaTheme {
                val state by model.state.collectAsStateWithLifecycle()
                SettingsApp(
                    state = state,
                    actions = model,
                    converter = model.converter,
                    startPage = startPage,
                    onClose = ::finish,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        startPage = pageFor(intent)
    }

    private fun pageFor(intent: Intent?): SettingsPage =
        if (intent?.action == ImeIntents.ACTION_SHORTCUTS) SettingsPage.SHORTCUTS else SettingsPage.HOME
}
