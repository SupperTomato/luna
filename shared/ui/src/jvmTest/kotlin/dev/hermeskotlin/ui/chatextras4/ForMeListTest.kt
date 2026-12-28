package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chatextras4.ForMeTask
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** The For me list: a moon ticks a task off, a press opens it in place, and the line at the foot adds to it. */
@OptIn(ExperimentalTestApi::class)
class ForMeListTest {
    private val tasks = listOf(
        ForMeTask("t1", "Sign the fixture form", 1),
        ForMeTask("t2", "Call the fixture office", 2, doneAt = 3),
    )

    @Composable
    private fun TaskList(onAdd: (String) -> Unit = {}, onToggle: (String) -> Unit = {}, onRemove: (String) -> Unit = {}) {
        HermesTheme(ColorScheme.Dark) { Column { ForMeListView(tasks, onAdd, onToggle, onRemove, onClearDone = {}) } }
    }

    @Test
    fun removeShowsOnlyOnATaskThatIsOpen() = runComposeUiTest {
        val removed = mutableListOf<String>()
        setContent { TaskList(onRemove = { removed += it }) }
        onNodeWithText("Remove").assertDoesNotExist()
        onNodeWithText("Sign the fixture form").performClick()
        onNodeWithText("Remove").performClick()
        runOnIdle { assertEquals(listOf("t1"), removed) }
        onNodeWithText("Sign the fixture form").performClick()
        onNodeWithText("Remove").assertDoesNotExist()
    }

    @Test
    fun theMoonTicksATaskOffAndBackWithoutOpeningIt() = runComposeUiTest {
        val ticked = mutableListOf<String>()
        setContent { TaskList(onToggle = { ticked += it }) }
        onNodeWithContentDescription("Mark done: Sign the fixture form").assertIsOff().performClick()
        onNodeWithContentDescription("Mark not done: Call the fixture office").assertIsOn().performClick()
        runOnIdle { assertEquals(listOf("t1", "t2"), ticked) }
        onNodeWithText("Remove").assertDoesNotExist()
    }

    @Test
    fun addWaitsForWordsAndLeavesTheLineEmpty() = runComposeUiTest {
        val added = mutableListOf<String>()
        setContent { TaskList(onAdd = { added += it }) }
        onNodeWithText("Add").assertIsNotEnabled()
        onNode(hasSetTextAction()).performTextInput("Water the plants")
        onNodeWithText("Add").assertIsEnabled().performClick()
        runOnIdle { assertEquals(listOf("Water the plants"), added) }
        onNodeWithText("Add").assertIsNotEnabled()
    }
}
