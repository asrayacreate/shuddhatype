package com.shuddhatype.core.nepali

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

class PreetiTest {

    /** Preeti as it is typed, and the Unicode it stands for. */
    private val words = listOf(
        "g]kfn" to "नेपाल", "sf7df08\"" to "काठमाण्डू", "sf7df8f}+" to "काठमाडौं", "lgdf{0f" to "निर्माण",
        "k|wfgdGqL" to "प्रधानमन्त्री", ";/sf/" to "सरकार", "ljBfno" to "विद्यालय", "lzIff" to "शिक्षा",
        "sfo{qmd" to "कार्यक्रम", ">L" to "श्री", "?kfGt/0f" to "रुपान्तरण", "x'G5" to "हुन्छ", "ub}{" to "गर्दै",
        "ug]{" to "गर्ने", "5}g" to "छैन", "eof]" to "भयो", "ufpF" to "गाउँ", "/fli6«o" to "राष्ट्रिय",
        ";+ljwfg" to "संविधान", ":jf:Yo" to "स्वास्थ्य", "dGqfno" to "मन्त्रालय", "sfof{no" to "कार्यालय",
        "lhNnf" to "जिल्ला", "k|b]z" to "प्रदेश", "gu/kflnsf" to "नगरपालिका", ";\"rgf" to "सूचना",
        "lgj]bg" to "निवेदन", "l;kmfl/;" to "सिफारिस", "ldlt" to "मिति", "1fg" to "ज्ञान", "pQ/" to "उत्तर",
        "zlQm" to "शक्ति", "qmd" to "क्रम", "k|lqmof" to "प्रक्रिया", "pmhf{" to "ऊर्जा", "emf]nf" to "झोला",
        "kmn" to "फल", "kmf]g" to "फोन", "b'Mv" to "दुःख", "s[lif" to "कृषि", "ef]ln" to "भोलि",
        "ljZjljBfno" to "विश्वविद्यालय", "cWoIf" to "अध्यक्ष", "k|ltlglw" to "प्रतिनिधि", "/fd|f]" to "राम्रो",
        "wGojfb" to "धन्यवाद", "gd:t]" to "नमस्ते", "ljBfyL{" to "विद्यार्थी", "k':ts" to "पुस्तक",
        ";DklQ" to "सम्पत्ति", "5fqj[lQ" to "छात्रवृत्ति", "cg';f/" to "अनुसार", "lg0f{o" to "निर्णय",
        "jif{" to "वर्ष", "wd{" to "धर्म", "zdf{" to "शर्मा", "k\"0f{" to "पूर्ण", "ug'{" to "गर्नु",
        "dfS;{" to "मार्क्स", "wfld{s" to "धार्मिक", "cfly{s" to "आर्थिक", "lgb]{zs" to "निर्देशक",
        "b[li6" to "दृष्टि", "kl08t" to "पण्डित", "a'l4" to "बुद्धि", "cfO{" to "आई", "P]g" to "ऐन",
        "cf}iflw" to "औषधि", "cf]7" to "ओठ", "k|]d" to "प्रेम", "l;+x" to "सिंह", "cfFvf" to "आँखा",
        "tkfO{+" to "तपाईं", "x'g'x'G5" to "हुनुहुन्छ", "cÌ" to "अन्न", "k|;Ì" to "प्रसन्न", "pTkfbg" to "उत्पादन",
        "a}+s" to "बैंक", "zf:q" to "शास्त्र", "OG›" to "इन्द्र", ":qL" to "स्त्री", ";+:s[t" to "संस्कृत",
        "s[i0f" to "कृष्ण", "lji0f'" to "विष्णु", ">]i7" to "श्रेष्ठ", "cyf{t\\" to "अर्थात्", "dxfg\\" to "महान्",
        "lrÝL" to "चिट्ठी", "kl§" to "पट्टि", "c•f" to "अड्डा", "uËf" to "गङ्गा", "zÍf" to "शङ्का", ";‹" to "सङ्घ",
        "a|Xd" to "ब्रह्म", "lrXg" to "चिह्न", "6«s" to "ट्रक", "åf/f" to "द्वारा", "a'4" to "बुद्ध", "nIdL" to "लक्ष्मी",
        "eQm" to "भक्त", "o'lQm" to "युक्ति", "rqm" to "चक्र", "6ØfS;L" to "ट्याक्सी", "Gofo" to "न्याय",
        "C0f" to "ऋण", "Clif" to "ऋषि", "b[Zo" to "दृश्य", "u[x" to "गृह", "¿k" to "रूप", "?v" to "रुख",
        "8fF8f" to "डाँडा", "vfFrf]" to "खाँचो", "j|t" to "व्रत", ";|f]t" to "स्रोत", "k|Zg" to "प्रश्न",
    )

