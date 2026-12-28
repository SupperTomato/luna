package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.designsystem.icons.Archive
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pin
import kotlin.test.Test
import kotlin.test.assertEquals

class SwipeRowActionsTest {

    @Test
    fun oneActionOnBothSidesIsOfferedToScreenReadersOnce() {
        val read = SwipeAction("Mark read", Glyphs.Check, SwipeKind.Pin) {}
        assertEquals(listOf("Mark read"), readerActions(read, read).map { it.label })
    }

    @Test
    fun aSessionRowsTwoActionsAreBothOffered() {
        val pin = SwipeAction("Pin", Glyphs.Pin, SwipeKind.Pin) {}
        val archive = SwipeAction("Archive", Glyphs.Archive, SwipeKind.Archive) {}
        assertEquals(listOf("Pin", "Archive"), readerActions(pin, archive).map { it.label })
        assertEquals(listOf("Archive"), readerActions(null, archive).map { it.label })
        assertEquals(emptyList(), readerActions(null, null))
    }
}
