package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.insights.ModelUsage
import dev.hermeskotlin.core.insights.UsageDay
import dev.hermeskotlin.core.insights.UsageReport
import dev.hermeskotlin.core.insights.UsageTotals
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.chat.usd
import dev.hermeskotlin.ui.preview.LunaPreview
import dev.hermeskotlin.ui.preview.PageSamples
import dev.hermeskotlin.ui.preview.PreviewScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Layout checks for [InsightsView]: the cost and the days in a narrow pane, two columns in a wide one, and mixed priced/unpriced models. */
@OptIn(ExperimentalTestApi::class)
class InsightsLayoutTest {

    /** The page's one figure is set smaller rather than cut or broken, however long it is and however large the text. */
    @Test
    fun theCostStaysWholeOnOneLineAndTheDaysFitANarrowPane() {
        val sample = PageSamples.insights()
        val report = requireNotNull(sample.report)
        for (cost in listOf(report.totals.cost, 1_234_567.89)) {
            for ((widthDp, desktop, fontScale) in listOf(Triple(304f, true, 1f), Triple(304f, true, 1.25f), Triple(310f, false, 1f), Triple(320f, false, 1.3f))) {
                val at = "${widthDp}dp and ${fontScale}x"
                val density = Density(1f, fontScale)
                runSkikoComposeUiTest(size = Size(widthDp, 800f), density = density) {
                    setContent {
                        ProvideAppLanguage("en") {
                            CompositionLocalProvider(LocalDesktopLayout provides desktop, LocalDensity provides density) {
                                HermesTheme(if (desktop) ColorScheme.Light else ColorScheme.Dark) {
                                    Box(Modifier.fillMaxSize()) {
                                        InsightsView(
                                            sample.copy(report = report.copy(totals = report.totals.copy(estimatedCost = cost))),
                                            onBack = {}, onSelectPeriod = {}, onRetry = {}, place = "homelab",
                                        )
                                    }
                                }
                            }
                        }
                    }
                    waitUntil { onAllNodes(hasText("in 101 chats", substring = true)).fetchSemanticsNodes().isNotEmpty() }
                    val figure = mutableListOf<TextLayoutResult>()
                    onNode(hasText(usd(cost)), useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(figure)
                    assertEquals(1, figure.single().lineCount, "${usd(cost)} broke at $at")
                    assertFalse(figure.single().hasVisualOverflow, "${usd(cost)} was cut at $at")
                    val days = onNode(hasContentDescription("Tokens by day")).fetchSemanticsNode().boundsInRoot
                    assertTrue(days.left >= 0f && days.right <= widthDp, "The days overflowed at $at")
                }
            }
        }
    }

    @Test
    fun modelsOmitZeroPercentForUnpricedModel() {
        val report = UsageReport(
            daily = listOf(UsageDay(day = "2026-10-03", inputTokens = 1_000_000, estimatedCost = 9.0, sessions = 2, apiCalls = 4)),
            byModel = listOf(
                ModelUsage("claude-sonnet-5-5", inputTokens = 1_000_000, estimatedCost = 9.0, sessions = 1),
                ModelUsage("local-qwen", inputTokens = 10_000_000, estimatedCost = 0.0, sessions = 1),
            ),
            totals = UsageTotals(input = 11_000_000, estimatedCost = 9.0, sessions = 2, apiCalls = 4),
            periodDays = 7,
        )
        runSkikoComposeUiTest(size = Size(360f, 800f), density = Density(1f)) {
            setContent {
                ProvideAppLanguage("en") {
                    HermesTheme(ColorScheme.Dark) {
                        Box(Modifier.fillMaxSize()) {
                            InsightsView(InsightsUiState(report = report, loading = false), onBack = {}, onSelectPeriod = {}, onRetry = {})
                        }
                    }
                }
            }
            waitUntil { onAllNodes(hasText("Sonnet 5.5", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            val pricedTexts = onNode(hasText("Sonnet 5.5", substring = true))
                .fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
            val unpricedTexts = onNode(hasText("Local Qwen", substring = true))
                .fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
            assertTrue(pricedTexts.any { it == "100%" }, "Priced model should show 100% share: $pricedTexts")
            assertTrue(unpricedTexts.none { it.endsWith("%") }, "Unpriced model should not show a share percentage: $unpricedTexts")
        }
    }

    @Test
    fun insightsPreviewFitsPhoneAndDesktopInBothThemes() {
        for (dark in listOf(false, true)) {
            runSkikoComposeUiTest(size = Size(360f, 800f), density = Density(1f)) {
                setContent {
                    ProvideAppLanguage("en") {
                        LunaPreview(PreviewScene.Insights, dark = dark)
                    }
                }
                waitUntil { onAllNodes(hasContentDescription("Tokens by day")).fetchSemanticsNodes().isNotEmpty() }
                val days = onNode(hasContentDescription("Tokens by day")).fetchSemanticsNode().boundsInRoot
                assertTrue(days.left >= 0f && days.right <= 360f, "The days overflowed 360dp phone drawer (dark=$dark)")
            }

            runSkikoComposeUiTest(size = Size(1280f, 800f), density = Density(1f)) {
                setContent {
                    ProvideAppLanguage("en") {
                        CompositionLocalProvider(LocalDesktopLayout provides true) {
                            HermesTheme(if (dark) ColorScheme.Dark else ColorScheme.Light) {
                                Box(Modifier.fillMaxSize()) {
                                    InsightsView(PageSamples.insights(), onBack = {}, onSelectPeriod = {}, onRetry = {}, place = "homelab")
                                }
                            }
                        }
                    }
                }
                waitUntil { onAllNodes(hasText("Models", ignoreCase = true)).fetchSemanticsNodes().isNotEmpty() }
                val days = onNode(hasContentDescription("Tokens by day")).fetchSemanticsNode().boundsInRoot
                val models = onNode(hasText("Models", ignoreCase = true)).fetchSemanticsNode().boundsInRoot
                assertTrue(models.left > days.right, "Expected two-column desktop layout at 1280dp (dark=$dark)")
                assertTrue(models.right <= 1280f, "Models column overflowed 1280dp desktop width (dark=$dark)")
            }
        }
    }
}