    @Test
    fun `Preeti words read as Unicode`() {
        for ((preeti, unicode) in words) {
            assertWithMessage(preeti).that(Preeti.toUnicode(preeti)).isEqualTo(unicode)
        }
    }

    @Test
    fun `Unicode words come out as they are typed in Preeti`() {
        for ((preeti, unicode) in words) {
            assertWithMessage(unicode).that(Preeti.fromUnicode(unicode)).isEqualTo(preeti)
        }
    }

    @Test
    fun `a whole notice converts, punctuation and figures included`() {
        val preeti = "g]kfn ;/sf/, lzIff dGqfnosf] ldlt @)*#÷)(÷)^ sf] lg0f{o cg';f/ of] ;\"rgf k|sflzt ul/Psf] 5 ." +
            "\n;Dks{M )!–$@!!#$%, laxfg !)M#) ah]b]lv . s] tkfO{+nfO{ yfxf 5<"
        val unicode = "नेपाल सरकार, शिक्षा मन्त्रालयको मिति २०८३/०९/०६ को निर्णय अनुसार यो सूचना प्रकाशित गरिएको छ ।" +
            "\nसम्पर्कः ०१–४२११३४५, बिहान १०:३० बजेदेखि । के तपाईंलाई थाहा छ?"
        assertThat(Preeti.toUnicode(preeti)).isEqualTo(unicode)
    }

    @Test
    fun `the keys the old table had wrong draw what the font draws`() {
        // - and _ are the brackets; the old table read both as a dash.
        assertThat(Preeti.toUnicode("-s_")).isEqualTo("(क)")
        assertThat(Preeti.toUnicode("pkbkmf -!_")).isEqualTo("उपदफा (१)")
        // ° is ड्ढ, a conjunct Nepali has; the old table read it as ङ्ढ, which it has not.
        assertThat(Preeti.toUnicode("a'°f")).isEqualTo("बुड्ढा")
        assertThat(Preeti.fromUnicode("(क) बुड्ढा")).isEqualTo("-s_ a'°f")
    }

    @Test
    fun `the right half m finds its letter behind a sign or the stroke of ra`() {
        // ि is typed first: अफिस used to come out as अपिmस.
        assertThat(Preeti.toUnicode("clkm;")).isEqualTo("अफिस")
        assertThat(Preeti.toUnicode("lkmtf{")).isEqualTo("फिर्ता")
        assertThat(Preeti.toUnicode("lemsf")).isEqualTo("झिका")
        // Signs on the stem are typed before the hook by careful typists, after it by others.
        assertThat(Preeti.toUnicode("k]ml/")).isEqualTo("फेरि")
        assertThat(Preeti.toUnicode("km]l/")).isEqualTo("फेरि")
        assertThat(Preeti.toUnicode("k'mn")).isEqualTo("फुल")
        assertThat(Preeti.toUnicode("e}Fm")).isEqualTo("झैँ")
        assertThat(Preeti.toUnicode("q]mtf")).isEqualTo("क्रेता")
        assertThat(Preeti.toUnicode("k|mfG;")).isEqualTo("फ्रान्स")
        assertThat(Preeti.toUnicode("pmFs")).isEqualTo("ऊँक")
    }

