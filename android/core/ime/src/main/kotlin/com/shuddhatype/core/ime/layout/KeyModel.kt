package com.shuddhatype.core.ime.layout

import com.shuddhatype.core.common.InputLanguage
import com.shuddhatype.core.ime.privacy.EnterAction
import com.shuddhatype.core.ime.privacy.FieldKind

enum class Layer { LETTERS, SYMBOLS, SYMBOLS_MORE }

enum class ShiftState { OFF, ON, LOCKED }

enum class KeyStyle { CHARACTER, FUNCTION, ACTION, SPACE }

/** Keys drawn as a picture instead of a label. */
enum class KeyIcon { SHIFT, BACKSPACE, ENTER, SEARCH, GO, DONE }

sealed interface KeyAction {
    /** Types [text]: one character, or a short ready-made cluster such as "क्ष". */
    data class Input(val text: String) : KeyAction
    data object Shift : KeyAction
    data object Backspace : KeyAction
    data object Space : KeyAction
    data object Enter : KeyAction
    data object NextLanguage : KeyAction
    data class ShowLayer(val layer: Layer) : KeyAction

    /** Offers today's date in the forms Nepali papers use. Types nothing by itself. */
    data object Date : KeyAction

    /** Offers the letters by name; the one that is picked is typed whole. */
    data object Templates : KeyAction

    /** Opens the emoji pad in place of the keys. */
    data object Emoji : KeyAction
}

data class Key(
    val action: KeyAction,
    val label: String = "",
    val icon: KeyIcon? = null,
    val style: KeyStyle = KeyStyle.CHARACTER,
    /** Width in key units. */
    val weight: Float = 1f,
    /** Takes whatever width the row has left (the space bar). */
    val stretch: Boolean = false,
    /** Small label in the corner: what holding the key gives. */
    val hint: String? = null,
    /** Done when the key is held down, instead of [action]. */
    val longPress: KeyAction? = null,
    /** Keeps firing while held (backspace). */
    val repeatable: Boolean = false,
)

data class KeyRow(
    val keys: List<Key>,
    /** Row height relative to a normal row. */
    val heightFactor: Float = 1f,
)

data class KeyboardLayout(
    val id: String,
    /** Width of the keyboard in key units. */
    val columns: Float,
    val rows: List<KeyRow>,
) {
    val keys: List<Key> get() = rows.flatMap { it.keys }
}

/** Everything that decides which keys are shown. Equal requests give the same layout. */
data class LayoutRequest(
    val language: InputLanguage,
    val layer: Layer = Layer.LETTERS,
    val shifted: Boolean = false,
    val fieldKind: FieldKind = FieldKind.TEXT,
    val numberRow: Boolean = false,
    /**
     * Digit keys type ०-९ in Nepali modes and give 0-9 when held; otherwise it is the other way
     * round. Never applies to number fields.
     */
    val nepaliDigits: Boolean = false,
    /** The full-stop key types "।" in Nepali modes. */
    val purnaBiram: Boolean = true,
    val languageKey: Boolean = true,
    val enter: EnterAction = EnterAction.NEWLINE,
    /** The keys for writing papers (मिति, ढाँचा) are shown beside the space bar of the symbols page. */
    val documentKeys: Boolean = false,
    /** Holding the 123 key, or the key that leads back to the letters, opens the emoji pad. */
    val emojiKey: Boolean = false,
)
