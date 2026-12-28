package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TransferUi86Test {
    @Test fun restoredTransferWaitsForSend() = checkReview(ColorScheme.Light, claimed = false)
    @Test fun claimedTransferOnlyAllowsInspectionAndConfirmedRemoval() = checkReview(ColorScheme.Dark, claimed = true)

    private fun checkReview(scheme: ColorScheme, claimed: Boolean) = runComposeUiTest {
        var sent = 0
        var removed = 0
        setContent {
            HermesTheme(scheme) {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1.3f)) {
                    Column(Modifier.size(360.dp, 245.dp).verticalScroll(rememberScrollState())) {
                        TransferReviewPanel86("review me", listOf("note.pdf", "moon.png"), claimed, canSend = true,
                            onSend = { sent++ }, onRemove = { removed++ }, onBack = {})
                    }
                }
            }
        }
        onNodeWithText("review me").performScrollTo().assertIsDisplayed()
        onNodeWithText("moon.png").performScrollTo().assertIsDisplayed()
        runOnIdle { assertEquals(0, sent) }
        if (claimed) {
            onNodeWithText("Send once").assertDoesNotExist()
            onNodeWithText("Remove").performScrollTo().performClick()
            runOnIdle { assertEquals(0, removed) }
            onNodeWithText("Delete from gateway").performScrollTo().performClick()
        } else onNodeWithText("Send once").performScrollTo().assertIsDisplayed().performClick()
        runOnIdle {
            assertEquals(if (claimed) 0 else 1, sent)
            assertEquals(if (claimed) 1 else 0, removed)
        }
    }
}
