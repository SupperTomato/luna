package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.RouteKind86
import dev.hermeskotlin.core.models.RouteRules86
import dev.hermeskotlin.core.models.RouteTarget86
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class RouteSheet86Test {
    @Test fun light() = edit(ColorScheme.Light)
    @Test fun dark() = edit(ColorScheme.Dark)

    private fun edit(scheme: ColorScheme) = runComposeUiTest {
        var saved: RouteRules86? = null
        val view = RouteState86(verified = true, options = listOf(ModelOption("same", "first"), ModelOption("same", "second")))
        setContent {
            HermesTheme(scheme) {
                Box(Modifier.size(360.dp, 300.dp)) {
                    RouteEditor86(view, onBack = {}, onRefresh = {}, onVerify = {}, onApply = { saved = it })
                }
            }
        }
        onNodeWithText("Route this chat automatically").performScrollTo().assertIsDisplayed().performClick()
        onNodeWithText("Apply").performScrollTo().assertIsNotEnabled()
        onNodeWithText("Programming and debugging").performScrollTo().performClick()
        onNode(hasSetTextAction()).performTextInput("second")
        onNodeWithText("second / same").assertIsDisplayed().performClick()
        runOnIdle { assertNull(saved) }
        onNodeWithText("Apply").performScrollTo().assertIsDisplayed().performClick()
        runOnIdle { assertEquals(RouteRules86(true, mapOf(RouteKind86.Code to RouteTarget86("second", "same"))), saved) }
    }

    /** The gateway can list its models while one is choosing: that keeps what was chosen so far. Other rules start over. */
    @Test fun modelsArrivingKeepTheChoice() = runComposeUiTest {
        var view by mutableStateOf(RouteState86(verified = true))
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Box(Modifier.size(360.dp, 300.dp)) {
                    RouteEditor86(view, onBack = {}, onRefresh = {}, onVerify = {}, loading = view.options.isEmpty(), onApply = {})
                }
            }
        }
        val asks = "Choose at least one model first."
        onNodeWithText(asks).assertDoesNotExist()
        onNodeWithText("Route this chat automatically").performScrollTo().performClick()
        onNodeWithText(asks).performScrollTo().assertIsDisplayed()
        runOnIdle { view = view.copy(options = listOf(ModelOption("same", "first"))) }
        onNodeWithText(asks).performScrollTo().assertIsDisplayed()
        runOnIdle { view = view.copy(rules = RouteRules86(targets = mapOf(RouteKind86.Code to RouteTarget86("first", "same")))) }
        onNodeWithText(asks).assertDoesNotExist()
    }
}
