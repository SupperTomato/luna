package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import kotlin.test.Test
import kotlin.test.assertEquals

/** A Magpie page has one left edge: whatever kind of row a part holds starts under the part's name. */
@OptIn(ExperimentalTestApi::class)
class MagpieMarginTest {

    @Test
    fun everyKindOfRowStartsUnderThePartsName() = runComposeUiTest {
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Column(Modifier.width(400.dp).padding(horizontal = MagpieGutter)) {
                    HandbookPart("Part") {
                        HandbookFacts(listOf(HandbookFact("Fact", "1"), HandbookFact("Other", "2", line = "Why")))
                        HandbookRow("Row", line = "Words")
                        HandbookRow("Key", onClick = {})
                        HandbookFold("Fold", open = false, onToggle = {}) {}
                        MagpieShareRow("Share", "3", 0.5, detail = "Half")
                    }
                }
            }
        }
        for (words in listOf("Part", "Fact", "Other", "Why", "Row", "Words", "Key", "Fold", "Share", "Half")) {
            assertEquals(MagpieGutter, onNodeWithText(words, useUnmergedTree = true).getUnclippedBoundsInRoot().left, "where \"$words\" starts")
        }
    }

    @Test
    fun twoPartsSideBySideStartLevel() = runComposeUiTest {
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalDesktopLayout provides true) {
                    MagpieColumns(
                        Modifier.width(1000.dp),
                        left = { HandbookPart("Left") {} },
                        right = { HandbookPart("Right", end = { IconButton(Glyphs.RefreshCw, "Ask again", {}) }) {} },
                    )
                }
            }
        }
        val left = onNodeWithText("Left", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val right = onNodeWithText("Right", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(left.top, right.top)
    }
}
