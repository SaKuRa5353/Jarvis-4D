package com.contest.offlineassistant.stt

object WakeWordMatcher {
    private val acceptedWords = setOf("джарвис", "джарвес", "жарвис")
    val grammar: String = acceptedWords.joinToString(
        prefix = "[",
        postfix = "]",
        separator = ",",
        transform = { "\"$it\"" }
    )

    fun matches(text: String): Boolean =
        text.lowercase()
            .split(Regex("[^а-яё]+"))
            .any { it in acceptedWords }
}