    @Test
    fun `signs on the stem are written before the right half`() {
        assertThat(Preeti.fromUnicode("फेरि")).isEqualTo("k]ml/")
        assertThat(Preeti.fromUnicode("फुल")).isEqualTo("k'mn")
        assertThat(Preeti.fromUnicode("झैँ")).isEqualTo("e}Fm")
        assertThat(Preeti.fromUnicode("क्रेता")).isEqualTo("q]mtf")
        // What stands beside the letter comes after it.
        assertThat(Preeti.fromUnicode("फाँट")).isEqualTo("kmfF6")
        assertThat(Preeti.fromUnicode("फोन")).isEqualTo("kmf]g")
        assertThat(Preeti.fromUnicode("फ्रिज")).isEqualTo("lk|mh")
        assertThat(Preeti.fromUnicode("तर्फ")).isEqualTo("tkm{")
    }

    @Test
    fun `the reph may be typed before or after the sign below`() {
        assertThat(Preeti.toUnicode("ug'{")).isEqualTo("गर्नु")
        assertThat(Preeti.toUnicode("ug{'")).isEqualTo("गर्नु")
        assertThat(Preeti.toUnicode("k]|d")).isEqualTo("प्रेम")
        assertThat(Preeti.toUnicode("s+f")).isEqualTo("कां")
    }

    @Test
    fun `the r that keeps its shape before ya`() {
        assertThat(Preeti.toUnicode("u¥of]")).isEqualTo("गर्\u200Dयो")
        assertThat(Preeti.fromUnicode("गर्\u200Dयो")).isEqualTo("u¥of]")
        assertThat(Preeti.fromUnicode("पुर्\u200Dयाउनु")).isEqualTo("k'¥ofpg'")
        // Without the joiner it is an ordinary reph over य.
        assertThat(Preeti.fromUnicode("गर्यो")).isEqualTo("uof]{")
        assertThat(Preeti.toUnicode("uof]{")).isEqualTo("गर्यो")
        // ि in front of it hops over the whole conjunct, joiner and all.
        assertThat(Preeti.fromUnicode("र्\u200Dयि")).isEqualTo("l¥o")
        assertThat(Preeti.toUnicode("l¥o")).isEqualTo("र्\u200Dयि")
    }

    @Test
    fun `the visarga key is a colon after a figure, a space or nothing`() {
        assertThat(Preeti.toUnicode("!)M#) ah]")).isEqualTo("१०:३० बजे")
        assertThat(Preeti.toUnicode("gfd M /fd")).isEqualTo("नाम : राम")
        assertThat(Preeti.toUnicode("M")).isEqualTo(":")
        assertThat(Preeti.toUnicode("s\nM v")).isEqualTo("क\n: ख")
        // After a letter it stays the visarga: nothing tells दुःख from a label.
        assertThat(Preeti.toUnicode("b'Mv k|foM")).isEqualTo("दुःख प्रायः")
        assertThat(Preeti.toUnicode("sf7df8f}FM")).isEqualTo("काठमाडौँः")
    }

    @Test
    fun `Devanagari already in the text is left alone`() {
        assertThat(Preeti.toUnicode("किताब र g]kfn")).isEqualTo("किताब र नेपाल")
        assertThat(Preeti.toUnicode("शक्ति")).isEqualTo("शक्ति")
        // A second pass over converted text keeps its words.
        val once = Preeti.toUnicode("k|wfgdGqL sfof{no")
        assertThat(Preeti.toUnicode(once)).isEqualTo(once)
    }

    @Test
    fun `text read as Latin-1 converts like text read as Windows-1252`() {
        assertThat(Preeti.toUnicode("c\u0095f")).isEqualTo(Preeti.toUnicode("c•f"))
        assertThat(Preeti.toUnicode("G\u009B")).isEqualTo("न्द्र")
        assertThat(Preeti.toUnicode("\u0089ofn")).isEqualTo("झ्याल")
        assertThat(Preeti.toUnicode("\u0084'j")).isEqualTo("ध्रुव")
    }

