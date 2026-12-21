package com.shuddhatype.core.ime.input

import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.ime.layout.LayoutRequest
import com.shuddhatype.core.ime.layout.ShiftState
import com.shuddhatype.core.suggest.Suggestion

enum class StripMode {
    /** Normal typing: suggestions are shown. */
    SUGGESTIONS,

    /** Password, PIN or one-time code: a lock notice instead of suggestions. */
    PRIVATE,

    /** Suggestions are off for this field (numbers, e-mail, web address, or the user's setting). */
    QUIET,

    /**
     * Ready-made text to pick from: an amount written out, today's date. The labels can be
     * long, so the row scrolls sideways instead of being cut into three cells.
     */
    CHOICES,
}

data class StripState(
    val mode: StripMode,
    val items: List<Suggestion> = emptyList(),
    /** The item the space bar will commit. */
    val highlight: Int? = null,
    /** What [StripMode.CHOICES] shows, in order. A tap reports the position, like a suggestion. */
    val choices: List<String> = emptyList(),
)

/** Everything the views draw. The controller owns it; the views never decide anything. */
data class KeyboardViewState(
    val layout: LayoutRequest,
    val shift: ShiftState,
    val strip: StripState,
    val language: InputLanguage,
    val voiceAllowed: Boolean,
    val translationAllowed: Boolean,
    /** Secret, numeric or address field: nothing typed here is suggested, learned or sent on. */
    val sensitiveField: Boolean,
    val glideAllowed: Boolean,
    val snippetsAllowed: Boolean,
    /** Password, PIN or one-time code field. */
    val secret: Boolean,
    /** Nothing typed here is learned (incognito mode or a private tab). */
    val privateMode: Boolean,
    /** The emoji pad is shown in place of the keys. */
    val emojiPad: Boolean = false,
)
