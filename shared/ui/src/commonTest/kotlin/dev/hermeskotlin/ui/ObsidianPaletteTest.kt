package dev.hermeskotlin.ui

import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.ui.components.PaletteItem
import dev.hermeskotlin.ui.components.paletteHighlightRanges
import dev.hermeskotlin.ui.components.paletteMatches
import kotlin.test.Test
import kotlin.test.assertEquals

class ObsidianPaletteTest {
    private fun item(title: String, aliases: String = "") = PaletteItem("Actions", title, Glyphs.Search, keywords = aliases) {}

    @Test fun exactDestinationBeatsRelatedCommands() {
        val list = listOf(item("Models for this session"), item("Settings › Chats › Models"), item("Switch", "models"))
        assertEquals(listOf(list[1], list[0], list[2]), paletteMatches("models", list))
        assertEquals(list[0], paletteMatches("models for", list).single())
    }

    @Test fun allPartsOfThePathCanBeFoundWithPastedSpacing() {
        val list = listOf(item("Settings › Voice › Read aloud", "speaker"), item("Settings › Chat › Reading"))
        assertEquals(listOf(list[0]), paletteMatches("  read\t Voice\n speaker  ", list))
        assertEquals(listOf(0..3, 5..9), paletteHighlightRanges("Read aloud", "ALoUd\tread"))
        assertEquals(list, paletteMatches("\t \n", list))
    }
}
