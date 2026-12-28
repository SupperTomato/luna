package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.magpie.PrivacyDay
import dev.hermeskotlin.core.magpie.PrivacyProvider
import dev.hermeskotlin.core.magpie.PrivacyReply
import dev.hermeskotlin.core.magpie.PrivacyTotals
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test

/** What one can do on the Privacy tab: look at one day, see masking in a text, and open the whole list of vendors. All invented. */
@OptIn(ExperimentalTestApi::class)
class MagpiePrivacyTest {
    private var reply by mutableStateOf(reading(aDay = 120))

    @Test
    fun aDayTakesTheFigureOverUntilItIsTappedAgain() = withPrivacy {
        tapTheFirstDay()
        onNodeWithText("private values taken out on Dec 10").assertIsDisplayed()
        tapTheFirstDay()
        onNodeWithText("private values taken out of 40 requests before they left").assertIsDisplayed()
    }

    @Test
    fun aDayCanStillBePickedOnceTheNumbersWereReadAgain() = withPrivacy {
        runOnIdle { reply = reading(aDay = 135) }
        tapTheFirstDay()
        onNodeWithText("private values taken out on Dec 10").assertIsDisplayed()
        onNodeWithText("135").assertIsDisplayed()
    }

    @Test
    fun maskingIsShownInTheTextItself() = withPrivacy {
        onNodeWithText("Ask Mara Lind when the parcel comes.").performScrollTo().assertIsDisplayed()
        onNodeWithText("Ask {{PERSON_…}} when the parcel comes.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theListOfVendorsOpensToItsLast() = withPrivacy {
        onNodeWithText("Vendor 9").assertDoesNotExist()
        onNodeWithText("+2 more providers").performScrollTo().performClick()
        onNodeWithText("Vendor 9").performScrollTo().assertIsDisplayed()
        onNodeWithText("+2 more providers").assertDoesNotExist()
    }

    private fun ComposeUiTest.tapTheFirstDay() {
        onNodeWithContentDescription("Masked values per day", substring = true).performScrollTo().performTouchInput { click(Offset(2f, centerY)) }
    }

    /** A week with [aDay] values on each of its days, for nine vendors. */
    private fun reading(aDay: Long) = PrivacyReply(
        totals = PrivacyTotals(n = aDay * 7, distinct = 12, requests = 40),
        series = (10..16).map { PrivacyDay("2026-12-$it", requests = 6, n = aDay, distinct = 3) },
        providers = (1..9).map { PrivacyProvider("Vendor $it", 100L / it) },
    )

    private fun withPrivacy(test: ComposeUiTest.() -> Unit) {
        runComposeUiTest {
            setContent {
                HermesTheme(ColorScheme.Dark) {
                    Box(Modifier.size(360.dp, 700.dp)) { MagpiePrivacyView(reply) }
                }
            }
            test()
        }
    }
}
