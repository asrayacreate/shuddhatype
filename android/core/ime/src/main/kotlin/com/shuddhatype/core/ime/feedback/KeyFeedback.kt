package com.shuddhatype.core.ime.feedback

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import com.shuddhatype.core.common.FeedbackSettings
import com.shuddhatype.core.ime.layout.KeyAction
import com.shuddhatype.core.theme.HapticTokens

/** Vibration and click sound for a key press, following the user's settings. */
class KeyFeedback(context: Context) {
    private val appContext = context.applicationContext
    private val audio: AudioManager? = appContext.getSystemService(AudioManager::class.java)
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Vibrator::class.java)
        }

    var settings: FeedbackSettings = FeedbackSettings()

    fun keyPressed(view: View, action: KeyAction) {
        vibrate(view)
        click(action)
    }

    private fun vibrate(view: View) {
        val spec = HapticTokens.forStrength(settings.haptic) ?: return
        if (spec.useSystemConstant) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            return
        }
        val device = vibrator?.takeIf { it.hasVibrator() } ?: return
        val amplitude = if (device.hasAmplitudeControl()) spec.amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
        try {
            device.vibrate(VibrationEffect.createOneShot(spec.durationMillis, amplitude))
        } catch (_: RuntimeException) {
            // Some devices refuse a vibration while in a battery-saver or do-not-disturb state.
        }
    }

    private fun click(action: KeyAction) {
        if (!settings.soundOn) return
        val manager = audio ?: return
        if (manager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val effect = when (action) {
            KeyAction.Backspace -> AudioManager.FX_KEYPRESS_DELETE
            KeyAction.Space -> AudioManager.FX_KEYPRESS_SPACEBAR
            KeyAction.Enter -> AudioManager.FX_KEYPRESS_RETURN
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
        manager.playSoundEffect(effect, settings.soundVolume.coerceIn(0f, 1f))
    }
}
