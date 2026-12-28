package dev.hermeskotlin.ui.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What stands of a long caption before its More. */
class CaptionStartTest {
    @Test
    fun itEndsWithASentenceWhereOneFits() {
        val text = "Hermes looks at the phone's screen now and then. It asks before it does, and shows what it saw in the chat."
        assertEquals("Hermes looks at the phone's screen now and then.", captionStart(text, room = 80))
        assertEquals("\u624B\u673A\u9501\u5B9A\u65F6\uFF0C".repeat(4) + "\u4E0D\u4F1A\u8BE2\u95EE\u3002", captionStart("\u624B\u673A\u9501\u5B9A\u65F6\uFF0C".repeat(4) + "\u4E0D\u4F1A\u8BE2\u95EE\u3002" + "\u624B\u673A".repeat(30), room = 40))
    }

    @Test
    fun aDotWithinASentenceDoesntEndIt() {
        val text = "Works with other apps, e.g. a calendar or a reader, on Android 3.5 and later wherever they let it in at all."
        assertEquals("Works with other apps, e.g. a calendar or a reader, on Android 3.5 and later\u2026", captionStart(text, room = 82))
    }

    @Test
    fun aLongFirstSentenceBreaksOffAfterAWord() {
        val text = "While the phone charges by the bed the screen turns dark red and shows the time, the next alarm and nothing else at all"
        val start = captionStart(text, room = 60)
        assertEquals("While the phone charges by the bed the screen turns dark red\u2026", captionStart(text, room = 61))
        assertTrue(start.endsWith("\u2026") && text.startsWith(start.dropLast(1)) && text[start.length - 1] == ' ', start)
    }

    @Test
    fun aShortOneIsWhole() = assertEquals("Off", captionStart("Off", room = 60))
}
