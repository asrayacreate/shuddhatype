package com.shuddhatype.core.nepali

/**
 * The verbs [Respect] knows, by the way they take their endings.
 *
 * A verb is listed here only when its forms follow one of the five patterns below without
 * exception, so that a form built from the list is a form people write. The lists were sorted
 * by hand: a word list cannot tell गर्छ from स्वच्छ, and a rule that takes every word ending
 * in ्छ for a verb offers "स्वच्नुहुन्छ".
 *
 * Stems are written with the chandrabindu (हिँड); a stem typed with the anusvara or with no
 * nasal sign at all (हिंड, हिड) is read as the same verb.
 */
internal object VerbStems {

    /** गर्नु: गर्छ, गर्यो, गर्नुभयो. The stem is the root without its halant. */
    val consonant: Set<String> = stems(
        """
        गर भन बस हेर सुन बोल सोध लेख पढ देख सक राख खोज भेट किन बेच खेल जित हार उठ सुत
        हिँड कुद नाच हाँस लड ढल खस झर चढ तर नाघ उड घुम डुल टहल पुग पस छिर घुस भाग लुक
        बाँच मर मार काट कुट पिट हान टोक चुम समात छोड छाड फाल फ्याँक टिप बोक तान धकेल थिच
        बाँध खोल थुन ढाक छोप बाल निभ जल डढ पोल बल पाक भुट तार सेक उसिन उमाल घोट पिस
        चाख चुस निल ओकल थुक सुँघ चाट लाग लग पर मिल चल दुख बज बित बन बढ घट थप जोड भर
        हाल झिक निकाल सार सर हट रोक टिक अड थाम अट माग तिर साट नाप जोख गन छान रोज चुन
        तोक ठान मान जान चिन बुझ सोच सिक घोक जाँच बिचार स्वीकार स्विकार सकार नकार पुकार
        बखान बिगार सुधार सम्हाल सँभाल स्याहार पाल पुज ढोग टेक झुक छाप कोर मेट पोत रँग बुन
        काढ ओढ बेर बटार मोड फेर बदल चोर लुट ठग छल ढाँट खोस रोप गोड खन जोत छर फल फुल
        सुक फुट फाट टुट च्यात भाँच तोड फोड फोर पुछ माझ मल दल थाल थाक डट जुट जम जाग बग
        डुब गुड फस चुक छुट भुल ताप तात भिज गल कस खिच ढाल गाड झार झेल भोग बेहोर व्यहोर
        ठहर असुल कबुल कुर बाँड गुन उचाल उकास उतार उजाड गुजार नियाल खसाल बसाल लखेट खेद
        हाँक घेर छेक च्याप अँगाल समेट ओगट बटुल त्याग पोख चर उछिन छिचोल साँध टाँस टाल टार
        पेल जप रच मिच डाक जुर जोर झुल गिर गढ कट ठेल धस भिर खप पच रुच ठोक चिर ताछ घोच
        रेट थुपार पसार ओसार सिँगार पछार टाँग साध छिन रोप सेक
        """,
    )

    /**
     * फर्कनु: फर्कन्छ, फर्कियो, फर्कनुभयो. The stem ends in a consonant, yet the present takes
     * न्छ as a vowel stem does and the past is written with ियो.
     */
    val loose: Set<String> = stems(
        """
        फर्क निस्क सम्झ बिर्स पर्ख बिग्र भत्क हुर्क अड्क झल्क चम्क तर्स उक्ल ओर्ल पग्ल उम्ल
        अल्झ झस्क सुध्र फैल जन्म दौड उफ्र टल्क सल्क बल्झ खुम्च पल्ट थर्क ढल्क तन्क बर्स
        गर्ज उम्क छर्क चिप्ल लट्क अट्क सर्क लम्क धड्क तड्प बिच्क भड्क उब्ज खर्च पौड तौल
        """,
    )

    /** रहनु: रहन्छ like फर्कन्छ, but रह्यो. */
    val looseH: Set<String> = stems("रह चाह सह बह")

