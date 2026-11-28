package com.patronhubdevs.keyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.patronhubdevs.keyboard.keyboard.FieldVariant
import com.patronhubdevs.keyboard.keyboard.KeyboardMode

enum class CapsMode { NONE, SENTENCES, WORDS, CHARACTERS }

enum class EnterAction { NONE, GO, SEARCH, SEND, NEXT, DONE, PREVIOUS }

/**
 * Everything the keyboard needs to know about the focused editor, derived only from the
 * integer fields of EditorInfo so it can be tested without a device.
 */
data class EditorProfile(
    val baseMode: KeyboardMode = KeyboardMode.LETTERS,
    val variant: FieldVariant = FieldVariant.NORMAL,
    val isPassword: Boolean = false,
    val allowSuggestions: Boolean = true,
    val allowAutoCorrect: Boolean = true,
    val allowLearning: Boolean = true,
    val capsMode: CapsMode = CapsMode.NONE,
    val isMultiline: Boolean = false,
    val action: EnterAction = EnterAction.NONE,
    val actionId: Int = EditorInfo.IME_ACTION_NONE,
    val rawKeyEvents: Boolean = false,
) {
    companion object {
        /** EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING (API 26). */
        private const val FLAG_NO_PERSONALIZED_LEARNING = 0x1000000

        fun from(inputType: Int, imeOptions: Int): EditorProfile {
            val cls = inputType and InputType.TYPE_MASK_CLASS
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            val isText = cls == InputType.TYPE_CLASS_TEXT
            val rawNull = inputType == InputType.TYPE_NULL

            val baseMode = when (cls) {
                InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_DATETIME -> KeyboardMode.NUMERIC
                InputType.TYPE_CLASS_PHONE -> KeyboardMode.PHONE
                else -> KeyboardMode.LETTERS
            }

            val isPassword = (isText && (
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                )) || (cls == InputType.TYPE_CLASS_NUMBER &&
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)

            val isEmail = isText && (
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                )
            val isUrl = isText && variation == InputType.TYPE_TEXT_VARIATION_URI
            val isFilter = isText && variation == InputType.TYPE_TEXT_VARIATION_FILTER
            val noSuggestFlag = inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0

            val plainText = isText && !isPassword && !isEmail && !isUrl && !isFilter && !noSuggestFlag
            val incognito = imeOptions and FLAG_NO_PERSONALIZED_LEARNING != 0

            val caps = when {
                !isText || isPassword || isEmail || isUrl -> CapsMode.NONE
                inputType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 -> CapsMode.CHARACTERS
                inputType and InputType.TYPE_TEXT_FLAG_CAP_WORDS != 0 -> CapsMode.WORDS
                inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES != 0 -> CapsMode.SENTENCES
                else -> CapsMode.NONE
            }

            val multiline = isText && (
                inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0 ||
                    inputType and InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE != 0
                )

            val actionId = imeOptions and EditorInfo.IME_MASK_ACTION
            val noEnterAction = imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
            val action = if (noEnterAction) EnterAction.NONE else when (actionId) {
                EditorInfo.IME_ACTION_GO -> EnterAction.GO
                EditorInfo.IME_ACTION_SEARCH -> EnterAction.SEARCH
                EditorInfo.IME_ACTION_SEND -> EnterAction.SEND
                EditorInfo.IME_ACTION_NEXT -> EnterAction.NEXT
                EditorInfo.IME_ACTION_DONE -> EnterAction.DONE
                EditorInfo.IME_ACTION_PREVIOUS -> EnterAction.PREVIOUS
                else -> EnterAction.NONE
            }

            return EditorProfile(
                baseMode = baseMode,
                variant = when {
                    isEmail -> FieldVariant.EMAIL
                    isUrl -> FieldVariant.URL
                    else -> FieldVariant.NORMAL
                },
                isPassword = isPassword,
                allowSuggestions = plainText,
                allowAutoCorrect = plainText,
                allowLearning = plainText && !incognito,
                capsMode = caps,
                isMultiline = multiline,
                action = action,
                actionId = actionId,
                rawKeyEvents = rawNull,
            )
        }
    }
}
