package com.shuddhatype.core.nepali

import com.shuddhatype.core.nepali.RespectLevel.HIGH
import com.shuddhatype.core.nepali.RespectLevel.TAN
import com.shuddhatype.core.nepali.RespectLevel.THIRD
import com.shuddhatype.core.nepali.RespectLevel.TIMI

/** Whom a verb form is said to, or of. */
enum class RespectLevel {
    /** तँ गरिस् */
    TAN,

    /** तिमी गर्यौ */
    TIMI,

    /** ऊ गर्यो: said of someone, plainly */
    THIRD,

    /** तपाईं गर्नुभयो. Of someone respected Nepali says the very same word: उहाँ गर्नुभयो. */
    HIGH,
}

/** One form on offer, with the pronoun that tells the levels apart: "तपाईं" and "गर्नुभयो". */
data class RespectOffer(val label: String, val text: String)

/** One verb at every level of respect it has, as far as the written form allows. */
class RespectFamily internal constructor(private val forms: List<Pair<RespectLevel, String>>) {

    /**
     * What to offer while [current] stands in the text: every other form, the respectful one
     * first. Empty when [current] is not a form of this verb.
     */
    fun offers(current: String): List<RespectOffer> {
        val now = forms.firstOrNull { it.second == current }?.first ?: return emptyList()
        return ORDER.mapNotNull { level -> forms.firstOrNull { it.first == level } }
            .filter { it.second != current }
            .map { (level, text) -> RespectOffer(labelOf(level, now), text) }
    }

    /** True when [text] is one of the forms. */
    operator fun contains(text: String): Boolean = forms.any { it.second == text }

    private fun labelOf(level: RespectLevel, now: RespectLevel): String = when (level) {
        TAN -> "तँ"
        TIMI -> "तिमी"
        THIRD -> "ऊ"
        // Coming from ऊ गर्यो the same word is said of that person, not to them.
        HIGH -> if (now == THIRD) "उहाँ" else "तपाईं"
    }

    private companion object {
        val ORDER = listOf(HIGH, TIMI, TAN, THIRD)
    }
}

/**
 * The same verb at another level of respect.
 *
 * Nepali marks respect in the verb, not only in the pronoun, and the wrong level is the one
 * mistake that costs something: तिमीले गर्यौ to a client reads as rude, गर्नुभयो to a younger
 * brother as mockery. A Roman keyboard cannot prevent it, because the level is already in the
 * letters typed: "garyau" can only come out गर्यौ. So the other levels are offered once the
 * verb stands in the text, and one tap swaps it.
 *
 * Three levels are said to a person (तँ, तिमी, तपाईं) and two of a person (ऊ, उहाँ); the
 * respectful form is the same word in both. हजुर takes the तपाईं forms, and the court forms
 * (गरिबक्सियो) are left out: nobody writes them in a message.
 *
 * Only tenses with a real contrast are covered: past, present, both negated, the habitual past
 * and the request. A form is built only for a verb of [VerbStems], so nothing is offered for a
 * noun that happens to end like a verb.
 */
object Respect {

    private const val HALANT = "\u094D"
    private const val ANUSVARA = '\u0902'
    private const val CHANDRABINDU = '\u0901'
    private const val ZWNJ = '\u200C'
    private const val ZWJ = '\u200D'
    private const val NEGATION = "न"

    private enum class Kind { CONSONANT, OPEN, CAUSATIVE, LOOSE, LOOSE_H }

    private enum class Tense(val past: Boolean = false) {
        PAST(past = true),
        PRESENT,
        PRESENT_NEGATIVE,
        PAST_NEGATIVE(past = true),
        HABITUAL,
        REQUEST,
    }

    /**
     * One tense of one kind of verb: the ending at each level, and other spellings that are
     * read as one of them but never written by the keyboard. A null ending means the level has
     * no form that a rule can build.
     */
    private class Row(
        val tan: String?,
        val timi: String?,
        val third: String?,
        val high: String,
        val alsoRead: List<Pair<RespectLevel, String>> = emptyList(),
    ) {
        fun ending(level: RespectLevel): String? = when (level) {
            TAN -> tan
            TIMI -> timi
            THIRD -> third
            HIGH -> high
        }
    }

    private fun also(vararg spellings: Pair<RespectLevel, String>) = spellings.toList()

