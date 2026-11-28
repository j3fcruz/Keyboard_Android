package com.patronhubdevs.keyboard.ime

import android.media.AudioManager
import android.view.HapticFeedbackConstants
import android.view.View
import com.patronhubdevs.keyboard.keyboard.Key
import com.patronhubdevs.keyboard.keyboard.KeyType

/** Key-press haptics and sounds, using only system facilities (no extra permissions). */
class Feedback(private val audio: AudioManager?) {
    var haptic = true
    var sound = false

    fun onKeyDown(view: View, key: Key) {
        if (haptic) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (sound) {
            val fx = when (key.type) {
                KeyType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KeyType.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                KeyType.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            audio?.playSoundEffect(fx, -1f)
        }
    }
}
