package com.contest.offlineassistant.stt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {
    @Test
    fun matchesWakeWordWithPunctuationAndCaseDifferences() {
        assertTrue(WakeWordMatcher.matches("ДЖАРВИС!"))
        assertTrue(WakeWordMatcher.matches("эй, Джарвис"))
    }

    @Test
    fun acceptsCommonRecognitionVariantsButNotPartialWords() {
        assertTrue(WakeWordMatcher.matches("джарвес"))
        assertTrue(WakeWordMatcher.matches("жарвис"))
        assertFalse(WakeWordMatcher.matches("джарвисом"))
        assertFalse(WakeWordMatcher.matches("ассистент"))
    }
}
