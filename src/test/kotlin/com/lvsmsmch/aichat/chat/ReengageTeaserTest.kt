package com.lvsmsmch.aichat.chat

import com.lvsmsmch.aichat.chat.network.AiMessageGeneratorUtil
import kotlin.test.*

class ReengageTeaserTest {
    private fun clean(raw: String) = AiMessageGeneratorUtil.cleanTeaser(raw, "Makima")

    @Test
    fun keepsPlainLine() {
        assertEquals("Ты так и не ответил про кофе.", clean("Ты так и не ответил про кофе."))
    }

    @Test
    fun dropsActionsQuotesAndName() {
        assertEquals("So you just left me hanging?", clean("Makima: \"*tilts head* So you just left me hanging?\""))
        assertEquals("Скучно без тебя.", clean("«Скучно без тебя.» *вздыхает*"))
    }

    @Test
    fun rejectsEmptyAndTooLong() {
        assertNull(clean("*smiles*"))
        assertNull(clean("a".repeat(201)))
    }
}
