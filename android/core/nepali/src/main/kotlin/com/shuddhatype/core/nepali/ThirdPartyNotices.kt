package com.shuddhatype.core.nepali

/**
 * Notices that have to travel with the app for material taken from other projects, kept beside
 * the code they cover so that the app can show them.
 *
 * The same text stands in `THIRD_PARTY_NOTICES.md` at the top of the Android project, for people
 * reading the source. A test holds the two together.
 */
object ThirdPartyNotices {
    /** The project the key table and the order-repair rules of [Preeti] are adapted from. */
    const val PREETI_SOURCE = "preeti2unicode"

    const val PREETI_SOURCE_AUTHORS = "Roj Tamang, Navraj Bhattarai"

    /**
     * The licence that project declares. It ships no licence file of its own, so this is the
     * standard text of the MIT licence with its authors named.
     */
    val PREETI_SOURCE_LICENCE: String = """
        MIT License

        Copyright (c) Roj Tamang, Navraj Bhattarai

        Permission is hereby granted, free of charge, to any person obtaining a copy
        of this software and associated documentation files (the "Software"), to deal
        in the Software without restriction, including without limitation the rights
        to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
        copies of the Software, and to permit persons to whom the Software is
        furnished to do so, subject to the following conditions:

        The above copyright notice and this permission notice shall be included in all
        copies or substantial portions of the Software.

        THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
        IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
        FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
        AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
        LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
        OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
        SOFTWARE.
    """.trimIndent()
}
