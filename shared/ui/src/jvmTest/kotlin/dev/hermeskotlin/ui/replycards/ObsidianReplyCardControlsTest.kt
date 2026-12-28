package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.ChartColumn
import dev.hermeskotlin.designsystem.icons.Glyphs
import com.composeunstyled.Text
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.replycards.JsonTree
import dev.hermeskotlin.core.replycards.ReplyDataCard
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.PureBlack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The reply cards' controls under a thumb, and their contents on a narrow phone. */
@OptIn(ExperimentalTestApi::class)
class ObsidianReplyCardControlsTest {
    private fun phone(width: Int = 360, theme: ColorScheme = PureBlack, content: @Composable () -> Unit, checks: ComposeUiTest.() -> Unit) =
        runDesktopComposeUiTest(width = width, height = 900) {
            setContent { HermesTheme(theme) { Box(Modifier.padding(16.dp)) { content() } } }
            checks()
        }

    private fun SemanticsNodeInteraction.assertThumbSized() = assertHeightIsAtLeast(44.dp).assertWidthIsAtLeast(44.dp)

    @Test
    fun aCardsHeaderActionsAreThumbSizedAndTheSourceIsOneTapAway() = phone(width = 320, content = {
        FenceCardFrame("Kilometres walked each day this week", Glyphs.ChartColumn, "raw source", "chart", TextStyle.Default) { Text("the drawing") }
    }) {
        onNodeWithContentDescription("Copy").assertThumbSized()
        val toggle = onNodeWithContentDescription("Show the code").assertThumbSized()
        onNodeWithText("the drawing").assertIsDisplayed()
        toggle.performClick()
        onNodeWithText("the drawing").assertDoesNotExist()
        onNodeWithText("raw source", substring = true).assertIsDisplayed()
        onNodeWithContentDescription("Show the drawing").performClick()
        onNodeWithText("the drawing").assertIsDisplayed()
    }

    @Test
    fun aComparisonShowsEveryOptionOnAPhoneWithoutScrollingSideways() = phone(content = {
        DataCardBody(
            ReplyDataCard.Comparison(
                "Getting there",
                listOf(
                    ReplyDataCard.Option("Night train", "Sleep on the way", listOf("No hotel needed"), listOf("Slow"), picked = true, facts = listOf("Price" to "90")),
                    ReplyDataCard.Option("Morning flight", "", emptyList(), listOf("Early start"), picked = false, facts = emptyList()),
                    ReplyDataCard.Option("Bus", "Cheapest", emptyList(), emptyList(), picked = false, facts = emptyList()),
                ),
            ),
        )
    }) {
        for (name in listOf("Night train", "Morning flight", "Bus")) {
            val bounds = onNodeWithText(name).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= 0.dp && bounds.right <= 360.dp, "$name must fit the phone, was $bounds")
        }
        onNodeWithText("Recommended").assertIsDisplayed()
        onNodeWithText("No hotel needed", substring = true).assertIsDisplayed()
    }

    @Test
    fun aWeekOfWeatherFitsTheWidthOfAPhone() = phone(content = {
        val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        DataCardBody(ReplyDataCard.Weather("Oslo", "4°", "Cloudy", days.map { ReplyDataCard.Day(it, "6°", "1°", "Rain") }))
    }) {
        for (day in listOf("Mon", "Sun")) {
            val bounds = onNodeWithText(day).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(bounds.right <= 360.dp, "$day must fit the phone, was $bounds")
        }
    }

    @Test
    fun contactsAndPlacesAreRowsAThumbCanHit() = phone(content = {
        DataCardBody(ReplyDataCard.Contacts(listOf(ReplyDataCard.Person("Ann Example", "Guide", "+47 000", "ann@example.org", null))))
    }) {
        onNode(hasText("+47 000") and hasClickAction()).assertHeightIsAtLeast(44.dp)
        onNode(hasText("ann@example.org") and hasClickAction()).assertHeightIsAtLeast(44.dp)
    }

    @Test
    fun anOfferedAnswerIsThumbSizedAndSendsItsWords() {
        var taps = 0
        phone(content = { ReplyChoiceButton("Book the night train") { taps++ } }) {
            onNodeWithText("Book the night train").assertThumbSized().performClick()
            runOnIdle { assertEquals(1, taps) }
        }
    }

    @Test
    fun aFoldedJsonRowOpensAndIsThumbSized() = phone(content = {
        JsonTreeView(requireNotNull(JsonTree.parse("""{"trip":{"days":3},"done":true}""")))
    }) {
        onNodeWithContentDescription("Expand all").assertThumbSized()
        onNodeWithContentDescription("Collapse all").assertThumbSized().performClick()
        onNodeWithText("\"days\": 3").assertDoesNotExist()
        onNode(hasText("\"trip\"", substring = true) and hasClickAction()).assertHeightIsAtLeast(44.dp).performClick()
        onNodeWithText("\"days\": 3").assertIsDisplayed()
    }

    @Test
    fun aTimelineSaysWhichEventsAreDone() = phone(content = {
        DataCardBody(
            ReplyDataCard.Timeline(
                "Trip",
                listOf(ReplyDataCard.Event("1 May", "Tickets", done = true), ReplyDataCard.Event("9 May", "Packing", done = false), ReplyDataCard.Event("12 May", "Leave", done = null)),
            ),
        )
    }) {
        fun spoken(text: String) = onNode(hasText(text)).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        assertEquals(listOf("done"), spoken("Tickets"))
        assertEquals(listOf("not yet"), spoken("Packing"))
        assertEquals(emptyList(), spoken("Leave"))
    }

    @Test
    fun aChartWithoutALegendStillSaysItsNumbers() = phone(content = {
        DataCardBody(
            ReplyDataCard.Chart(ReplyDataCard.ChartKind.Bar, "Walks", listOf("Mon", "Tue"), listOf(ReplyDataCard.Series("", listOf(3.0, 5.0))), "km"),
        )
    }) {
        onNodeWithContentDescription("Mon: 3 km; Tue: 5 km").assertExists()
    }

    @Test
    fun noCardRowIsClickableTwice() = phone(content = {
        DataCardBody(ReplyDataCard.Places("", listOf(ReplyDataCard.Place("Harbour café", "1 Quay Street", "", "4.6"))))
    }) {
        val clickable = SemanticsMatcher("has a click action") { it.config.getOrNull(SemanticsActions.OnClick) != null }
        onNode(clickable).assertHeightIsAtLeast(44.dp)
    }
}