    @Test
    fun `i-matra goes in front of the conjunct and the reph behind the syllable`() {
        assertThat(Preeti.fromUnicode("स्थिति")).isEqualTo("l:ylt")
        assertThat(Preeti.fromUnicode("राष्ट्रिय")).isEqualTo("/fli6«o")
        assertThat(Preeti.fromUnicode("केन्द्रित")).isEqualTo("s]lG›t")
        assertThat(Preeti.fromUnicode("निर्माण")).isEqualTo("lgdf{0f")
        assertThat(Preeti.fromUnicode("विद्यार्थी")).isEqualTo("ljBfyL{")
        assertThat(Preeti.fromUnicode("कर्पोरेसन")).isEqualTo("skf]{/];g")
        assertThat(Preeti.fromUnicode("वर्षौं")).isEqualTo("jiff}{+")
        assertThat(Preeti.fromUnicode("आर्द्र")).isEqualTo("cf›{")
        // A letter that stands apart with a halant keeps ि behind it, as it is drawn.
        assertThat(Preeti.fromUnicode("सङ्क्षिप्त")).isEqualTo(";ª\\lIfKt")
        assertThat(Preeti.toUnicode(";ª\\lIfKt")).isEqualTo("सङ्क्षिप्त")
    }

    @Test
    fun `letters without a glyph of their own are a half form and the stem`() {
        assertThat(Preeti.fromUnicode("ण")).isEqualTo("0f")
        assertThat(Preeti.fromUnicode("षा")).isEqualTo("iff")
        assertThat(Preeti.fromUnicode("क्षि")).isEqualTo("lIf")
        assertThat(Preeti.fromUnicode("क्षेत्र")).isEqualTo("If]q")
        assertThat(Preeti.fromUnicode("वर्ण्")).isEqualTo("j0f{\\")
        assertThat(Preeti.toUnicode("iff If]q lIf j0f{\\")).isEqualTo("षा क्षेत्र क्षि वर्ण्")
    }

    @Test
    fun `conjuncts take the glyph the font has, then half forms, then a halant`() {
        assertThat(Preeti.fromUnicode("त्र्यम्बक")).isEqualTo("qØDas")
        assertThat(Preeti.fromUnicode("तत्त्व")).isEqualTo("tTTj")
        assertThat(Preeti.fromUnicode("उज्ज्वल")).isEqualTo("pHHjn")
        assertThat(Preeti.fromUnicode("आकाङ्क्षा")).isEqualTo("cfsfª\\Iff")
        assertThat(Preeti.fromUnicode("उद्घाटन")).isEqualTo("p¢f6g")
        assertThat(Preeti.fromUnicode("हिँड्नु")).isEqualTo("lxF8\\g'")
        assertThat(Preeti.fromUnicode("ड्राइभर")).isEqualTo("8«fOe/")
        assertThat(Preeti.fromUnicode("ह्रास")).isEqualTo("x|f;")
        assertThat(Preeti.fromUnicode("शय्या")).isEqualTo("zoØf")
        assertThat(Preeti.fromUnicode("आफ्नो")).isEqualTo("cfˆgf]")
        assertThat(Preeti.fromUnicode("झ्याल")).isEqualTo("‰ofn")
    }

    @Test
    fun `a joiner asks for a half form and a non-joiner for the halant`() {
        assertThat(Preeti.fromUnicode("क्\u200D")).isEqualTo("S")
        assertThat(Preeti.fromUnicode("क्\u200Cष")).isEqualTo("s\\if")
        assertThat(Preeti.fromUnicode("क्ष")).isEqualTo("If")
        // त्त has no half form of its own.
        assertThat(Preeti.fromUnicode("त्त्\u200D")).isEqualTo("Q\\")
        assertThat(Preeti.fromUnicode("ज्ञ्\u200D")).isEqualTo("¡")
        // A joiner with nothing to shape is not something the font can draw.
        assertThat(Preeti.fromUnicode("क\u200Dख\u200C")).isEqualTo("sv")
    }

    @Test
    fun `figures of both scripts come out as the keys for Devanagari figures`() {
        assertThat(Preeti.fromUnicode("२०८३/०९/०६")).isEqualTo("@)*#÷)(÷)^")
        assertThat(Preeti.fromUnicode("2083/09/06")).isEqualTo("@)*#÷)(÷)^")
        assertThat(Preeti.fromUnicode("समय 10:30 बजे")).isEqualTo(";do !)M#) ah]")
        assertThat(Preeti.fromUnicode("मिति: २०८३-०९-०६")).isEqualTo("ldltM @)*#–)(–)^")
        assertThat(Preeti.fromUnicode("रु. ५००, ५०%")).isEqualTo("?= %)), %)Ü")
        assertThat(Preeti.fromUnicode("क+ख=ग")).isEqualTo("s±vÖu")
    }