    /** खानु: खान्छ, खायो, खानुभयो. */
    val open: Set<String> = stems("खा जा दि लि धु रु छु हु ला लैजा उभि")

    /**
     * The stem the plain past is built on, where it is not the stem itself: जानु goes गयो and
     * हुनु goes भयो, while the respectful past keeps the stem (जानुभयो, हुनुभयो).
     */
    val pastStems: Map<String, String> = mapOf("जा" to "ग", "धु" to "धो", "रु" to "रो", "छु" to "छो", "हु" to "भ")

    /** लानु and लैजानु have no past of their own: लग्यो, of लग्नु, stands in for it. */
    val borrowedPast: Map<String, String> = mapOf("ला" to "लग", "लैजा" to "लग")

    /** आउनु, पाउनु: आउँछ, आयो, आउनुभयो. Every causative goes the same way (पठाउनु, बनाउनु). */
    val causativeRoots: Set<String> = stems("आ पा गा ला पि")

    /**
     * What a causative is built on when that is no verb of the lists above: पठाउनु has no
     * पठ्नु beside it. Without the ा that every causative stem ends in.
     */
    private val causativeOnly: Set<String> = stems(
        """
        पठ बत ल्य खुव पुर्य भित्र्य निम्त्य छुट्य तुल्य सच्य टुँग्य टुङ्ग्य अपन नुह हर कम गुम
        बच दिल सघ डर रिस रम लज सम कर चिच्य निद चप दब जोग सज बिछ्य ओछ्य खन्य रित्य
        उभ्य सिध्य पत्य बिस सत मुस्कुर कहल दोहोर्य लम्ब्य होच्य धम्क्य झुक्य पछ्य लोभ्य फक
        हिर्क रुव झुन्ड्य अड्य थन्क्य मिल्क्य केल चिह
        """,
    )

    /**
     * Causatives that shorten the vowel of their verb: लाग्नु gives लगाउनु, नाच्नु gives नचाउनु.
     * Listed, not worked out, because the rule also turns खार्नु into खरायो, which is a rabbit.
     */
    private val causativeShortened: Set<String> = stems("भग नच हँस जग पक छप बँध बँड मन जन थक मग तत चख नघ")

    /** Everything a causative may be built on, without its ा. */
    val causativeBases: Set<String> = consonant + loose + causativeOnly + causativeShortened

    /**
     * Verbs that are mostly said of things and feelings: पानी पर्यो, भोक लाग्यो, पाँच बज्यो,
     * भाउ घट्यो, घर भत्कियो. Their plain forms are left alone; "उहाँ: पर्नुभयो" after
     * गर्नु पर्यो would be wrong, not merely unwanted.
     */
    val seldomOfPeople: Set<String> = stems(
        """
        पर लाग मिल दुख बज चल घट बढ बग फल फुल सुक पाक जल डढ बल निभ फुट फाट टुट भिज गल ठहर
        जम अट गुड रुच पच भत्क बिग्र फैल झल्क चम्क पग्ल उम्ल टल्क सल्क बर्स गर्ज उब्ज धड्क
        """,
    )

    /** The second verb of गरिसक्नु, गरिहाल्नु, गरिराख्नु, आइपुग्नु: goes like गर्नु. */
    val consonantHelpers: List<String> = listOf("सक", "हाल", "राख", "पुग")

    /** The second verb of गरिदिनु: goes like दिनु. */
    const val OPEN_HELPER = "दि"

    /** The second verb of गरिरहनु: goes like रहनु. */
    const val LOOSE_HELPER = "रह"

    private const val CHANDRABINDU = 'ँ'

    private fun stems(text: String): Set<String> {
        val out = LinkedHashSet<String>()
        for (stem in text.split(Regex("\\s+"))) {
            if (stem.isEmpty()) continue
            out += stem
            // हिँड is also typed हिड.
            if (CHANDRABINDU in stem) out += stem.replace(CHANDRABINDU.toString(), "")
        }
        return out
    }
}
