package dev.hermeskotlin.ui.shell

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.AppSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How the menu and its editor are arranged: the pages under their headings, and room made without breaking a name. */
class ObsidianNavTest {

    @Test
    fun pagesStandUnderTheirHeadingsInTheUsersOrder() {
        val settings = AppSettings(lunaMenuOrder = listOf("Inbox", "Magpie"), lunaMenuHidden = listOf("Plugins"))
        val sections = lunaMenuSections(lunaMenuShown(settings))
        assertEquals(listOf(LunaMenuGroup.Main, LunaMenuGroup.Hermes), sections.keys.toList())
        assertEquals(
            listOf(LunaDestination.Inbox, LunaDestination.Today, LunaDestination.Chats, LunaDestination.BotsRooms, LunaDestination.Scheduled),
            sections[LunaMenuGroup.Main],
        )
        assertEquals(
            listOf(LunaDestination.Magpie, LunaDestination.SkillsTools, LunaDestination.Config, LunaDestination.InsightsUsage),
            sections[LunaMenuGroup.Hermes],
        )
    }

    @Test
    fun settingsHasAPlaceOfItsOwnAndEveryOtherPageAHeading() {
        val sections = lunaMenuSections(lunaMenuShown(null))
        assertEquals(LunaDestination.entries - LunaDestination.Settings, sections.values.flatten())
        assertTrue(sections.keys.all { it.words != null }, "A group of pages has no heading")
    }

    @Test
    fun aGroupWithEveryPageHiddenLeavesNoHeadingBehind() {
        val manage = LunaDestination.entries.filter { it.group == LunaMenuGroup.Hermes }
        val sections = lunaMenuSections(lunaMenuShown(AppSettings(lunaMenuHidden = manage.map { it.name })))
        assertFalse(LunaMenuGroup.Hermes in sections)
        assertTrue(LunaMenuGroup.Main in sections)
    }

    @Test
    fun theMenuHasAsManyColumnsAsHoldEveryNameWhole() {
        // Two of 100 stand 4 apart: 204.
        assertEquals(1, lunaMenuColumns(width = 203.dp, need = 100.dp))
        assertEquals(2, lunaMenuColumns(width = 204.dp, need = 100.dp))
        assertEquals(3, lunaMenuColumns(width = 308.dp, need = 100.dp))
    }

    @Test
    fun theMenuNeverHasMoreThanThreeColumnsNorNone() {
        assertEquals(3, lunaMenuColumns(width = 900.dp, need = 100.dp))
        assertEquals(1, lunaMenuColumns(width = 80.dp, need = 100.dp))
    }

    @Test
    fun theEditorGivesUpItsIconsThenTheSharedLineBeforeANameBreaks() {
        // A name of 100, 12 of air and three buttons: 256. The icon and its air take 35 more.
        assertEquals(LunaEditFit.Icon, lunaEditFit(width = 291.dp, word = 100.dp, buttons = 144.dp))
        assertEquals(LunaEditFit.Plain, lunaEditFit(width = 290.dp, word = 100.dp, buttons = 144.dp))
        assertEquals(LunaEditFit.Plain, lunaEditFit(width = 256.dp, word = 100.dp, buttons = 144.dp))
        assertEquals(LunaEditFit.Stacked, lunaEditFit(width = 255.dp, word = 100.dp, buttons = 144.dp))
    }
}