    @Test
    fun `punctuation takes the key that draws it`() {
        assertThat(Preeti.fromUnicode("के हो? हो! छ; छ।")).isEqualTo("s] xf]< xf]Û 5Ù 5.")
        assertThat(Preeti.fromUnicode("दुःख ॐ ऽ ॥")).isEqualTo("b'Mv ç ˜ ..")
        assertThat(Preeti.fromUnicode("आ-आफ्नो…")).isEqualTo("cf–cfˆgf]===")
        assertThat(Preeti.toUnicode("s] xf]< xf]Û 5Ù 5. ç ˜")).isEqualTo("के हो? हो! छ; छ। ॐ ऽ")
    }

    @Test
    fun `straight quotes open and close`() {
        assertThat(Preeti.fromUnicode("\"राम\" र 'श्याम'")).isEqualTo("æ/fdÆ / …ZofdÚ")
        assertThat(Preeti.fromUnicode("“राम” र ‘श्याम’")).isEqualTo("æ/fdÆ / …ZofdÚ")
        assertThat(Preeti.fromUnicode("(\"क\")")).isEqualTo("-æsÆ_")
        assertThat(Preeti.toUnicode("æ/fdÆ / …ZofdÚ")).isEqualTo("“राम” र ‘श्याम’")
    }

    @Test
    fun `English words, addresses and links stay as they are`() {
        assertThat(Preeti.fromUnicode("PDFमा छ")).isEqualTo("PDFdf 5")
        assertThat(Preeti.fromUnicode("इमेल: ram.thapa@example.com मा")).isEqualTo("Od]nM ram.thapa@example.com df")
        assertThat(Preeti.fromUnicode("COVID-19 को खोप")).isEqualTo("COVID-19 sf] vf]k")
        assertThat(Preeti.fromUnicode("50 kg चामल")).isEqualTo("%) kg rfdn")
        assertThat(Preeti.fromUnicode("https://example.com/a?b=1 हेर्नुहोस्")).isEqualTo("https://example.com/a?b=1 x]g'{xf];\\")
        // The full stop after an English word is the sentence's, not the word's.
        assertThat(Preeti.fromUnicode("Hello, world.")).isEqualTo("Hello, world=")
        assertThat(Preeti.fromUnicode("@ram र #tag")).isEqualTo("@ram / #tag")
    }

    @Test
    fun `what neither side knows passes through`() {
        assertThat(Preeti.toUnicode("")).isEmpty()
        assertThat(Preeti.fromUnicode("")).isEmpty()
        assertThat(Preeti.toUnicode("   \n\t")).isEqualTo("   \n\t")
        assertThat(Preeti.fromUnicode("   \n\t")).isEqualTo("   \n\t")
        assertThat(Preeti.toUnicode("–—€")).isEqualTo("–—€")
        // Letters Preeti never had: ळ, and the dot of ड़.
        assertThat(Preeti.fromUnicode("ळ ड़")).isEqualTo("ळ 8़")
        assertThat(Preeti.fromUnicode("😀 क")).isEqualTo("😀 s")
        // Signs with no letter to sit on are still written.
        assertThat(Preeti.fromUnicode("ा े ्")).isEqualTo("f ] \\")
        assertThat(Preeti.fromUnicode("अं अः आँ ऐं")).isEqualTo("c+ cM cfF P]+")
    }

    @Test
    fun `loan-word vowels`() {
        assertThat(Preeti.fromUnicode("डॉक्टर ऑफिस")).isEqualTo("8f‘S6/ cf‘lkm;")
        assertThat(Preeti.toUnicode("8f‘S6/ cf‘lkm;")).isEqualTo("डॉक्टर ऑफिस")
    }

    @Test
    fun `spellings damaged by an older converter come back whole`() {
        val damaged = listOf(
            "अर्काे" to "अर्को", "हँुदा" to "हुँदा", "काठमाडाैं" to "काठमाडौं", "केन्दि्रत" to "केन्द्रित",
            "गु्रप" to "ग्रुप", "थुपै्र" to "थुप्रै", "सधंै" to "सधैं", "गर्नेे" to "गर्ने", "नंं" to "नं", "अौं" to "औं",
        )
        for ((bad, good) in damaged) {
            assertWithMessage(bad).that(Preeti.toUnicode(Preeti.fromUnicode(bad))).isEqualTo(good)
        }
    }

