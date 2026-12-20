package com.shuddhatype.app

/** Where the user is in getting the keyboard working. */
enum class SetupStep {
    /** ShuddhaType is not switched on in the phone's keyboard list yet. */
    ENABLE,

    /** Switched on, but another keyboard is the one in use. */
    SELECT,

    /** ShuddhaType is the keyboard in use. */
    DONE,
}

/** Works out the set-up step from what Android reports. Pure, so it is unit-tested. */
object SetupRules {
    /**
     * Android names a keyboard "package/service", for example
     * "com.shuddhatype.app/com.shuddhatype.core.ime.ShuddhaInputMethodService".
     */
    fun belongsTo(keyboardId: String?, packageName: String): Boolean =
        !keyboardId.isNullOrBlank() && keyboardId.substringBefore('/') == packageName

    /**
     * @param enabledKeyboardIds every keyboard switched on in the phone settings
     * @param currentKeyboardId the keyboard in use now, or null if Android did not say
     */
    fun stepFor(enabledKeyboardIds: List<String>, currentKeyboardId: String?, packageName: String): SetupStep = when {
        enabledKeyboardIds.none { belongsTo(it, packageName) } -> SetupStep.ENABLE
        !belongsTo(currentKeyboardId, packageName) -> SetupStep.SELECT
        else -> SetupStep.DONE
    }
}