    private val ROWS: Map<Kind, Map<Tense, Row>> = mapOf(
        // गरिस् · गर्यौ · गर्यो · गर्नुभयो
        Kind.CONSONANT to mapOf(
            Tense.PAST to Row("िस्", "्यौ", "्यो", "्नुभयो"),
            Tense.PRESENT to Row("्छस्", "्छौ", "्छ", "्नुहुन्छ"),
            Tense.PRESENT_NEGATIVE to Row("्दैनस्", "्दैनौ", "्दैन", "्नुहुन्न"),
            Tense.PAST_NEGATIVE to Row("िनस्", "ेनौ", "ेन", "्नुभएन"),
            Tense.HABITUAL to Row("्थिस्", "्थ्यौ", "्थ्यो", "्नुहुन्थ्यो"),
            // गर् · गर · गर्नुहोस्; गर्नुस् is how the request is said aloud.
            Tense.REQUEST to Row(HALANT, "", null, "्नुहोस्", also(HIGH to "्नुस्")),
        ),
        // खाइस् · खायौ · खायो · खानुभयो
        Kind.OPEN to mapOf(
            Tense.PAST to Row("इस्", "यौ", "यो", "नुभयो"),
            Tense.PRESENT to Row("न्छस्", "न्छौ", "न्छ", "नुहुन्छ"),
            Tense.PRESENT_NEGATIVE to Row(
                "ँदैनस्", "ँदैनौ", "ँदैन", "नुहुन्न",
                also(TAN to "दैनस्", TIMI to "दैनौ", THIRD to "दैन"),
            ),
            Tense.PAST_NEGATIVE to Row("इनस्", "एनौ", "एन", "नुभएन"),
            Tense.HABITUAL to Row("न्थिस्", "न्थ्यौ", "न्थ्यो", "नुहुन्थ्यो"),
            // The plain requests are words of their own (खाऊ, देऊ): see openRequest.
            Tense.REQUEST to Row(null, null, null, "नुहोस्", also(HIGH to "नुस्")),
        ),
        // पठाइस् · पठायौ · पठायो · पठाउनुभयो
        Kind.CAUSATIVE to mapOf(
            Tense.PAST to Row("इस्", "यौ", "यो", "उनुभयो"),
            Tense.PRESENT to Row(
                "उँछस्", "उँछौ", "उँछ", "उनुहुन्छ",
                // Typed without the nasal sign more often than with it: "aauchha", "aaunchha".
                also(TAN to "उछस्", TIMI to "उछौ", THIRD to "उछ", TAN to "उन्छस्", TIMI to "उन्छौ", THIRD to "उन्छ"),
            ),
            Tense.PRESENT_NEGATIVE to Row(
                "उँदैनस्", "उँदैनौ", "उँदैन", "उनुहुन्न",
                also(TAN to "उदैनस्", TIMI to "उदैनौ", THIRD to "उदैन"),
            ),
            Tense.PAST_NEGATIVE to Row("इनस्", "एनौ", "एन", "उनुभएन"),
            Tense.HABITUAL to Row(
                "उँथिस्", "उँथ्यौ", "उँथ्यो", "उनुहुन्थ्यो",
                also(TIMI to "उथ्यौ", THIRD to "उथ्यो", TIMI to "उन्थ्यौ", THIRD to "उन्थ्यो"),
            ),
            // पठा · पठाऊ · पठाउनुहोस्: see causativeRequest.
            Tense.REQUEST to Row(null, null, null, "उनुहोस्", also(HIGH to "उनुस्")),
        ),
        // फर्किस् · फर्कियौ · फर्कियो · फर्कनुभयो
        Kind.LOOSE to mapOf(
            Tense.PAST to Row("िस्", "ियौ", "ियो", "नुभयो", also(TIMI to "्यौ", THIRD to "्यो", HIGH to "िनुभयो")),
            Tense.PRESENT to Row(
                "न्छस्", "न्छौ", "न्छ", "नुहुन्छ",
                also(TAN to "िन्छस्", TIMI to "िन्छौ", THIRD to "िन्छ", HIGH to "िनुहुन्छ"),
            ),
            Tense.PRESENT_NEGATIVE to Row(
                "ँदैनस्", "ँदैनौ", "ँदैन", "नुहुन्न",
                also(TAN to "दैनस्", TIMI to "दैनौ", THIRD to "दैन"),
            ),
            Tense.PAST_NEGATIVE to Row("िनस्", "िएनौ", "िएन", "नुभएन", also(TIMI to "ेनौ", THIRD to "ेन")),
            Tense.HABITUAL to Row("न्थिस्", "न्थ्यौ", "न्थ्यो", "नुहुन्थ्यो"),
            // पर्ख · पर्खनुहोस्. The तँ request has no settled spelling.
            Tense.REQUEST to Row(null, "", null, "नुहोस्", also(HIGH to "नुस्")),
        ),
        // रहिस् · रह्यौ · रह्यो · रहनुभयो
        Kind.LOOSE_H to mapOf(
            Tense.PAST to Row("िस्", "्यौ", "्यो", "नुभयो"),
            Tense.PRESENT to Row("न्छस्", "न्छौ", "न्छ", "नुहुन्छ"),
            Tense.PRESENT_NEGATIVE to Row(
                "ँदैनस्", "ँदैनौ", "ँदैन", "नुहुन्न",
                also(TAN to "दैनस्", TIMI to "दैनौ", THIRD to "दैन"),
            ),
            Tense.PAST_NEGATIVE to Row("िनस्", "ेनौ", "ेन", "नुभएन"),
            Tense.HABITUAL to Row("न्थिस्", "न्थ्यौ", "न्थ्यो", "नुहुन्थ्यो"),
            Tense.REQUEST to Row(null, "", null, "नुहोस्", also(HIGH to "नुस्")),
        ),
    )

