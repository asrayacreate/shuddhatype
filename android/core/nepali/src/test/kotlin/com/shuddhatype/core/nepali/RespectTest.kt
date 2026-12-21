package com.shuddhatype.core.nepali

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RespectTest {

    /** What is offered for [word] right after it was written: "तपाईं: गर्नुभयो". */
    private fun offers(word: String): List<String> =
        Respect.read(word)?.offers(word).orEmpty().map { "${it.label}: ${it.text}" }

    private fun assertNoOffer(vararg words: String) {
        for (word in words) assertThat(Respect.read(word)).isNull()
    }

    // ---- गर्नु, said to someone --------------------------------------------------------------

    @Test fun `what was said to timi can be said to tapai or tan`() {
        assertThat(offers("गर्यौ")).containsExactly("तपाईं: गर्नुभयो", "तँ: गरिस्").inOrder()
    }

    @Test fun `the respectful past goes down to timi, tan and the plain third person`() {
        assertThat(offers("गर्नुभयो")).containsExactly("तिमी: गर्यौ", "तँ: गरिस्", "ऊ: गर्यो").inOrder()
    }

    @Test fun `what was said to tan goes up`() {
        assertThat(offers("गरिस्")).containsExactly("तपाईं: गर्नुभयो", "तिमी: गर्यौ").inOrder()
    }

    @Test fun `every tense with a contrast is covered`() {
        assertThat(offers("गर्छौ")).containsExactly("तपाईं: गर्नुहुन्छ", "तँ: गर्छस्").inOrder()
        assertThat(offers("गर्दैनौ")).containsExactly("तपाईं: गर्नुहुन्न", "तँ: गर्दैनस्").inOrder()
        assertThat(offers("गरेनौ")).containsExactly("तपाईं: गर्नुभएन", "तँ: गरिनस्").inOrder()
        assertThat(offers("गर्थ्यौ")).containsExactly("तपाईं: गर्नुहुन्थ्यो", "तँ: गर्थिस्").inOrder()
        assertThat(offers("गर्नुहुन्छ")).containsExactly("तिमी: गर्छौ", "तँ: गर्छस्", "ऊ: गर्छ").inOrder()
        assertThat(offers("गर्नुहुन्न")).containsExactly("तिमी: गर्दैनौ", "तँ: गर्दैनस्", "ऊ: गर्दैन").inOrder()
        assertThat(offers("गर्नुभएन")).containsExactly("तिमी: गरेनौ", "तँ: गरिनस्", "ऊ: गरेन").inOrder()
        assertThat(offers("गर्नुहुन्थ्यो")).containsExactly("तिमी: गर्थ्यौ", "तँ: गर्थिस्", "ऊ: गर्थ्यो").inOrder()
    }

    // ---- Said of someone ---------------------------------------------------------------------

    @Test fun `what was said of someone plainly can be said with respect`() {
        assertThat(offers("गर्यो")).containsExactly("उहाँ: गर्नुभयो")
        assertThat(offers("गर्छ")).containsExactly("उहाँ: गर्नुहुन्छ")
        assertThat(offers("गर्दैन")).containsExactly("उहाँ: गर्नुहुन्न")
        assertThat(offers("गरेन")).containsExactly("उहाँ: गर्नुभएन")
        assertThat(offers("गर्थ्यो")).containsExactly("उहाँ: गर्नुहुन्थ्यो")
    }

    @Test fun `a swapped word can be swapped back`() {
        val family = Respect.read("गर्यो")!!
        assertThat(family.offers("गर्नुभयो")).containsExactly(RespectOffer("ऊ", "गर्यो"))
        // A word that is no form of this verb gets nothing.
        assertThat(family.offers("भन्यो")).isEmpty()
        assertThat("गर्नुभयो" in family).isTrue()
        assertThat("भन्यो" in family).isFalse()
    }

    @Test fun `every other level stays on offer after a swap`() {
        val family = Respect.read("भन्यौ")!!
        assertThat(family.offers("भन्नुभयो")).containsExactly(RespectOffer("तिमी", "भन्यौ"), RespectOffer("तँ", "भनिस्")).inOrder()
        assertThat(family.offers("भनिस्")).containsExactly(RespectOffer("तपाईं", "भन्नुभयो"), RespectOffer("तिमी", "भन्यौ")).inOrder()
    }

    @Test fun `coming from the plain third person the respectful word is labelled for that person`() {
        val family = Respect.read("बस्नुभयो")!!
        assertThat(family.offers("बस्यो").map { it.label }).containsExactly("उहाँ", "तिमी", "तँ").inOrder()
    }

    // ---- The spelling the keyboard really writes -----------------------------------------------

    @Test fun `a form typed without its last halant is read, and kept as typed`() {
        assertThat(offers("गरिस")).containsExactly("तपाईं: गर्नुभयो", "तिमी: गर्यौ").inOrder()
        assertThat(offers("गर्छस")).containsExactly("तपाईं: गर्नुहुन्छ", "तिमी: गर्छौ").inOrder()
        val family = Respect.read("गरिस")!!
        assertThat(family.offers("गर्यौ")).contains(RespectOffer("तँ", "गरिस"))
    }

    @Test fun `joiners inside the word do not hide the verb`() {
        val typed = "गर\u094D\u200Dयो"
        val family = Respect.read(typed)!!
        assertThat(family.offers(typed)).containsExactly(RespectOffer("उहाँ", "गर्नुभयो"))
        assertThat(family.offers("गर्नुभयो")).containsExactly(RespectOffer("ऊ", typed))
    }

    @Test fun `a stem typed with the anusvara keeps it`() {
        assertThat(offers("हिंड्यो")).containsExactly("उहाँ: हिंड्नुभयो")
        assertThat(offers("हिँड्यो")).containsExactly("उहाँ: हिँड्नुभयो")
        assertThat(offers("हिड्यो")).containsExactly("उहाँ: हिड्नुभयो")
    }

    // ---- Requests ----------------------------------------------------------------------------

    @Test fun `a polite request can be made plain`() {
        assertThat(offers("गर्नुहोस्")).containsExactly("तिमी: गर", "तँ: गर्").inOrder()
        assertThat(offers("गर्नुहोस")).containsExactly("तिमी: गर", "तँ: गर्").inOrder()
        assertThat(offers("बस्नुस्")).containsExactly("तिमी: बस", "तँ: बस्").inOrder()
        assertThat(offers("भन्नुस")).containsExactly("तिमी: भन", "तँ: भन्").inOrder()
    }

    @Test fun `a request not to keeps its na`() {
        assertThat(offers("नगर्नुहोस्")).containsExactly("तिमी: नगर", "तँ: नगर्").inOrder()
        assertThat(offers("नजानुहोस्")).containsExactly("तिमी: नजाऊ", "तँ: नजा").inOrder()
        assertThat(offers("नआउनुहोस्")).containsExactly("तिमी: नआऊ", "तँ: नआइज").inOrder()
        // A verb that begins with न is not a negation.
        assertThat(offers("नाच्नुहोस्")).containsExactly("तिमी: नाच", "तँ: नाच्").inOrder()
    }

    @Test fun `a bare stem is never read as a request`() {
        assertNoOffer("गर", "बस", "भन", "सुन", "खा", "जा", "दे", "ले", "पठा", "पर्ख")
    }

    // ---- खानु, जानु, दिनु --------------------------------------------------------------------

    @Test fun `verbs that end in a vowel take their own endings`() {
        assertThat(offers("खायौ")).containsExactly("तपाईं: खानुभयो", "तँ: खाइस्").inOrder()
        assertThat(offers("खान्छौ")).containsExactly("तपाईं: खानुहुन्छ", "तँ: खान्छस्").inOrder()
        assertThat(offers("खाँदैनौ")).containsExactly("तपाईं: खानुहुन्न", "तँ: खाँदैनस्").inOrder()
        assertThat(offers("खादैन")).containsExactly("उहाँ: खानुहुन्न")
        assertThat(offers("दियो")).containsExactly("उहाँ: दिनुभयो")
        assertThat(offers("लिएन")).containsExactly("उहाँ: लिनुभएन")
        assertThat(offers("खानुहोस्")).containsExactly("तिमी: खाऊ", "तँ: खा").inOrder()
        assertThat(offers("दिनुहोस्")).containsExactly("तिमी: देऊ", "तँ: दे").inOrder()
        assertThat(offers("लिनुस्")).containsExactly("तिमी: लेऊ", "तँ: ले").inOrder()
    }

    @Test fun `janu goes gayo and back`() {
        assertThat(offers("गयौ")).containsExactly("तपाईं: जानुभयो", "तँ: गइस्").inOrder()
        assertThat(offers("गयो")).containsExactly("उहाँ: जानुभयो")
        assertThat(offers("गएन")).containsExactly("उहाँ: जानुभएन")
        assertThat(offers("जानुभयो")).containsExactly("तिमी: गयौ", "तँ: गइस्", "ऊ: गयो").inOrder()
        assertThat(offers("जान्छौ")).containsExactly("तपाईं: जानुहुन्छ", "तँ: जान्छस्").inOrder()
        assertThat(offers("जानुहोस्")).containsExactly("तिमी: जाऊ", "तँ: जा").inOrder()
        // जायो is no word.
        assertNoOffer("जायो", "जायौ")
    }

    @Test fun `to know is not to go`() {
        assertThat(offers("जान्नुहुन्छ")).containsExactly("तिमी: जान्छौ", "तँ: जान्छस्", "ऊ: जान्छ").inOrder()
        assertThat(offers("जान्दैन")).containsExactly("उहाँ: जान्नुहुन्न")
        assertThat(offers("जाँदैन")).containsExactly("उहाँ: जानुहुन्न")
    }

    @Test fun `lanu and laijanu borrow their past`() {
        assertThat(offers("लैजानुभयो")).containsExactly("तिमी: लग्यौ", "तँ: लगिस्", "ऊ: लग्यो").inOrder()
        assertThat(offers("लैजान्छौ")).containsExactly("तपाईं: लैजानुहुन्छ", "तँ: लैजान्छस्").inOrder()
        assertThat(offers("लैजानुहोस्")).containsExactly("तिमी: लैजाऊ", "तँ: लैजा").inOrder()
    }

    // ---- हुनु --------------------------------------------------------------------------------

    @Test fun `hunu is covered form by form`() {
        assertThat(offers("छौ")).containsExactly("तपाईं: हुनुहुन्छ", "तँ: छस्").inOrder()
        assertThat(offers("छस")).containsExactly("तपाईं: हुनुहुन्छ", "तिमी: छौ").inOrder()
        assertThat(offers("हौ")).containsExactly("तपाईं: हुनुहुन्छ", "तँ: होस्").inOrder()
        assertThat(offers("हुनुहुन्छ")).containsExactly("तिमी: छौ", "तँ: छस्", "ऊ: छ").inOrder()
        assertThat(offers("छैनौ")).containsExactly("तपाईं: हुनुहुन्न", "तँ: छैनस्").inOrder()
        assertThat(offers("हुनुहुन्न")).containsExactly("तिमी: छैनौ", "तँ: छैनस्", "ऊ: छैन").inOrder()
        assertThat(offers("थियौ")).containsExactly("तपाईं: हुनुहुन्थ्यो", "तँ: थिइस्").inOrder()
        assertThat(offers("थियो")).containsExactly("उहाँ: हुनुहुन्थ्यो")
        assertThat(offers("थिएन")).containsExactly("उहाँ: हुनुहुन्नथ्यो")
        assertThat(offers("भयौ")).containsExactly("तपाईं: हुनुभयो", "तँ: भइस्").inOrder()
        assertThat(offers("भयो")).containsExactly("उहाँ: हुनुभयो")
        assertThat(offers("हुनुभयो")).containsExactly("तिमी: भयौ", "तँ: भइस्", "ऊ: भयो").inOrder()
        assertThat(offers("हुनुहोस्")).containsExactly("तिमी: होऊ")
    }

    @Test fun `the plain words that are mostly said of things are left alone`() {
        // यो के हो, पैसा छैन, हुन्छ (all right), होस गर.
        assertNoOffer("छ", "हो", "छैन", "हुन्छ", "हुँदैन", "हुन्थ्यो", "होस", "भइसक्यो")
        // पानी पर्यो, भोक लाग्यो, पाँच बज्यो, मिल्छ, चल्छ, टाउको दुख्यो.
        assertNoOffer("पर्छ", "पर्यो", "लाग्यो", "लाग्छ", "मिल्छ", "मिल्यो", "बज्यो", "चल्छ", "दुख्यो")
        // भाउ घट्यो, घर भत्कियो, रोग फैलियो, and the same with a helper: चलिरहन्छ, लागिसक्यो.
        assertNoOffer("घट्यो", "भत्कियो", "फैलियो", "बिग्रन्छ", "चलिरहन्छ", "लागिसक्यो")
    }

    @Test fun `their respectful forms still lead back`() {
        assertThat(offers("लाग्नुभयो")).containsExactly("तिमी: लाग्यौ", "तँ: लागिस्", "ऊ: लाग्यो").inOrder()
        assertThat(offers("लाग्यौ")).containsExactly("तपाईं: लाग्नुभयो", "तँ: लागिस्").inOrder()
    }

    // ---- आउनु, पठाउनु ------------------------------------------------------------------------

    @Test fun `aunu and the causatives take u before the respectful ending`() {
        assertThat(offers("आयौ")).containsExactly("तपाईं: आउनुभयो", "तँ: आइस्").inOrder()
        assertThat(offers("आयो")).containsExactly("उहाँ: आउनुभयो")
        assertThat(offers("आउँछौ")).containsExactly("तपाईं: आउनुहुन्छ", "तँ: आउँछस्").inOrder()
        assertThat(offers("आउनुहोस्")).containsExactly("तिमी: आऊ", "तँ: आइज").inOrder()
        assertThat(offers("पठायौ")).containsExactly("तपाईं: पठाउनुभयो", "तँ: पठाइस्").inOrder()
        assertThat(offers("पठाउनुभयो")).containsExactly("तिमी: पठायौ", "तँ: पठाइस्", "ऊ: पठायो").inOrder()
        assertThat(offers("पठाउनुहोस्")).containsExactly("तिमी: पठाऊ", "तँ: पठा").inOrder()
        assertThat(offers("बनाएनौ")).containsExactly("तपाईं: बनाउनुभएन", "तँ: बनाइनस्").inOrder()
        assertThat(offers("ल्याउनुस्")).containsExactly("तिमी: ल्याऊ", "तँ: ल्या").inOrder()
        assertThat(offers("पियो")).containsExactly("उहाँ: पिउनुभयो")
    }

    @Test fun `the present is read however its nasal was typed`() {
        assertThat(offers("आउछ")).containsExactly("उहाँ: आउनुहुन्छ")
        assertThat(offers("आउन्छ")).containsExactly("उहाँ: आउनुहुन्छ")
        assertThat(offers("आउंछ")).containsExactly("उहाँ: आउनुहुन्छ")
        assertThat(offers("पठाउछौ")).containsExactly("तपाईं: पठाउनुहुन्छ", "तँ: पठाउँछस्").inOrder()
        assertThat(offers("आउदैन")).containsExactly("उहाँ: आउनुहुन्न")
    }

    @Test fun `a causative that shortens its vowel is known`() {
        assertThat(offers("लगायो")).containsExactly("उहाँ: लगाउनुभयो")
        assertThat(offers("नचायौ")).containsExactly("तपाईं: नचाउनुभयो", "तँ: नचाइस्").inOrder()
        assertThat(offers("हँसायो")).containsExactly("उहाँ: हँसाउनुभयो")
    }

    // ---- फर्कनु, रहनु ------------------------------------------------------------------------

    @Test fun `farkanu takes n in the present and i in the past`() {
        assertThat(offers("फर्कियो")).containsExactly("उहाँ: फर्कनुभयो")
        assertThat(offers("फर्क्यो")).containsExactly("उहाँ: फर्कनुभयो")
        assertThat(offers("फर्कन्छौ")).containsExactly("तपाईं: फर्कनुहुन्छ", "तँ: फर्कन्छस्").inOrder()
        assertThat(offers("फर्कनुभयो")).containsExactly("तिमी: फर्कियौ", "तँ: फर्किस्", "ऊ: फर्कियो").inOrder()
        assertThat(offers("बिर्सियौ")).containsExactly("तपाईं: बिर्सनुभयो", "तँ: बिर्सिस्").inOrder()
        assertThat(offers("निस्किएन")).containsExactly("उहाँ: निस्कनुभएन")
        assertThat(offers("सम्झँदैनौ")).containsExactly("तपाईं: सम्झनुहुन्न", "तँ: सम्झँदैनस्").inOrder()
        assertThat(offers("पर्खनुहोस्")).containsExactly("तिमी: पर्ख")
    }

    @Test fun `rahanu keeps its plain past short`() {
        assertThat(offers("रह्यो")).containsExactly("उहाँ: रहनुभयो")
        assertThat(offers("रहन्छ")).containsExactly("उहाँ: रहनुहुन्छ")
        assertThat(offers("चाहन्छौ")).containsExactly("तपाईं: चाहनुहुन्छ", "तँ: चाहन्छस्").inOrder()
        assertThat(offers("चाहनुहुन्छ")).containsExactly("तिमी: चाहन्छौ", "तँ: चाहन्छस्", "ऊ: चाहन्छ").inOrder()
    }

    // ---- Two verbs written as one ------------------------------------------------------------

    @Test fun `a verb with a helper goes the way of the helper`() {
        assertThat(offers("गरिदिनुहोस्")).containsExactly("तिमी: गरिदेऊ", "तँ: गरिदे").inOrder()
        assertThat(offers("गरिदियो")).containsExactly("उहाँ: गरिदिनुभयो")
        assertThat(offers("पठाइदिनुहोस्")).containsExactly("तिमी: पठाइदेऊ", "तँ: पठाइदे").inOrder()
        assertThat(offers("खाइसक्यौ")).containsExactly("तपाईं: खाइसक्नुभयो", "तँ: खाइसकिस्").inOrder()
        assertThat(offers("गरिसक्यो")).containsExactly("उहाँ: गरिसक्नुभयो")
        assertThat(offers("गइसक्यो")).containsExactly("उहाँ: गइसक्नुभयो")
        assertThat(offers("आइपुग्यो")).containsExactly("उहाँ: आइपुग्नुभयो")
        assertThat(offers("गरिरहन्छौ")).containsExactly("तपाईं: गरिरहनुहुन्छ", "तँ: गरिरहन्छस्").inOrder()
    }

    // ---- What is no verb ---------------------------------------------------------------------

    @Test fun `words that only end like a verb get nothing`() {
        // clean · police · that · rabbit · needle · person · day · why · passive
        assertNoOffer("स्वच्छ", "पुलिस", "त्यो", "खरायो", "सियो", "मान्छे", "दिन", "किन", "गरियो")
        // A person, polish and ice are spelled like मानिस्, पालिस् and आइस् without the halant.
        assertNoOffer("मानिस", "पालिस", "आइस")
        assertThat(offers("मानिस्")).containsExactly("तपाईं: मान्नुभयो", "तिमी: मान्यौ").inOrder()
        assertThat(offers("आइस्")).containsExactly("तपाईं: आउनुभयो", "तिमी: आयौ").inOrder()
        assertNoOffer("घर", "राम्रो", "नमस्ते", "धन्यवाद", "तपाईं", "", " ", "क", "Hello", "garyau")
    }

    @Test fun `forms that are not said to or of one person are left alone`() {
        // I do · I did · we do · they do · they did · done · doing · to do
        assertNoOffer("गर्छु", "गरें", "गरेँ", "गर्छौं", "गर्छौँ", "गर्छन्", "गरे", "गरेको", "गर्दै", "गर्नु", "गर्न")
    }

    // ---- The lists themselves ----------------------------------------------------------------

    @Test fun `no verb is listed under two patterns that would disagree`() {
        assertThat(VerbStems.consonant intersect VerbStems.loose).isEmpty()
        assertThat(VerbStems.consonant intersect VerbStems.looseH).isEmpty()
        assertThat(VerbStems.loose intersect VerbStems.looseH).isEmpty()
        assertThat(VerbStems.consonant intersect VerbStems.open).isEmpty()
        assertThat(VerbStems.seldomOfPeople - VerbStems.consonant - VerbStems.loose).isEmpty()
    }

    @Test fun `every listed stem is a clean Devanagari stem`() {
        val all = VerbStems.consonant + VerbStems.loose + VerbStems.looseH + VerbStems.open +
            VerbStems.causativeRoots + VerbStems.causativeBases
        for (stem in all) {
            assertThat(stem).isNotEmpty()
            assertThat(stem.all { it in '\u0900'..'\u097F' }).isTrue()
            // Stems are listed without the halant of the root.
            assertThat(stem.last()).isNotEqualTo('\u094D')
        }
    }

    @Test fun `every listed verb gives all its levels`() {
        for (stem in VerbStems.consonant) {
            assertThat(offers("$stem्यौ")).containsExactly("तपाईं: $stem्नुभयो", "तँ: ${stem}िस्").inOrder()
            assertThat(offers("$stem्नुहोस्")).containsExactly("तिमी: $stem", "तँ: $stem्").inOrder()
        }
        for (stem in VerbStems.loose) {
            assertThat(offers("${stem}न्छौ")).containsExactly("तपाईं: ${stem}नुहुन्छ", "तँ: ${stem}न्छस्").inOrder()
            assertThat(offers("${stem}ियौ")).containsExactly("तपाईं: ${stem}नुभयो", "तँ: ${stem}िस्").inOrder()
        }
        for (stem in VerbStems.looseH) {
            assertThat(offers("$stem्यौ")).containsExactly("तपाईं: ${stem}नुभयो", "तँ: ${stem}िस्").inOrder()
        }
        for (stem in VerbStems.open) {
            assertThat(offers("${stem}न्छौ")).containsExactly("तपाईं: ${stem}नुहुन्छ", "तँ: ${stem}न्छस्").inOrder()
        }
        for (stem in VerbStems.causativeRoots) {
            assertThat(offers("${stem}यौ")).containsExactly("तपाईं: ${stem}उनुभयो", "तँ: ${stem}इस्").inOrder()
        }
        for (base in VerbStems.causativeBases) {
            assertThat(offers("${base}ायौ")).containsExactly("तपाईं: ${base}ाउनुभयो", "तँ: ${base}ाइस्").inOrder()
        }
    }

    @Test fun `reading is quick enough to run on every word`() {
        val words = listOf("गर्नुभयो", "नमस्ते", "फर्कियो", "पठाइदिनुहोस्", "स्वच्छ", "हुनुहुन्छ", "काठमाडौं", "खानुभएन")
        val start = System.nanoTime()
        repeat(2_000) { for (word in words) Respect.read(word) }
        val perWordMicros = (System.nanoTime() - start) / 1_000 / (2_000 * words.size)
        // A generous bound: the keyboard reads one word per space bar.
        assertThat(perWordMicros).isLessThan(500)
    }
}
