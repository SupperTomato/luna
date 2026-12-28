package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ContextBreakdown
import dev.hermeskotlin.core.chat.ContextCategory
import dev.hermeskotlin.core.sessions.SessionTotals
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.applyAppLanguage
import dev.hermeskotlin.ui.preview.PageSamples
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class UsageSheetLayoutTest {
    private val defaultLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() {
        applyAppLanguage(null)
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun modelCallsAreNotClippedInLocalizedOrScaledSentences() {
        val cases = listOf(
            Triple("pt-BR", "chamadas ao modelo", 1.0f),
            Triple("es", "llamadas al modelo", 1.0f),
            Triple("fr", "appels au modèle", 1.2f),
            Triple("de", "Modellaufrufe", 1.5f),
        )
        for ((tag, expected, scale) in cases) {
            runSkikoComposeUiTest(size = Size(1280f, 800f), density = Density(1f, scale)) {
                setContent {
                    ProvideAppLanguage(tag) {
                        CompositionLocalProvider(LocalDesktopLayout provides true, LocalDensity provides Density(1f, scale)) {
                            HermesTheme(ColorScheme.Dark) {
                                Box(Modifier.size(1280.dp, 800.dp)) {
                                    UsageSheetView(visible = true, state = PageSamples.usage, live = PageSamples.liveUsage, onDismiss = {})
                                }
                            }
                        }
                    }
                }
                assertNotClipped(sentenceWith(expected), "'$expected' ($tag at ${scale}x)")
            }
        }
    }

    @Test
    fun cacheTokensAreNotClippedOnWidePhoneDesktopOrLargeFontScale() {
        val everyKind = UsageSheetState(
            totals = SessionTotals(
                inputTokens = 184_200,
                outputTokens = 6_120,
                reasoningTokens = 2_400,
                cacheReadTokens = 512_800,
                cacheWriteTokens = 12_500,
                apiCalls = 14,
                estimatedCostUsd = 0.86,
                model = "claude-sonnet-5-5",
            ),
        )

        // 448 dp wide phone in Hungarian: what came from the cache and what went to it are both there to tell apart.
        runSkikoComposeUiTest(size = Size(448f, 800f), density = Density(1f, 1f)) {
            setContent {
                ProvideAppLanguage("hu") {
                    CompositionLocalProvider(LocalDesktopLayout provides false) {
                        HermesTheme(ColorScheme.Dark) {
                            Box(Modifier.size(448.dp, 800.dp)) {
                                UsageSheetView(visible = true, state = everyKind, live = null, onDismiss = {})
                            }
                        }
                    }
                }
            }
            assertNotClipped(sentenceWith("512k gyorsítótárból"), "Hungarian 'from cache' on 448 dp phone")
            assertNotClipped(sentenceWith("12.5k gyorsítótárba"), "Hungarian 'to cache' on 448 dp phone")
        }

        // Desktop 1280 dp at 1.3x font scale in German.
        runSkikoComposeUiTest(size = Size(1280f, 800f), density = Density(1f, 1.3f)) {
            setContent {
                ProvideAppLanguage("de") {
                    CompositionLocalProvider(LocalDesktopLayout provides true, LocalDensity provides Density(1f, 1.3f)) {
                        HermesTheme(ColorScheme.Dark) {
                            Box(Modifier.size(1280.dp, 800.dp)) {
                                UsageSheetView(visible = true, state = everyKind, live = null, onDismiss = {})
                            }
                        }
                    }
                }
            }
            assertNotClipped(sentenceWith("512k aus dem Cache"), "German 'from cache' at 1.3x font scale on desktop")
        }

        // 360 dp phone at 1.8x accessibility font scale in Hungarian: the sentence takes more lines rather than clipping.
        runSkikoComposeUiTest(size = Size(360f, 800f), density = Density(1f, 1.8f)) {
            setContent {
                ProvideAppLanguage("hu") {
                    CompositionLocalProvider(LocalDesktopLayout provides false, LocalDensity provides Density(1f, 1.8f)) {
                        HermesTheme(ColorScheme.Light) {
                            Box(Modifier.size(360.dp, 800.dp)) {
                                UsageSheetView(visible = true, state = everyKind, live = null, onDismiss = {})
                            }
                        }
                    }
                }
            }
            assertNotClipped(sentenceWith("512k gyorsítótárból"), "Hungarian 'from cache' at 1.8x font scale on 360 dp phone")
            assertNotClipped(sentenceWith("12.5k gyorsítótárba"), "Hungarian 'to cache' at 1.8x font scale on 360 dp phone")
        }
    }

    @Test
    fun contextLegendLabelsDoNotClipOn360DpPhone() {
        val state = UsageSheetState(
            breakdown = ContextBreakdown(
                categories = listOf(
                    ContextCategory("system_prompt", "System prompt", 3_800),
                    ContextCategory("tool_definitions", "Tool definitions", 14_200),
                    ContextCategory("subagent_definitions", "Subagent definitions", 6_300),
                    ContextCategory("conversation", "Conversation", 38_700),
                ),
                used = 63_000,
                max = 200_000,
                estimated = false,
                files = emptyList(),
            ),
        )

        runSkikoComposeUiTest(size = Size(360f, 800f), density = Density(1f, 1f)) {
            setContent {
                ProvideAppLanguage("en") {
                    CompositionLocalProvider(LocalDesktopLayout provides false) {
                        HermesTheme(ColorScheme.Light) {
                            Box(Modifier.size(360.dp, 800.dp)) {
                                UsageSheetView(visible = true, state = state, live = null, onDismiss = {})
                            }
                        }
                    }
                }
            }
            waitUntil { onAllNodes(hasText("Subagent definitions"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val toolDefs = textLayoutOf(onNode(hasText("Tool definitions"), useUnmergedTree = true))
            val subagentDefs = textLayoutOf(onNode(hasText("Subagent definitions"), useUnmergedTree = true))
            assertEquals(1, toolDefs.lineCount, "Expected 'Tool definitions' to stay single-line on 360 dp phone at 1.0x")
            assertNotClipped(toolDefs, "'Tool definitions' on 360 dp phone")
            assertNotClipped(subagentDefs, "'Subagent definitions' on 360 dp phone")
        }

        // At 1.25x font scale on 360 dp phone, standard category names must not clip either.
        runSkikoComposeUiTest(size = Size(360f, 800f), density = Density(1f, 1.25f)) {
            setContent {
                ProvideAppLanguage("en") {
                    CompositionLocalProvider(LocalDesktopLayout provides false, LocalDensity provides Density(1f, 1.25f)) {
                        HermesTheme(ColorScheme.Light) {
                            Box(Modifier.size(360.dp, 800.dp)) {
                                UsageSheetView(visible = true, state = state, live = null, onDismiss = {})
                            }
                        }
                    }
                }
            }
            waitUntil { onAllNodes(hasText("Tool definitions"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            assertNotClipped(
                textLayoutOf(onNode(hasText("Tool definitions"), useUnmergedTree = true)),
                "'Tool definitions' at 1.25x font scale on 360 dp phone",
            )
            assertNotClipped(
                textLayoutOf(onNode(hasText("System prompt"), useUnmergedTree = true)),
                "'System prompt' at 1.25x font scale on 360 dp phone",
            )
        }
    }

    @Test
    fun theTokensAreOneSentenceUnderTheCostOnAPhoneAndOnADesktop() {
        for ((width, desktop) in listOf(360 to false, 1280 to true)) {
            runSkikoComposeUiTest(size = Size(width.toFloat(), 800f), density = Density(1f, 1f)) {
                setContent {
                    ProvideAppLanguage("en") {
                        CompositionLocalProvider(LocalDesktopLayout provides desktop) {
                            HermesTheme(ColorScheme.Dark) {
                                Box(Modifier.size(width.dp, 800.dp)) {
                                    UsageSheetView(visible = true, state = PageSamples.usage, live = PageSamples.liveUsage, onDismiss = {})
                                }
                            }
                        }
                    }
                }
                val said = "184k tokens in, 6.1k out, 2.4k for reasoning, 512k from cache, in 14 model calls"
                assertNotClipped(sentenceWith(said), "the tokens at $width dp")
                val cost = onNode(hasText("$0.86"), useUnmergedTree = true)
                assertNotClipped(textLayoutOf(cost), "the cost at $width dp")
                val sentence = onNode(hasText(said), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                val figure = cost.fetchSemanticsNode().boundsInRoot
                assertTrue(figure.bottom <= sentence.top, "Expected the sentence under the cost at $width dp")
                assertEquals(figure.left, sentence.left, "Expected both on one margin at $width dp")
            }
        }
    }

    /** The sentence that says [words], once it is there. */
    private fun SkikoComposeUiTest.sentenceWith(words: String): TextLayoutResult {
        waitUntil { onAllNodes(hasText(words, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        return textLayoutOf(onNode(hasText(words, substring = true), useUnmergedTree = true))
    }

    private fun assertNotClipped(layout: TextLayoutResult, label: String) {
        val lastLine = layout.lineCount - 1
        assertFalse(
            layout.isLineEllipsized(lastLine),
            "$label was ellipsized on line $lastLine (size=${layout.size}, maxW=${layout.layoutInput.constraints.maxWidth})",
        )
        assertFalse(
            layout.didOverflowHeight,
            "$label overflowed vertically (size=${layout.size}, lines=${layout.lineCount})",
        )
        val maxLineRight = (0 until layout.lineCount).maxOf { layout.getLineRight(it) }
        assertTrue(
            maxLineRight <= layout.layoutInput.constraints.maxWidth + 1f,
            "$label exceeded available width ($maxLineRight > ${layout.layoutInput.constraints.maxWidth})",
        )
    }

    private fun textLayoutOf(interaction: SemanticsNodeInteraction): TextLayoutResult {
        val node: SemanticsNode = interaction.fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        val action = node.config[SemanticsActions.GetTextLayoutResult].action
        assertTrue(action != null && action.invoke(results) && results.isNotEmpty(), "Expected TextLayoutResult for ${node.config}")
        return results.first()
    }
}
