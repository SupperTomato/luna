package dev.hermeskotlin.ui.chat

import kotlin.test.Test
import kotlin.test.assertEquals

/** What a diff says where it leaves lines out: the name of the part it goes on in, never the bare numbers. */
class HunkPlaceTest {
    @Test
    fun theNameAfterTheNumbersIsKept() {
        assertEquals("class Itinerary", hunkPlace("@@ -40,3 +40,4 @@ class Itinerary"))
        // A merge's header has three signs on either side.
        assertEquals("fun days()", hunkPlace("@@@ -1,2 -1,2 +1,3 @@@ fun days()"))
    }

    @Test
    fun numbersAloneSayNothing() {
        for (header in listOf("@@ -1 +1 @@", "@@ -1,4 +1,9 @@ ", "@@", "")) assertEquals("", hunkPlace(header), "of \"$header\"")
    }
}