    /** One ending a typed word may be read by. */
    private class Ending(val text: String, val kind: Kind, val tense: Tense, val level: RespectLevel)

    /**
     * Every ending worth reading, the longest first, so that गर्यौ is read as गर + ्यौ and not
     * as a vowel stem with यौ.
     *
     * An ending of one character is only ever written, never read: the plain request is the
     * bare stem, and reading by it would make a verb of every noun. The Roman keyboard writes
     * no halant at the end of a word ("garis" gives गरिस), so each ending is read without its
     * last halant as well.
     */
    private val ENDINGS: List<Ending> = buildList {
        val seen = HashSet<String>()
        fun put(text: String, kind: Kind, tense: Tense, level: RespectLevel) {
            if (text.length >= 2 && seen.add("$text/$kind/$tense/$level")) add(Ending(text, kind, tense, level))
        }
        for ((kind, tenses) in ROWS) {
            for ((tense, row) in tenses) {
                val cells = RespectLevel.entries.mapNotNull { level -> row.ending(level)?.let { level to it } } + row.alsoRead
                for ((level, text) in cells) {
                    put(text, kind, tense, level)
                    if (text.endsWith(HALANT)) put(text.dropLast(1), kind, tense, level)
                }
            }
        }
    }.sortedByDescending { it.text.length }

    /**
     * हुनु where no rule reaches: छ, हो and थियो share nothing with हुनुहुन्छ. [thirdReads] is
     * false where the plain word is said of things far more often than of people (यो के हो,
     * पैसा छैन): it is offered as a way back from the respectful form, never the other way.
     */
    private class Fixed(val tan: String, val timi: String, val third: String, val high: String, val thirdReads: Boolean)

    private val FIXED: List<Fixed> = listOf(
        Fixed("छस्", "छौ", "छ", "हुनुहुन्छ", thirdReads = false),
        Fixed("होस्", "हौ", "हो", "हुनुहुन्छ", thirdReads = false),
        Fixed("थिइस्", "थियौ", "थियो", "हुनुहुन्थ्यो", thirdReads = true),
        Fixed("छैनस्", "छैनौ", "छैन", "हुनुहुन्न", thirdReads = false),
        Fixed("थिइनस्", "थिएनौ", "थिएन", "हुनुहुन्नथ्यो", thirdReads = true),
    )

    /** होस is also a noun (होस गर), so it is read as a verb only with its halant. */
    private val NEEDS_HALANT = setOf("होस्")

    /**
     * Words in their own right that happen to be spelled like a verb form without its last
     * halant: a person, polish and ice are not मान्नु, पाल्नु and आउनु.
     */
    private val NOT_VERBS = setOf("मानिस", "पालिस", "आइस")

    /** The plain requests of the open verbs: तँ and तिमी. */
    private val OPEN_REQUESTS: Map<String, Pair<String?, String>> = mapOf(
        "खा" to ("खा" to "खाऊ"),
        "जा" to ("जा" to "जाऊ"),
        "दि" to ("दे" to "देऊ"),
        "लि" to ("ले" to "लेऊ"),
        "धु" to ("धो" to "धोऊ"),
        "रु" to ("रो" to "रोऊ"),
        "छु" to ("छो" to "छोऊ"),
        "हु" to (null to "होऊ"),
        "लैजा" to ("लैजा" to "लैजाऊ"),
    )

