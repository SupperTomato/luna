package dev.hermeskotlin.ui.automation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.entry3.Entry3TaskerEvent
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.applyAppLanguage
import dev.hermeskotlin.ui.entry3.Entry3TaskerEventContent
import dev.hermeskotlin.ui.entry3.Entry3TaskerEventForm
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The pages and the panel other apps open: one lit key at the foot, whole in a small window, and what it hands back. All invented. */
@OptIn(ExperimentalTestApi::class)
class EntryPagesTest {

    private val beforeLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() {
        applyAppLanguage(null)
        Locale.setDefault(beforeLocale)
    }

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        ProvideAppLanguage("en") {
            HermesTheme(ColorScheme.Dark) { CompositionLocalProvider(LocalLunaMotion provides false) { content() } }
        }
    }

    @Test
    fun theTaskerActionSavesOnceThereIsAPrompt() = runSkikoComposeUiTest(size = Size(360f, 760f), density = Density(1f)) {
        var saved: TaskerActionForm? = null
        setContent { Themed { TaskerActionContent(host = "Tasker", approved = false, initial = TaskerActionForm(), onSave = { saved = it }, onCancel = {}) } }
        val save = onNodeWithText("Allow and save")
        save.assertIsNotEnabled()
        assertTrue(save.getBoundsInRoot().bottom <= 760.dp, "The key is cut")
        onAllNodes(hasSetTextAction()).onFirst().performTextInput("What's on today?")
        save.assertIsEnabled().performClick()
        runOnIdle { assertEquals(TaskerActionForm(prompt = "What's on today?"), saved) }
    }

    @Test
    fun withoutAnAppToSaveForThePageSaysWhyAndLeadsBack() = runSkikoComposeUiTest(size = Size(360f, 760f), density = Density(1f)) {
        var left = 0
        setContent { Themed { TaskerActionContent(host = null, approved = false, initial = TaskerActionForm(), onSave = {}, onCancel = { left++ }) } }
        onAllNodesWithText("Allow and save").assertCountEquals(0)
        onNodeWithContentDescription("Back").performClick()
        runOnIdle { assertEquals(1, left) }
    }

    @Test
    fun aTaskerEventIsOneOfAFewAndSavedWithItsChat() = runSkikoComposeUiTest(size = Size(360f, 760f), density = Density(1f)) {
        var saved: Entry3TaskerEventForm? = null
        setContent { Themed { Entry3TaskerEventContent(on = true, initial = Entry3TaskerEventForm(chat = "Errands"), onSave = { saved = it }, onCancel = {}) } }
        val choices = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        onAllNodes(choices).assertCountEquals(Entry3TaskerEvent.entries.size)
        onNodeWithText("A reply finishes").assertIsSelected()
        onNodeWithText("A scheduled job fails").performScrollTo().performClick()
        onAllNodes(isSelected()).assertCountEquals(1)
        onNodeWithText("Save").performClick()
        runOnIdle { assertEquals(Entry3TaskerEventForm(Entry3TaskerEvent.JobFailed, "Errands"), saved) }
    }

    @Test
    fun theSelectionPickerKeepsItsLitKeyWholeInASmallWindow() {
        for ((width, height) in listOf(360 to 800, 320 to 568, 340 to 350)) {
            runSkikoComposeUiTest(size = Size(width.toFloat(), height.toFloat()), density = Density(1f)) {
                var picked: Pair<String, Boolean>? = null
                setContent {
                    Themed { SelectionAskCard("The dentist moved to Thursday, half past nine.", "English", onPick = { prompt, send -> picked = prompt to send }, onDismiss = {}) }
                }
                val own = onNodeWithText("Ask about it…").getBoundsInRoot()
                assertEquals(54f, (own.bottom - own.top).value, 0.5f, "The key is cut in ${width}x$height")
                assertTrue(own.bottom <= height.dp, "$own runs out of ${width}x$height")
                onNodeWithText("Write a reply").performScrollTo().performClick()
                runOnIdle { assertEquals(true, picked?.second, "It sends at once in ${width}x$height") }
                onNodeWithText("Ask about it…").performClick()
                runOnIdle { assertEquals("> The dentist moved to Thursday, half past nine.\n\n" to false, picked) }
            }
        }
    }
}
