package com.shuddhatype.core.ime.emoji

/** One group of the emoji pad. */
class EmojiGroup(
    /** One of the group's own emoji, shown on its tab. */
    val icon: String,
    val emoji: List<String>,
)

/** The tabs of the emoji pad. */
sealed interface EmojiTab {
    /** The emoji picked most recently. */
    data object Recent : EmojiTab

    /** One of [EmojiCatalog.GROUPS], by position. */
    data class Group(val index: Int) : EmojiTab
}

/**
 * What the emoji pad shows. Plain data, so the lists are checked in unit tests: every entry a
 * real emoji, none listed twice in a group, the tabs in their fixed order.
 */
object EmojiCatalog {
    const val COLUMNS = 8
    const val RECENT_ICON = "🕐"

    /**
     * Six groups, each labelled by one of its own emoji rather than a word. A picture tab needs
     * no translation and costs no width, and the pad is used by people writing Nepali, English
     * and Roman Nepali alike. The faces come first: they are what most people came for.
     */
    val GROUPS: List<EmojiGroup> = listOf(
        EmojiGroup(
            "😀",
            listOf(
                "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
                "😊", "😇", "🙂", "🙃", "😉", "😌", "😍", "🥰",
                "😘", "😗", "😙", "😚", "😋", "😛", "😝", "😜",
                "🤪", "🤨", "🧐", "🤓", "😎", "🥳", "😏", "😒",
                "😞", "😔", "😟", "😕", "🙁", "😣", "😖", "😫",
                "😩", "🥺", "😢", "😭", "😤", "😠", "😡", "🤬",
                "🤯", "😳", "🥵", "🥶", "😱", "😨", "😰", "😥",
                "🤗", "🤔", "🤭", "🤫", "🤥", "😶", "😐", "😑",
                "😬", "🙄", "😯", "😴", "🤤", "😪", "😵", "🤐",
                "🥴", "🤢", "🤮", "🤧", "😷", "🤒", "🤕", "🤑",
            ),
        ),
        EmojiGroup(
            "🙏",
            listOf(
                "👍", "👎", "👌", "🤝", "🙏", "👏", "🙌", "💪",
                "✌️", "🤞", "👋", "🤲", "☝️", "👉", "👈", "👆",
                "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "💔",
                "💯", "🔥", "✨", "⭐", "🌟", "💫", "🎉", "🎊",
                "🙋",
            ),
        ),
        EmojiGroup(
            "🌸",
            listOf(
                "🌸", "🌼", "🌹", "🌻", "🍀", "🌿", "🌳", "🌈",
                "☀️", "🌙", "⛅", "🌧️", "❄️", "⚡", "💧", "🌊",
            ),
        ),
        EmojiGroup(
            "🍎",
            listOf(
                "🍎", "🍌", "🍇", "🍉", "🥭", "🍊", "🍓", "🥥",
                "🍚", "🍛", "🍲", "🫓", "🥘", "🍜", "☕", "🍵",
                "🎂",
            ),
        ),
        EmojiGroup(
            "🏠",
            listOf(
                "🏠", "🏫", "🏥", "🏔️", "🛕", "🚩", "🇳🇵",
                "🚗", "🏍️", "🚌", "✈️", "🚲", "⚽", "🏏", "🎵",
            ),
        ),
        EmojiGroup(
            "✅",
            listOf(
                "✅", "❌", "❓", "❗", "💤", "🔔", "🕉️",
                "📱", "💻", "📷", "📚", "✏️", "📝", "💰", "🎁",
            ),
        ),
    )

    /** Recents first, and always there even when empty: a tab that appears later is a tab nobody finds. */
    val TABS: List<EmojiTab> = listOf(EmojiTab.Recent) + GROUPS.indices.map { EmojiTab.Group(it) }

    fun iconOf(tab: EmojiTab): String = when (tab) {
        EmojiTab.Recent -> RECENT_ICON
        is EmojiTab.Group -> GROUPS[tab.index].icon
    }

    /** The tab the pad opens on: what was used lately, or the faces on a pad never used before. */
    fun openingTab(recent: List<String>): EmojiTab = if (recent.isEmpty()) EmojiTab.Group(0) else EmojiTab.Recent

    fun emojiOf(tab: EmojiTab, recent: List<String>): List<String> = when (tab) {
        EmojiTab.Recent -> recent
        is EmojiTab.Group -> GROUPS[tab.index].emoji
    }
}