    @Test
    fun `every word of the letters, the numbers and the verbs survives the round trip`() {
        val corpus = LinkedHashSet<String>()
        val word = Regex("[\\u0900-\\u097F\\u200C\\u200D]+")
        for (letter in LetterTemplates.BUILT_IN) word.findAll(letter.name + " " + letter.body).mapTo(corpus) { it.value }
        for (n in 0..100) word.findAll(NepaliNumber.toWords(n.toString()).orEmpty()).mapTo(corpus) { it.value }
        word.findAll(NepaliNumber.toWords("987654321").orEmpty()).mapTo(corpus) { it.value }
        for (month in 1..12) corpus += NepaliDate.monthName(month)
        for (day in 0..6) corpus += NepaliDate.weekdayName(day)
        val endings = listOf("्छ", "्यो", "्नुभयो", "्दैन", "िन्छ", "ेको", "्नुहोस्", "िस्", "्यौ", "ाउँछ", "्थ्यो", "ौँ")
        for (stem in VerbStems.consonant + VerbStems.loose) for (ending in endings) corpus += stem + ending
        for (stem in VerbStems.open) for (ending in listOf("न्छ", "यो", "नुभयो", "ँदैन", "एको", "इस्")) corpus += stem + ending
        for ((_, unicode) in words) corpus += unicode
        assertThat(corpus.size).isAtLeast(4000)

        for (unicode in corpus) {
            val preeti = Preeti.fromUnicode(unicode)
            assertWithMessage("Devanagari left in $unicode").that(Preeti.looksLikeUnicode(preeti)).isFalse()
            assertWithMessage("$unicode typed as $preeti").that(Preeti.toUnicode(preeti)).isEqualTo(unicode)
        }
    }

    @Test
    fun `the ready letters convert whole and come back the same`() {
        for (letter in LetterTemplates.BUILT_IN) {
            val preeti = Preeti.fromUnicode(letter.body)
            assertWithMessage(letter.name).that(Preeti.signsPreetiLacks(letter.body)).isEmpty()
            assertWithMessage(letter.name).that(Preeti.looksLikeUnicode(preeti)).isFalse()
            assertWithMessage(letter.name).that(Preeti.toUnicode(preeti)).isEqualTo(asPreetiKeepsIt(letter.body))
        }
    }

    /**
     * What a round trip through the font is allowed to change: figures become Devanagari, the
     * hyphen a dash, square brackets round ones, the bar a danda, and a colon behind a word is
     * the visarga it is drawn as.
     */
    private fun asPreetiKeepsIt(unicode: String): String = buildString {
        for ((i, c) in unicode.withIndex()) {
            val before = unicode.getOrNull(i - 1)
            append(
                when (c) {
                    in '0'..'9' -> '०' + (c - '0')
                    '-' -> '–'
                    '[', '{' -> '('
                    ']', '}' -> ')'
                    '|' -> '।'
                    '_' -> '.'
                    ':' -> if (before == null || before.isWhitespace() || before.isDigit()) ':' else 'ः'
                    else -> c
                },
            )
        }
    }

    @Test
    fun `signs the font lacks take the nearest it has`() {
        assertThat(Preeti.fromUnicode("[नाम] {क} | नाम: ____")).isEqualTo("-gfd_ -s_ . gfdM ====")
        assertThat(Preeti.toUnicode("-gfd_ -s_ . gfdM ====")).isEqualTo("(नाम) (क) । नामः ....")
    }

    @Test
    fun `signs the font cannot draw at all are reported, each once`() {
        assertThat(Preeti.signsPreetiLacks("नाम* #१ & राम • ५° * #")).isEqualTo("*#&•°")
        assertThat(Preeti.fromUnicode("नाम* #१")).isEqualTo("gfd* #!")
        // Everything here has a key, or is nothing the font would draw differently.
        assertThat(Preeti.signsPreetiLacks("नमस्ते, के छ? (क) × ख — ग – घ… \"ङ\" [च] | ५०% १/२ ॐ")).isEmpty()
        // English is the reader's to set in another font; only the lone sign counts.
        assertThat(Preeti.signsPreetiLacks("ram@example.com र A&B & #tag")).isEqualTo("&")
        assertThat(Preeti.signsPreetiLacks("")).isEmpty()
    }

