package dev.hermeskotlin.ui.composer3

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a sheet goes on showing while it slides away, and how one opening is told from the next. */
class SheetSubjectTest {

    @Test
    fun itKeepsWhatItWasOpenForUntilTheNextOpening() {
        val about = SheetSubject<String>()
        assertNull(about.follow(null).now)

        assertEquals("job", about.follow("job").now)
        val opening = about.time
        // Changed while it is open: still the same opening, so what is typed in it stays.
        assertEquals("job, sending", about.follow("job, sending").now)
        assertEquals(opening, about.time)

        assertEquals("job, sending", about.follow(null).now)
        assertEquals(opening, about.time)

        // The same thing again is another opening.
        assertEquals("job", about.follow("job").now)
        assertEquals(opening + 1, about.time)
    }
}
