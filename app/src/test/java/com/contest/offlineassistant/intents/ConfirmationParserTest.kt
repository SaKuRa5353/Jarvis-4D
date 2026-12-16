package com.contest.offlineassistant.intents

import org.junit.Assert.assertEquals
import org.junit.Test

class ConfirmationParserTest {

    @Test
    fun recognizesAffirmativeAnswers() {
        assertEquals(ConfirmationAnswer.YES, ConfirmationParser.parse("Да, удали"))
        assertEquals(ConfirmationAnswer.YES, ConfirmationParser.parse("угу"))
    }

    @Test
    fun recognizesNegativeAnswers() {
        assertEquals(ConfirmationAnswer.NO, ConfirmationParser.parse("Нет, оставь"))
        assertEquals(ConfirmationAnswer.NO, ConfirmationParser.parse("не очищай"))
    }

    @Test
    fun asksAgainForUnclearAnswers() {
        assertEquals(ConfirmationAnswer.UNCLEAR, ConfirmationParser.parse("посмотрим"))
    }
}
