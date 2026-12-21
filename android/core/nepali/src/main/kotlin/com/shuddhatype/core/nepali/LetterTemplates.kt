package com.shuddhatype.core.nepali

/** A letter to fill in. The blanks are in square brackets: "[मिति]", "[पूरा नाम]". */
data class LetterTemplate(val name: String, val body: String)

/** Why a letter of the user's own cannot be saved. */
enum class TemplateProblem { NAME_TOO_SHORT, NAME_TOO_LONG, NAME_HAS_LINE_BREAK, BODY_EMPTY, BODY_TOO_LONG }

/**
 * Formal Nepali letters, ready to fill in.
 *
 * A निवेदन has a shape everyone in an office expects: where the date sits, that the subject
 * line is called विषय, that it closes with भवदीय. Getting it wrong is not a spelling mistake;
 * it is the letter being taken less seriously. Almost nobody writes enough of them to remember
 * the shape.
 *
 * The blanks are square brackets, so they are impossible to miss and easy to find again.
 */
object LetterTemplates {

    /** A name has to be readable on the strip above the keys; one letter is not. */
    const val MIN_NAME = 2
    const val MAX_NAME = 40

    /** Long enough for a full निवेदन with room to spare. */
    const val MAX_BODY = 4000

    /** Null when a letter with this name and text may be saved. Both must already be trimmed. */
    fun check(name: String, body: String): TemplateProblem? = when {
        name.codePointCount(0, name.length) < MIN_NAME -> TemplateProblem.NAME_TOO_SHORT
        name.length > MAX_NAME -> TemplateProblem.NAME_TOO_LONG
        name.any { it == '\n' || it == '\r' || it == '\t' } -> TemplateProblem.NAME_HAS_LINE_BREAK
        body.isBlank() -> TemplateProblem.BODY_EMPTY
        body.length > MAX_BODY -> TemplateProblem.BODY_TOO_LONG
        else -> null
    }

    /**
     * What the ढाँचा key offers: the user's own letters first, since they wrote them for a
     * reason, then the built-in ones. A letter of the user's replaces a built-in one of the
     * same name.
     */
    fun merged(own: List<LetterTemplate>): List<LetterTemplate> {
        val names = own.mapTo(HashSet()) { it.name }
        return own + BUILT_IN.filter { it.name !in names }
    }

    /** The places still to fill in, in order: "[पद]", "[मिति]", … An empty "[ ]" counts too. */
    fun blanks(body: String): List<String> = BLANK.findAll(body).map { it.value }.toList()

    private val BLANK = Regex("""\[[^\[\]\n]*]""")

    val BUILT_IN: List<LetterTemplate> = listOf(
        LetterTemplate(
            "निवेदन",
            """श्रीमान् [पद] ज्यू,
[कार्यालयको नाम]
[ठेगाना]

मिति: [मिति]

विषय: [विषय] सम्बन्धमा।

महोदय,

उपर्युक्त सम्बन्धमा म [पूरा नाम], [ठेगाना] बस्ने, यस कार्यालयमा [कारण] का लागि यो निवेदन पेस गर्दछु।

[यहाँ विवरण लेख्नुहोस् — के भयो, किन आवश्यक पर्‍यो, के गरिदिनुपर्ने हो।]

तसर्थ, माथि उल्लेख भएबमोजिम [माग] गरिदिनुहुन यो निवेदन पेस गरेको छु।

भवदीय,

[पूरा नाम]
[पद / संस्था]
सम्पर्क: [फोन नम्बर]
[इमेल]"""
        ),
        LetterTemplate(
            "सिफारिस माग",
            """श्रीमान् [पद] ज्यू,
[कार्यालयको नाम]
[ठेगाना]

मिति: [मिति]

विषय: सिफारिस पाउँ भन्ने सम्बन्धमा।

महोदय,

म [पूरा नाम], [ठेगाना] मा स्थायी बसोबास गर्ने, [नाता / सम्बन्ध] हुँ। मलाई [प्रयोजन] का लागि यस कार्यालयबाट सिफारिस आवश्यक परेको छ।

संलग्न कागजात:
१. नागरिकताको प्रतिलिपि
२. [कागजात]
३. [कागजात]

तसर्थ, आवश्यक सिफारिस उपलब्ध गराइदिनुहुन अनुरोध गर्दछु।

भवदीय,

[पूरा नाम]
सम्पर्क: [फोन नम्बर]"""
        ),
        LetterTemplate(
            "व्यावसायिक पत्र",
            """[कम्पनीको नाम]
[ठेगाना]
फोन: [फोन नम्बर] | इमेल: [इमेल]

मिति: [मिति]

श्रीमान् [नाम] ज्यू,
[कम्पनी / कार्यालय]
[ठेगाना]

विषय: [विषय]।

महोदय,

[मुख्य कुरा यहाँ लेख्नुहोस्।]

[थप विवरण, सर्त वा समयसीमा।]

यस सम्बन्धमा थप जानकारी आवश्यक भएमा माथिको नम्बरमा सम्पर्क गर्नुहुन अनुरोध छ।

धन्यवाद।

भवदीय,

[पूरा नाम]
[पद]
[कम्पनीको नाम]"""
        ),
        LetterTemplate(
            "कोटेशन पठाउने पत्र",
            """[कम्पनीको नाम]
[ठेगाना]
फोन: [फोन नम्बर] | इमेल: [इमेल]

मिति: [मिति]

श्रीमान् [नाम] ज्यू,
[कम्पनी / कार्यालय]

विषय: [कामको नाम] को कोटेशन पेस गरेको सम्बन्धमा।

महोदय,

मिति [मिति] मा भएको छलफलअनुसार [कामको नाम] को लागि कोटेशन यसै पत्रसाथ संलग्न गरी पेस गरेको छु।

काम: [कामको विवरण]
कुल रकम: रु. [रकम] (अक्षरमा: [अक्षरमा रकम])
मान्य अवधि: [दिन] दिन
काम सम्पन्न हुने अवधि: [दिन] दिन

मूल्य, सामग्रीको गुणस्तर वा समयसीमामा कुनै कुरा मिलाउनुपर्ने भए सम्पर्क गर्नुहोला।

काम पाएमा तोकिएको समय र गुणस्तरमा सम्पन्न गर्ने प्रतिबद्धता जनाउँदछु।

भवदीय,

[पूरा नाम]
[पद]
[कम्पनीको नाम]"""
        ),
        LetterTemplate(
            "बिदाको निवेदन",
            """श्रीमान् [पद] ज्यू,
[कार्यालय / कम्पनीको नाम]

मिति: [मिति]

विषय: बिदा पाउँ भन्ने सम्बन्धमा।

महोदय,

म यस कार्यालयमा [पद] पदमा कार्यरत छु। [कारण] का कारण मिति [सुरु मिति] देखि [अन्तिम मिति] सम्म जम्मा [दिन] दिन बिदा आवश्यक परेको छ।

मेरो अनुपस्थितिमा [जिम्मा लिने व्यक्तिको नाम] लाई काम जिम्मा लगाइसकेको छु।

तसर्थ, उक्त अवधिको बिदा स्वीकृत गरिदिनुहुन अनुरोध गर्दछु।

भवदीय,

[पूरा नाम]
[पद]
सम्पर्क: [फोन नम्बर]"""
        )
    )
}