    /** What comes before the helper in गरिदिनु after a consonant, and in खाइदिनु after a vowel. */
    private const val LINK_AFTER_CONSONANT = "ि"
    private const val LINK_AFTER_VOWEL = "इ"

    /** Stems a helper may follow with इ: खाइसक्यो, गइसक्यो, आइपुग्यो, पठाइदियो. */
    private val VOWEL_HEADS: Set<String> = setOf("खा", "ग", "दि", "लि", "धो", "रो", "छो", "भ")

    /**
     * The verb [word] is a form of, at every level, or null when it is not a verb form that
     * has another level. [word] is one word as it stands in the text.
     */
    fun read(word: String): RespectFamily? {
        val typed = word.trim()
        // Compared without joiners, and with the anusvara read as the chandrabindu it is typed for.
        val plain = typed.filter { it != ZWJ && it != ZWNJ }
        if (plain.length < 2) return null
        val key = plain.replace(ANUSVARA, CHANDRABINDU)
        if (key in NOT_VERBS) return null
        return readFixed(typed, key) ?: readByRule(typed, plain, key)
    }

    private fun readFixed(typed: String, key: String): RespectFamily? {
        for (row in FIXED) {
            val level = when {
                sameWord(key, row.tan) -> TAN
                sameWord(key, row.timi) -> TIMI
                sameWord(key, row.high) -> HIGH
                row.thirdReads && key == row.third -> THIRD
                else -> continue
            }
            return family(
                typed, level,
                mapOf(TAN to row.tan, TIMI to row.timi, THIRD to row.third, HIGH to row.high),
            )
        }
        return null
    }

    private fun sameWord(key: String, form: String): Boolean =
        key == form || (form.endsWith(HALANT) && form !in NEEDS_HALANT && key == form.dropLast(1))

    private fun readByRule(typed: String, plain: String, key: String): RespectFamily? {
        for (ending in ENDINGS) {
            if (!key.endsWith(ending.text)) continue
            val cut = key.length - ending.text.length
            if (cut == 0) continue
            var stemKey = key.substring(0, cut)
            var stemTyped = plain.substring(0, cut)
            var negation = ""
            var base = baseOf(ending, stemKey)
            if (base == null && ending.tense == Tense.REQUEST && stemKey.length > NEGATION.length && stemKey.startsWith(NEGATION)) {
                // नगर्नुहोस्: the request not to. Every other tense negates in its ending.
                negation = NEGATION
                stemKey = stemKey.substring(NEGATION.length)
                stemTyped = stemTyped.substring(NEGATION.length)
                base = baseOf(ending, stemKey)
            }
            if (base == null) continue
            if (ending.level == THIRD && !thirdReads(ending.tense, base)) continue

            val forms = LinkedHashMap<RespectLevel, String>()
            for (level in RespectLevel.entries) {
                val form = build(ending.kind, ending.tense, level, base) ?: continue
                // The stem keeps the spelling it was typed with (हिंड stays हिंड).
                val spelled = if (form.startsWith(stemKey)) stemTyped + form.substring(stemKey.length) else form
                forms[level] = negation + spelled
            }
            family(typed, ending.level, forms)?.let { return it }
        }
        return null
    }

    /**
     * Puts the typed word in at its own level and leaves out what does not belong beside it:
     * a form said *to* someone has no ऊ form to go with, and ऊ गर्यो has no तिमी form.
     */
    private fun family(typed: String, level: RespectLevel, all: Map<RespectLevel, String>): RespectFamily? {
        val wanted = when (level) {
            TAN, TIMI -> listOf(TAN, TIMI, HIGH)
            THIRD -> listOf(THIRD, HIGH)
            HIGH -> listOf(TAN, TIMI, THIRD, HIGH)
        }
        val forms = ArrayList<Pair<RespectLevel, String>>()
        forms += level to typed
        for (other in wanted) {
            val text = all[other] ?: continue
            if (other != level && forms.none { it.second == text }) forms += other to text
        }
        return if (forms.size > 1) RespectFamily(forms) else null
    }

