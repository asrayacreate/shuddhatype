package com.shuddhatype.core.nepali

import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test

/** The notice the app shows and the notice in the source tree say the same thing. */
class ThirdPartyNoticesTest {
    private val file = File("../../THIRD_PARTY_NOTICES.md").readText()

    @Test
    fun `the notice file carries the licence text the app shows, word for word`() {
        assertThat(file).contains(ThirdPartyNotices.PREETI_SOURCE_LICENCE)
    }

    @Test
    fun `the notice file names the project and its authors as the app does`() {
        assertThat(file).contains("## " + ThirdPartyNotices.PREETI_SOURCE)
        assertThat(file).contains("Authors: " + ThirdPartyNotices.PREETI_SOURCE_AUTHORS)
    }

    @Test
    fun `the licence text names the authors and keeps both of its required parts`() {
        val licence = ThirdPartyNotices.PREETI_SOURCE_LICENCE
        assertThat(licence).startsWith("MIT License")
        assertThat(licence).contains("Copyright (c) " + ThirdPartyNotices.PREETI_SOURCE_AUTHORS)
        assertThat(licence).contains("Permission is hereby granted, free of charge")
        assertThat(licence).contains("The above copyright notice and this permission notice shall be included")
        assertThat(licence).endsWith("SOFTWARE.")
        // Shown in a narrow dialog: no line of it is indented or left with trailing space.
        assertThat(licence.lines().none { it.startsWith(" ") || it.endsWith(" ") }).isTrue()
    }
}
