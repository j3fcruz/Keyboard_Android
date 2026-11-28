package com.patronhubdevs.keyboard.ui

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.patronhubdevs.keyboard.ime.PatronKeyboardService

/** Whether the keyboard is enabled in Android settings and currently selected. */
data class SetupState(val enabled: Boolean, val selected: Boolean) {
    companion object {
        fun read(context: Context): SetupState {
            val id = ComponentName(context, PatronKeyboardService::class.java).flattenToShortString()
            val imm = context.getSystemService(InputMethodManager::class.java)
            val enabled = imm?.enabledInputMethodList?.any { it.id == id } == true
            val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            val selected = current != null && ComponentName.unflattenFromString(current)?.flattenToShortString() == id
            return SetupState(enabled, selected)
        }
    }
}