    /** The verb that [stem] is the stem of, in the tense and at the level of [ending]; null when none is. */
    private fun baseOf(ending: Ending, stem: String): String? {
        if (ending.kind == Kind.OPEN && ending.tense.past && ending.level != HIGH) {
            // गयो is read back to जानु, भयो to हुनु.
            VerbStems.pastStems.entries.firstOrNull { it.value == stem }?.let { return it.key }
            return stem.takeIf { isMember(Kind.OPEN, it) && it !in VerbStems.pastStems && it !in VerbStems.borrowedPast }
        }
        return stem.takeIf { isMember(ending.kind, it) }
    }

    private fun isMember(kind: Kind, stem: String): Boolean = when (kind) {
        Kind.CONSONANT -> stem in VerbStems.consonant || VerbStems.consonantHelpers.any { helped(stem, it) }
        Kind.OPEN -> stem in VerbStems.open || helped(stem, VerbStems.OPEN_HELPER)
        Kind.CAUSATIVE -> isCausative(stem)
        Kind.LOOSE -> stem in VerbStems.loose
        Kind.LOOSE_H -> stem in VerbStems.looseH || helped(stem, VerbStems.LOOSE_HELPER)
    }

    private fun isCausative(stem: String): Boolean =
        stem in VerbStems.causativeRoots || (stem.endsWith("ा") && stem.dropLast(1) in VerbStems.causativeBases)

    /** True for गरिसक, खाइसक, पठाइदि: a known verb, the link, then [helper]. */
    private fun helped(stem: String, helper: String): Boolean = headBefore(stem, helper) != null

    /** The first verb of [stem] when it is that verb, the link and then [helper]; null otherwise. */
    private fun headBefore(stem: String, helper: String): String? {
        if (!stem.endsWith(helper)) return null
        val front = stem.dropLast(helper.length)
        val head = front.dropLast(1)
        return when {
            front.endsWith(LINK_AFTER_CONSONANT) ->
                head.takeIf { it in VerbStems.consonant || it in VerbStems.loose || it in VerbStems.looseH }
            front.endsWith(LINK_AFTER_VOWEL) -> head.takeIf { it in VOWEL_HEADS || isCausative(it) }
            else -> null
        }
    }

    /** The verb that says what is done: गर of गरिसक, and the stem itself where there is no helper. */
    private fun headOf(stem: String): String =
        HELPERS.firstNotNullOfOrNull { headBefore(stem, it) } ?: stem

    private val HELPERS: List<String> = VerbStems.consonantHelpers + VerbStems.OPEN_HELPER + VerbStems.LOOSE_HELPER

    /** A plain form said of someone is read only where it is usually said of a person. */
    private fun thirdReads(tense: Tense, base: String): Boolean {
        // भयो and भएन are read; हुन्छ mostly means "all right" and is not.
        if (base == "हु") return tense.past
        val head = headOf(base)
        // भइसक्यो: "it is done already".
        return head != "भ" && head !in VerbStems.seldomOfPeople
    }

    /** The form of [base] in [tense] at [level], or null where no rule builds one. */
    private fun build(kind: Kind, tense: Tense, level: RespectLevel, base: String): String? {
        val row = ROWS.getValue(kind).getValue(tense)
        if (level != HIGH) {
            if (kind == Kind.OPEN && tense == Tense.REQUEST) return openRequest(base, level)
            if (kind == Kind.CAUSATIVE && tense == Tense.REQUEST) return causativeRequest(base, level)
            if (kind == Kind.OPEN && tense.past) {
                VerbStems.borrowedPast[base]?.let { borrowed ->
                    return ROWS.getValue(Kind.CONSONANT).getValue(tense).ending(level)?.let { borrowed + it }
                }
                return row.ending(level)?.let { (VerbStems.pastStems[base] ?: base) + it }
            }
        }
        return row.ending(level)?.let { base + it }
    }

    private fun openRequest(base: String, level: RespectLevel): String? {
        val (tan, timi) = OPEN_REQUESTS[base]
            // गरिदिनु asks like दिनु: गरिदे, गरिदेऊ.
            ?: if (base.endsWith(VerbStems.OPEN_HELPER) && base != VerbStems.OPEN_HELPER) {
                val front = base.dropLast(VerbStems.OPEN_HELPER.length)
                (front + "दे") to (front + "देऊ")
            } else {
                return null
            }
        return when (level) {
            TAN -> tan
            TIMI -> timi
            else -> null
        }
    }

    private fun causativeRequest(base: String, level: RespectLevel): String? = when (level) {
        // आइज is the one request that no rule gives.
        TAN -> if (base == "आ") "आइज" else base.takeIf { it.endsWith("ा") }
        TIMI -> base + "ऊ"
        else -> null
    }
}
