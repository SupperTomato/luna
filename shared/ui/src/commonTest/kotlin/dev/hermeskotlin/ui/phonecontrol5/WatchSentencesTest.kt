package dev.hermeskotlin.ui.phonecontrol5

import kotlin.test.Test
import kotlin.test.assertEquals

class WatchSentencesTest {

    @Test
    fun wordsWrittenAsTagsReadAsSentences() {
        assertEquals(
            "Live. Experimental. Watch only: touching it does nothing.",
            watchSentences(listOf("Live", "Experimental", "Watch only: touching it does nothing.")),
        )
        assertEquals("Experimental.", watchSentences(listOf("Experimental")))
    }

    @Test
    fun chineseSentencesStandWithoutSpacesBetweenThem() {
        assertEquals(
            "实时。实验性。仅供观看：触摸不会有任何作用。",
            watchSentences(listOf("实时", "实验性", "仅供观看：触摸不会有任何作用。")),
        )
    }
}
