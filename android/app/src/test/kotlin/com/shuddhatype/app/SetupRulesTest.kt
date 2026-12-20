package com.shuddhatype.app

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SetupRulesTest {
    private val pkg = "com.shuddhatype.app"
    private val ours = "com.shuddhatype.app/com.shuddhatype.core.ime.ShuddhaInputMethodService"
    private val other = "com.example.keyboard/.LatinIME"

    @Test
    fun `a new install starts with switching the keyboard on`() {
        assertThat(SetupRules.stepFor(listOf(other), other, pkg)).isEqualTo(SetupStep.ENABLE)
        assertThat(SetupRules.stepFor(emptyList(), null, pkg)).isEqualTo(SetupStep.ENABLE)
    }

    @Test
    fun `once switched on the next step is choosing it`() {
        assertThat(SetupRules.stepFor(listOf(other, ours), other, pkg)).isEqualTo(SetupStep.SELECT)
        assertThat(SetupRules.stepFor(listOf(ours), null, pkg)).isEqualTo(SetupStep.SELECT)
        assertThat(SetupRules.stepFor(listOf(ours), "", pkg)).isEqualTo(SetupStep.SELECT)
    }

    @Test
    fun `set-up is finished when ShuddhaType is the keyboard in use`() {
        assertThat(SetupRules.stepFor(listOf(other, ours), ours, pkg)).isEqualTo(SetupStep.DONE)
    }

    @Test
    fun `switching the keyboard off again goes back to the first step`() {
        assertThat(SetupRules.stepFor(listOf(other), ours, pkg)).isEqualTo(SetupStep.ENABLE)
    }

    @Test
    fun `a keyboard from a package with a longer name is not mistaken for ours`() {
        val lookalike = "com.shuddhatype.app.fake/.Service"
        assertThat(SetupRules.belongsTo(lookalike, pkg)).isFalse()
        assertThat(SetupRules.stepFor(listOf(lookalike), lookalike, pkg)).isEqualTo(SetupStep.ENABLE)
        assertThat(SetupRules.belongsTo(ours, pkg)).isTrue()
        assertThat(SetupRules.belongsTo(null, pkg)).isFalse()
    }
}
