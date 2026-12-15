package com.contest.offlineassistant.intents

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteEditingTest {

    @Test
    fun exactNoteMatchTakesPriorityOverPartialMatches() {
        val matches = IntentRouter.findNoteMatches(
            listOf("купить молоко", "купить молоко и хлеб"),
            "КУПИТЬ молоко"
        )

        assertEquals(listOf("купить молоко"), matches)
    }

    @Test
    fun partialNoteMatchReturnsAllCandidates() {
        val matches = IntentRouter.findNoteMatches(
            listOf("купить молоко", "купить хлеб", "позвонить врачу"),
            "купить"
        )

        assertEquals(listOf("купить молоко", "купить хлеб"), matches)
    }

    @Test
    fun blankNoteQueryReturnsNoMatches() {
        assertEquals(emptyList<String>(), IntentRouter.findNoteMatches(listOf("купить молоко"), "  "))
    }
}
