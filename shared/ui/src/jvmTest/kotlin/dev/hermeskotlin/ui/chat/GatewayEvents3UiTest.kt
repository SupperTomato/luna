package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Terminal
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.GevSeries
import dev.hermeskotlin.core.chat.*
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.admin.GevSparkline
import dev.hermeskotlin.ui.magpie.magpieSnapshot
import dev.hermeskotlin.ui.resources.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The gateway-events pieces of the chat that draw without a gateway (GatewayEvents3Chat.kt). */
@OptIn(ExperimentalTestApi::class)
class GatewayEvents3UiTest {

    private val running = ChatState(running = true, messages = listOf(ChatMessage.Assistant("a1", streaming = true)))

    @Test
    fun theWorkingLineSaysHowFarAMixtureOfAgentsCallIs() {
        assertNull(gevMoaStep(ChatState(running = true)))
        assertNull(gevMoaStep(ChatState(gev = GevState(moa = GevMoa(refsDone = 1, refsTotal = 3)))))
        val refs = gevMoaStep(running.copy(gev = GevState(moa = GevMoa(label = "moa", refsDone = 1, refsTotal = 3))))!!
        assertEquals(Words.Of(Res.string.gev_moa_refs, listOf(1, 3)), refs.title)
        assertEquals("moa", refs.detail)
        val agg = gevMoaStep(running.copy(gev = GevState(moa = GevMoa(phase = GEV_MOA_AGGREGATOR, aggregator = "big-model"))))!!
        assertEquals(Words.Of(Res.string.gev_moa_aggregating), agg.title)
        assertEquals("big-model", agg.detail)
        // The task card's line takes it before a running tool's.
        val withTool = running.copy(
            messages = listOf(ChatMessage.Assistant("a1", streaming = true, tools = listOf(ToolActivity("t", "mixture_of_agents", running = true)))),
            gev = GevState(moa = GevMoa(refsDone = 2, refsTotal = 4)),
        )
        assertEquals(Words.Of(Res.string.gev_moa_refs, listOf(2, 4)), currentStep(withTool).title)
    }

    @Test
    fun megabytesReadAsMegabytesOrGigabytes() {
        assertEquals("820 MB", gevMegabytes(820.4))
        assertEquals("3.4 GB", gevMegabytes(3_500.0))
    }

    @Test
    fun aBannerShowsItsWordsAndItsActionsWork() = runComposeUiTest {
        var stopped = 0
        var dismissed = 0
        setContent {
            HermesTheme {
                GevBanner(
                    "No response from the model for 1:32",
                    Glyphs.Hourglass,
                    Theme[colors][warning],
                    detail = "It may be stuck.",
                    onDismiss = { dismissed++ },
                ) {
                    Button("Stop this reply", onClick = { stopped++ }, size = ButtonSize.Small)
                }
            }
        }
        onNodeWithText("No response from the model for 1:32").assertExists()
        onNodeWithText("It may be stuck.").assertExists()
        onNodeWithText("Stop this reply").performClick()
        assertEquals(1, stopped)
        assertEquals(0, dismissed)
    }

    @Test
    fun snapshotOfTheCards() {
        val file = magpieSnapshot("gateway-events-cards", heightDp = 520) {
            Column {
                GevBanner("No response from the model for 1:32", Glyphs.Hourglass, Theme[colors][warning], detail = "It may be stuck on a provider call. Stop this reply, or keep waiting.") {
                    Button("Stop this reply", onClick = {}, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
                }
                GevBanner("Hermes restarted in the middle of a reply", Glyphs.Hourglass, Theme[colors][warning], detail = "Last finished step: Read notes.md") {
                    Button("Continue", onClick = {}, size = ButtonSize.Small)
                    Button("Discard", onClick = {}, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                }
                GevBanner("Background process 1a2b3c", Glyphs.Terminal, Theme[colors][success], detail = "Compiled 120 files", onDismiss = {})
                GevSparkline(GevSeries(listOf(10.0, 30.0, 25.0, 80.0, 40.0)), Theme[colors][accent], Modifier.padding(16.dp).width(120.dp).height(32.dp))
            }
        }
        assertTrue(file.length() > 0)
    }
}
