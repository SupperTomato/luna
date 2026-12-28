package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** The rows the pages about this phone, voice and notifications share (PhoneToolsScreen.kt). */
@OptIn(ExperimentalTestApi::class)
class DeviceRowsTest {

    /** More is a key of its own on the row: it opens the words and leaves the switch alone. */
    @Test
    fun moreOpensTheWholeTextWithoutTurningTheSwitch() = runComposeUiTest {
        val whole = "Says a short line aloud, never in quiet hours."
        var on by mutableStateOf(false)
        setContent { rows { DeviceSwitch("Speak aloud", "Says a short line aloud.", whole, checked = on, onCheckedChange = { on = it }) } }
        onNodeWithText(whole).assertDoesNotExist()
        onNodeWithText("More").performClick()
        onNodeWithText(whole).assertExists()
        onNodeWithText("Speak aloud").assertIsOff().performClick().assertIsOn()
    }

    @Test
    fun aPackOffersWhatItsStateLeavesToDo() = runComposeUiTest {
        var state by mutableStateOf<DevicePackState>(DevicePackState.Missing)
        setContent {
            rows { DevicePack("Small model", "It understands one language.", SIZE, state, onDownload = {}, onStop = {}, onDelete = {}) }
        }
        fun says(words: String, vararg keys: String) {
            onNodeWithText(words).assertExists()
            for (key in listOf("Download", "Stop", "Delete")) onAllNodesWithText(key).assertCountEquals(if (key in keys) 1 else 0)
        }
        says("Not on this phone yet, 40 MB to download.", "Download")
        runOnIdle { state = DevicePackState.Coming(SIZE / 4, SIZE) }
        says("Downloading… 10 MB of 40 MB", "Stop")
        runOnIdle { state = DevicePackState.Here }
        says("On this phone, 40 MB.", "Delete")
        // What came so far can be carried on from, or dropped.
        runOnIdle { state = DevicePackState.Stopped("The download stopped.") }
        says("The download stopped.", "Download", "Delete")
        runOnIdle { state = DevicePackState.Never("This phone can’t run it.") }
        says("This phone can’t run it.")
    }

    @Test
    fun aFullListWaitsUntilOneIsTakenOut() = runComposeUiTest {
        val trees = listOf(DeviceOption("a", "Alder"), DeviceOption("b", "Birch"), DeviceOption("c", "Cedar"))
        var picked by mutableStateOf(listOf("a", "b"))
        setContent {
            rows { DeviceMany("Trees", "None yet", trees, picked, onPick = { id, on -> picked = if (on) picked + id else picked - id }, most = 2) }
        }
        onNodeWithText("Trees").performClick()
        option("Cedar").assertIsNotEnabled()
        option("Birch").assertIsOn().performClick()
        option("Cedar").assertIsEnabled().performClick()
        assertEquals(listOf("a", "c"), picked)
    }

    /** With nothing picked there is no name to look up, so the phone's apps are none of the page's business yet. */
    @Test
    fun theAppsAreAskedForOnlyOnceTheirListOpens() = runComposeUiTest {
        var asked = 0
        setContent { rows { Apps(emptyList(), onAsk = { asked++ }) { _, _ -> } } }
        waitForIdle()
        assertEquals(0, asked)
        onNodeWithText("Apps").performClick()
        option("Mail").assertIsOff()
        assertEquals(1, asked)
    }

    /** Its id is all the phone still knows of it, and it would go on counting with no way out. */
    @Test
    fun anAppThatIsGoneCanStillBeTakenOut() = runComposeUiTest {
        var picked by mutableStateOf(listOf("com.example.gone"))
        setContent { rows { Apps(picked) { id, on -> picked = if (on) picked + id else picked - id } } }
        onNodeWithText("Apps").performClick()
        option("com.example.gone").assertIsOn().performClick()
        assertEquals(emptyList(), picked)
    }

    /** The line for [name] in the list a row opened; the row behind it may name what is picked too. */
    private fun ComposeUiTest.option(name: String) = onNode(hasText(name) and isToggleable())

    @Composable
    private fun Apps(picked: List<String>, onAsk: () -> Unit = {}, onPick: (String, Boolean) -> Unit) = DeviceApps(
        title = "Apps",
        none = "None yet",
        picked = picked,
        load = {
            onAsk()
            listOf("com.example.mail" to "Mail", "com.example.notes" to "Notes")
        },
        onPick = onPick,
    )

    @Composable
    private fun rows(content: @Composable () -> Unit) = HermesTheme(ColorScheme.Dark) { LunaGroup(null) { content() } }

    private companion object {
        const val SIZE = 40L * 1024 * 1024
    }
}
