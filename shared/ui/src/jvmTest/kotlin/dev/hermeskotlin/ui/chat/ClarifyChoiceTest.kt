package dev.hermeskotlin.ui.chat

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ClarifyQuestion
import dev.hermeskotlin.core.chat.InputAnswers
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.designsystem.HermesTheme
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ClarifyChoiceTest {
    private val lone = InputRequest.Clarify("ask", listOf(ClarifyQuestion(null, "Fruit?", listOf("Apples", "Pears"))))

    @Test
    fun choicesExposeTheirStateBeforeSending() = runComposeUiTest {
        val questions = listOf(
            ClarifyQuestion("fruit", "Fruit?", listOf("Apples", "Pears"), multiSelect = true),
            ClarifyQuestion("drink", "Drink?", listOf("Coffee", "Tea")),
        )
        setContent {
            HermesTheme(ColorScheme.Light) {
                InputRequestPanel(listOf(InputRequest.Clarify("ask", questions)), connected = true, onAnswer = { _, _ -> })
            }
        }
        onNodeWithText("Apples").assertIsOff().performClick().assertIsOn()
        onNodeWithText("Pears").assertIsOff()
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Next").performClick()
        onNodeWithText("Coffee").performClick().assertIsSelected()
        onNodeWithText("Tea").performClick().assertIsSelected()
        onNodeWithText("Coffee").assertIsNotSelected()
    }

    @Test
    fun aLoneQuestionIsAnsweredByATapOnItsOption() = runComposeUiTest {
        val answers = mutableListOf<JsonObject>()
        setContent {
            HermesTheme(ColorScheme.Light) {
                InputRequestPanel(listOf(lone), connected = true, onAnswer = { _, answer -> answers += answer })
            }
        }
        // Not at once: a tap aimed at the composer the pane took the place of must answer nothing.
        onNodeWithText("Pears").assertIsNotEnabled()
        onNodeWithText("Send").assertDoesNotExist()
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Pears").performClick()
        assertEquals(listOf(InputAnswers.clarify(lone, listOf(listOf("Pears")))), answers)
    }

    @Test
    fun anAnswerOfOnesOwnToALoneQuestionIsSentWithItsKey() = runComposeUiTest {
        val answers = mutableListOf<JsonObject>()
        setContent {
            HermesTheme(ColorScheme.Light) {
                InputRequestPanel(listOf(lone), connected = true, onAnswer = { _, answer -> answers += answer })
            }
        }
        mainClock.advanceTimeBy(1_000)
        onNode(hasSetTextAction()).performTextInput("Plums")
        onNodeWithText("Send").performClick()
        assertEquals(listOf(InputAnswers.clarify(lone, listOf(listOf("Plums")))), answers)
    }
}
