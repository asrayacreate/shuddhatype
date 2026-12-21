package com.shuddhatype.core.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.shuddhatype.core.voice.EditorField

object Fields {
    private const val TEXT_CLASS = InputType.TYPE_CLASS_TEXT
    private const val NUMBER_CLASS = InputType.TYPE_CLASS_NUMBER

    val TEXT = EditorField(TEXT_CLASS or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
    val PASSWORD = EditorField(TEXT_CLASS or InputType.TYPE_TEXT_VARIATION_PASSWORD)
    val VISIBLE_PASSWORD = EditorField(TEXT_CLASS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
    val WEB_PASSWORD = EditorField(TEXT_CLASS or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
    val NUMBER_PIN = EditorField(NUMBER_CLASS or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
    val NUMBER = EditorField(NUMBER_CLASS)
    val PHONE = EditorField(InputType.TYPE_CLASS_PHONE)
    val DATETIME = EditorField(InputType.TYPE_CLASS_DATETIME)
    val EMAIL = EditorField(TEXT_CLASS or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
    val WEB_EMAIL = EditorField(TEXT_CLASS or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
    val URI = EditorField(TEXT_CLASS or InputType.TYPE_TEXT_VARIATION_URI)
    val NO_SUGGESTIONS = EditorField(TEXT_CLASS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
    val PRIVATE_TAB = EditorField(TEXT_CLASS, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
    val OTP_HINT = EditorField(TEXT_CLASS, hintText = "Enter OTP")
    val NEPALI_PASSWORD_HINT = EditorField(TEXT_CLASS, hintText = "पासवर्ड लेख्नुहोस्")
    val RAW_KEYS = EditorField(InputType.TYPE_NULL)
    val SEARCH = EditorField(TEXT_CLASS, EditorInfo.IME_ACTION_SEARCH)

    /** A field that asks for Latin letters, such as an account name. */
    val LATIN_WANTED = EditorField(TEXT_CLASS, EditorInfo.IME_FLAG_FORCE_ASCII or EditorInfo.IME_ACTION_NEXT)

    val SECRET = listOf(PASSWORD, VISIBLE_PASSWORD, WEB_PASSWORD, NUMBER_PIN, OTP_HINT, NEPALI_PASSWORD_HINT)
    val ADDRESS = listOf(EMAIL, WEB_EMAIL, URI)
    val NUMERIC = listOf(NUMBER, PHONE, DATETIME, NUMBER_PIN)
}
