package com.contest.offlineassistant.tts

import org.junit.Assert.assertEquals
import org.junit.Test

class TtsManagerTest {

    @Test
    fun appliesRussianPronunciationOverridesWithoutChangingOtherWords() {
        assertEquals(
            "заме\u0301тки Семён и книга",
            prepareRussianSpeech("заметки Семен и книга")
        )
    }
}
