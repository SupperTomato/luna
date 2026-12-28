package dev.hermeskotlin.ui.signin4

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.signin4.Signin4PairShare
import dev.hermeskotlin.core.signin4.Signin4PairState
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.DialogCard
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.applyAppLanguage
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The two windows that pair a computer, where a code is compared: what they ask, and that neither answer is the easier one. */
@OptIn(ExperimentalTestApi::class)
class Signin4PairWindowTest {
    private val locale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() {
        applyAppLanguage(null)
        Locale.setDefault(locale)
    }

    private val compare = Signin4PhoneStep.Compare("482 913", "Desk", Signin4PairShare.Session)

    @Composable
    private fun Phone(step: Signin4PhoneStep, onSend: () -> Unit = {}, onClose: () -> Unit = {}) {
        DialogCard(
            title = signin4PhoneTitle(step),
            actions = { Signin4PairPhoneActions(step, canScan = true, onScan = {}, onSend = onSend, onRestart = {}, onClose = onClose) },
        ) { Signin4PairPhoneContent(step, "Home", canScan = true, Modifier.weight(1f, fill = false)) }
    }

    @Composable
    private fun Computer(state: Signin4PairState) {
        DialogCard(
            title = signin4DesktopTitle(state),
            actions = { Signin4PairDesktopActions(state, onMatch = {}, onMismatch = {}, onAgain = {}, onClose = {}) },
        ) { Signin4PairDesktopContent(state, offerUri = null, Modifier.weight(1f, fill = false)) }
    }

    private fun show(size: Size = Size(360f, 640f), content: @Composable () -> Unit, test: ComposeUiTest.() -> Unit) =
        runSkikoComposeUiTest(size = size, density = Density(1f)) {
            setContent {
                ProvideAppLanguage("en") {
                    CompositionLocalProvider(LocalDesktopLayout provides false, LocalLunaMotion provides false) {
                        hermesTheme(AccentPalette.Moonlight)(MoonlightNight) {
                            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) { content() }
                        }
                    }
                }
            }
            waitForIdle()
            test()
        }

    private fun ComposeUiTest.sizeOf(answer: String) = onNodeWithText(answer).assertIsDisplayed().fetchSemanticsNode().size

    @Test
    fun thePhoneAsksAboutTheCodeByTheComputersName() = show(content = { Phone(compare) }) {
        onNodeWithText("Does Desk show this code?").assertIsDisplayed()
        // Digit by digit, not as two numbers in the hundreds.
        onNodeWithContentDescription("4 8 2 9 1 3").assertIsDisplayed()
    }

    @Test
    fun theComputerShowsTheSameCodeTheSameWay() = show(content = { Computer(Signin4PairState.Compare("482 913")) }) {
        onNodeWithText("Does your phone show this code?").assertIsDisplayed()
        onNodeWithContentDescription("4 8 2 9 1 3").assertIsDisplayed()
    }

    @Test
    fun neitherAnswerOutweighsTheOther() {
        show(content = { Phone(compare) }) { assertEquals(sizeOf("Codes don’t match"), sizeOf("Codes match, send")) }
        show(content = { Computer(Signin4PairState.Compare("482 913")) }) { assertEquals(sizeOf("Codes don’t match"), sizeOf("Codes match")) }
    }

    @Test
    fun eachAnswerDoesWhatItSays() {
        val given = mutableListOf<String>()
        show(content = { Phone(compare, onSend = { given += "sent" }, onClose = { given += "closed" }) }) {
            onNodeWithText("Codes don’t match").performClick()
            onNodeWithText("Codes match, send").performClick()
            runOnIdle { assertEquals(listOf("closed", "sent"), given) }
        }
    }

    @Test
    fun anAnswerIsntGivenTwice() {
        show(content = { Phone(compare.copy(sending = true)) }) {
            onNodeWithText("Codes don’t match").assertIsNotEnabled()
            onNodeWithText("Codes match, send").assertIsNotEnabled()
        }
        // The computer has said yes and waits for the phone; it can still take that back.
        show(content = { Computer(Signin4PairState.Compare("482 913", confirmed = true)) }) {
            onNodeWithText("Waiting for you to confirm on the phone…").assertIsDisplayed()
            onNodeWithText("Codes match").assertIsNotEnabled()
            onNodeWithText("Codes don’t match").assertIsEnabled()
        }
    }

    @Test
    fun aCoverScreenKeepsTheQuestionAndBothAnswersInView() {
        val window = Size(340f, 350f)
        show(window, content = { Phone(compare) }) {
            onNodeWithText("Does Desk show this code?").assertIsDisplayed()
            for (answer in listOf("Codes don’t match", "Codes match, send")) {
                val at = onNodeWithText(answer).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                assertTrue(at.height >= 44f && at.bottom <= window.height, "$answer is at $at")
            }
        }
    }
}
