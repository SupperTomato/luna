package dev.hermeskotlin.ui.plugins

import dev.hermeskotlin.core.plugins.DashboardPlugin
import kotlin.test.Test
import kotlin.test.assertEquals

/** The two parts of the Plugins page: what was installed on the gateway comes first, and nothing is lost between them. */
class PluginPartsTest {

    private fun plugin(name: String, source: String) = DashboardPlugin(name, source = source)

    @Test
    fun theInstalledOnesComeBeforeWhatShipsWithHermes() {
        val board = plugin("board", "bundled")
        val garden = plugin("garden", "user")
        val medals = plugin("medals", "bundled")
        // A source this app doesn't know: it isn't Hermes's own, so somebody put it there.
        val shed = plugin("shed", "project")
        assertEquals(
            listOf(PluginOrigin.Installed to listOf(garden, shed), PluginOrigin.Bundled to listOf(board, medals)),
            pluginParts(listOf(board, garden, medals, shed)),
        )
    }

    @Test
    fun anEmptyPartIsLeftOut() {
        val board = plugin("board", "bundled")
        assertEquals(listOf(PluginOrigin.Bundled to listOf(board)), pluginParts(listOf(board)))
        assertEquals(emptyList(), pluginParts(emptyList()))
    }
}