    @Test
    fun `what looks like Preeti and what is Unicode already`() {
        assertThat(Preeti.looksLikePreeti("g]kfn ;/sf/")).isTrue()
        assertThat(Preeti.looksLikePreeti("@)*#")).isTrue()
        // Mixed: a document converted in part still has Preeti in it.
        assertThat(Preeti.looksLikePreeti("नेपाल ;/sf/")).isTrue()
        // Unicode with its own punctuation and figures is not Preeti: converting would wreck it.
        assertThat(Preeti.looksLikePreeti("नमस्ते, के छ? मिति 2083/09/06.")).isFalse()
        assertThat(Preeti.looksLikePreeti("नेपाल")).isFalse()
        assertThat(Preeti.looksLikePreeti("")).isFalse()
        assertThat(Preeti.looksLikePreeti("   \n")).isFalse()

        assertThat(Preeti.looksLikeUnicode("नेपाल")).isTrue()
        assertThat(Preeti.looksLikeUnicode("Nepal नेपाल")).isTrue()
        assertThat(Preeti.looksLikeUnicode("g]kfn ;/sf/")).isFalse()
        assertThat(Preeti.looksLikeUnicode("2083/09/06")).isFalse()
        assertThat(Preeti.looksLikeUnicode("")).isFalse()
    }

    @Test
    fun `a long document converts quickly both ways`() {
        val line = "g]kfn ;/sf/, lzIff dGqfnosf] ldlt @)*#÷)(÷)^ sf] lg0f{o cg';f/ of] ;\"rgf k|sflzt ul/Psf] 5 .\n"
        val preeti = line.repeat(60_000 / line.length + 1)
        assertThat(preeti.length).isAtLeast(60_000)

        val started = System.nanoTime()
        val unicode = Preeti.toUnicode(preeti)
        val back = Preeti.fromUnicode(unicode)
        val millis = (System.nanoTime() - started) / 1_000_000

        assertThat(back).isEqualTo(preeti)
        assertThat(millis).isLessThan(3_000)
    }

    @Test
    fun `a page of figures and signs does not cost its length squared`() {
        val figures = "9841234567-".repeat(6_000)
        val started = System.nanoTime()
        val preeti = Preeti.fromUnicode(figures)
        val lone = Preeti.fromUnicode("@".repeat(60_000) + "a" + "-".repeat(60_000))
        val millis = (System.nanoTime() - started) / 1_000_000

        assertThat(preeti).startsWith("(*$!@#$%^&–")
        assertThat(preeti).hasLength(figures.length)
        assertThat(lone).hasLength(120_001)
        assertThat(millis).isLessThan(2_000)
    }

    @Test
    fun `a page of one key does not cost its length squared`() {
        // A rule of colons is a page of half letters; the others are what a stuck key leaves.
        val pages = listOf(":", "S", "l", "f", "m", "{", "km", "lS", "F", "]", "+f", "S{", "Qm", "\\")
        val started = System.nanoTime()
        for (key in pages) {
            val page = key.repeat(60_000 / key.length)
            assertWithMessage(key).that(Preeti.toUnicode(page)).isNotEmpty()
            assertWithMessage(key).that(Preeti.toUnicode(page + "{ l" + page)).isNotEmpty()
        }
        val millis = (System.nanoTime() - started) / 1_000_000
        assertThat(millis).isLessThan(6_000)
    }

    @Test
    fun `Unicode text with Preeti between its words converts in one pass`() {
        val mixed = "नेपाल ;/sf/ ".repeat(5_000)
        val started = System.nanoTime()
        val unicode = Preeti.toUnicode(mixed)
        val millis = (System.nanoTime() - started) / 1_000_000

        assertThat(unicode).startsWith("नेपाल सरकार नेपाल सरकार ")
        assertThat(millis).isLessThan(3_000)
    }
}
