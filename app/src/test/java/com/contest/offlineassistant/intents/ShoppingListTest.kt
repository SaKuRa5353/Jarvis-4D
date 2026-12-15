package com.contest.offlineassistant.intents

import org.junit.Assert.assertEquals
import org.junit.Test

class ShoppingListTest {

    @Test
    fun findShoppingMatchesIgnoresCaseAndPunctuation() {
        val matches = IntentRouter.findShoppingMatches(
            listOf("Молоко 2,5%", "Хлеб"),
            "молоко"
        )

        assertEquals(listOf("Молоко 2,5%"), matches)
    }

    @Test
    fun findShoppingMatchesKeepsAmbiguousResults() {
        val matches = IntentRouter.findShoppingMatches(
            listOf("Молоко", "Молоко без лактозы", "Хлеб"),
            "молоко"
        )

        assertEquals(listOf("Молоко", "Молоко без лактозы"), matches)
    }

    @Test
    fun findShoppingMatchesReturnsEmptyForBlankQuery() {
        assertEquals(emptyList<String>(), IntentRouter.findShoppingMatches(listOf("Молоко"), "  "))
    }
}
