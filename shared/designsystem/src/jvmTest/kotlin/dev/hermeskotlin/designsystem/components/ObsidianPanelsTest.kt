package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Trash2
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.hermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Sheets, menus and dialogs on small windows: every row and every answer stays in reach, and headings are there only
 * for the rows under them.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianPanelsTest {

    @Composable
    private fun Phone(scheme: ColorScheme = ColorScheme.Dark, content: @Composable () -> Unit) {
        hermesTheme(AccentPalette.Moonlight)(scheme) {
            CompositionLocalProvider(LocalDesktopLayout provides false, content = content)
        }
    }

    @Test
    fun aLongActionSheetReachesItsLastRowOnAShortPhone() {
        for (scheme in listOf(ColorScheme.Light, ColorScheme.Dark)) {
            runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
                var picked = -1
                setContent {
                    Phone(scheme) {
                        ActionSheet(visible = true, onDismiss = {}) {
                            SheetHeader("Trip to Kyoto")
                            repeat(30) { SheetAction("Action $it", Glyphs.Copy, onClick = { picked = it }) }
                        }
                    }
                }
                waitForIdle()
                onNodeWithText("Action 0").assertIsDisplayed()
                val last = onNodeWithText("Action 29").performScrollTo().assertIsDisplayed()
                assertTrue(last.getUnclippedBoundsInRoot().height >= 48.dp, "The last row keeps a thumb's height")
                last.performClick()
                runOnIdle { assertEquals(29, picked) }
            }
        }
    }

    @Test
    fun aSheetThatFitsOrScrollsItsOwnRowsGetsNoSecondScroller() {
        runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
            setContent {
                Phone {
                    ActionSheet(visible = true, onDismiss = {}) {
                        repeat(3) { SheetAction("Action $it", Glyphs.Copy, onClick = {}) }
                    }
                }
            }
            waitForIdle()
            onNodeWithText("Action 2").assertIsDisplayed()
            onAllNodes(hasScrollAction()).assertCountEquals(0)
        }
        runSkikoComposeUiTest(size = Size(640f, 300f), density = Density(1f)) {
            setContent {
                Phone {
                    ActionSheet(visible = true, onDismiss = {}) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            repeat(30) { SheetAction("Action $it", Glyphs.Copy, onClick = {}) }
                        }
                    }
                }
            }
            waitForIdle()
            onAllNodes(hasScrollAction()).assertCountEquals(1)
            onNodeWithText("Action 29").performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun aDialogsAnswersStayOnScreenUnderALongMessage() = runSkikoComposeUiTest(size = Size(340f, 350f), density = Density(1f, 1.3f)) {
        var deleted = false
        setContent {
            Phone {
                Dialog(
                    visible = true, onDismissRequest = {}, title = "Delete this chat?", message = "It can’t be undone. ".repeat(60),
                    actions = {
                        Button("Cancel", onClick = {}, variant = ButtonVariant.Ghost)
                        Button("Delete", onClick = { deleted = true }, variant = ButtonVariant.Danger)
                    },
                )
            }
        }
        waitForIdle()
        for (answer in listOf("Cancel", "Delete")) {
            val bounds = onNodeWithText(answer).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(bounds.height >= 44.dp && bounds.bottom <= 350.dp, "$answer must keep its height on screen: $bounds")
        }
        onNodeWithText("Delete this chat?").assertIsDisplayed()
        // What doesn't fit is the message, which scrolls.
        onAllNodes(hasScrollAction()).assertCountEquals(1)
        onNodeWithText("Delete").performClick()
        runOnIdle { assertTrue(deleted) }
    }

    @Test
    fun aLongMessageLeavesTheFormUnderItWhole() = runSkikoComposeUiTest(size = Size(360f, 480f), density = Density(1f)) {
        setContent {
            Phone {
                Dialog(
                    visible = true, onDismissRequest = {}, title = "Rename", message = "Only the name here changes. ".repeat(80),
                    actions = { Button("Save", onClick = {}) },
                ) {
                    Box(Modifier.fillMaxWidth().height(90.dp).testTag("form"))
                }
            }
        }
        waitForIdle()
        val form = onNodeWithTag("form").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(90.dp, form.height)
        assertTrue(form.bottom <= onNodeWithText("Save").assertIsDisplayed().getUnclippedBoundsInRoot().top)
    }

    /**
     * A question that waits for its list to be read to the end (commands about to run on this computer) goes by the
     * list's own scroll. The dialog must keep that list inside the window, not open it up past the window's edge, where
     * the list would count as read with half of it out of sight.
     */
    @Test
    fun aListThatHasToBeReadToItsEndStaysInsideTheWindow() = runSkikoComposeUiTest(size = Size(360f, 400f), density = Density(1f)) {
        lateinit var list: ScrollState
        setContent {
            Phone {
                Dialog(
                    visible = true, onDismissRequest = {}, title = "Run these?",
                    actions = { Button("Run", onClick = {}) },
                ) {
                    list = rememberScrollState()
                    Column(Modifier.testTag("steps").fillMaxWidth().heightIn(max = 440.dp).verticalScroll(list)) {
                        Box(Modifier.fillMaxWidth().height(430.dp))
                    }
                }
            }
        }
        waitForIdle()
        runOnIdle { assertTrue(list.maxValue in 1 until Int.MAX_VALUE, "The list still has an end to reach: ${list.maxValue}") }
        val steps = onNodeWithTag("steps").getUnclippedBoundsInRoot()
        val run = onNodeWithText("Run").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(steps.bottom <= run.top, "The list $steps ends above the answers $run")
    }

    @Test
    fun aSectionWithNothingToOfferHasNoHeading() = runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
        setContent {
            Phone {
                BottomSheet(visible = true, onDismiss = {}) {
                    SheetSection("Tools", note = "Nothing here") {}
                    SheetSection("Drafts", note = "Kept on this device") { SheetAction("Stash", Glyphs.Copy, onClick = {}) }
                }
            }
        }
        waitForIdle()
        onNodeWithText("Tools").assertDoesNotExist()
        onNodeWithText("Nothing here").assertDoesNotExist()
        onNodeWithText("Drafts").assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        onNodeWithText("Kept on this device").assertIsDisplayed()
        val row = onNodeWithText("Stash").getUnclippedBoundsInRoot()
        assertTrue(onNodeWithText("Drafts").getUnclippedBoundsInRoot().bottom <= row.top, "The heading is over its rows")
        assertTrue(onNodeWithText("Kept on this device").getUnclippedBoundsInRoot().top >= row.bottom, "and the note under them")
    }

    @Test
    fun aSheetsTilesShareRowsOfThreeAndLargeTextListsThem() {
        val words = listOf("Photos", "Camera", "Files", "Scan document", "Record video")
        for (width in listOf(320f, 360f)) runSkikoComposeUiTest(size = Size(width, 640f), density = Density(1f)) {
            var picked = ""
            setContent {
                Phone {
                    BottomSheet(visible = true, onDismiss = {}) {
                        SheetTiles { words.forEach { word -> SheetAction(word, Glyphs.Copy, onClick = { picked = word }) } }
                    }
                }
            }
            waitForIdle()
            val tiles = words.map { onNodeWithText(it).assertIsDisplayed().getUnclippedBoundsInRoot() }
            assertEquals(1, tiles.take(3).map { it.top }.toSet().size, "The first three share a row")
            assertTrue(tiles[3].top >= tiles[0].bottom && tiles[3].top == tiles[4].top, "The other two share the next")
            for (tile in tiles) assertTrue(tile.height >= 48.dp && tile.left >= 0.dp && tile.right <= width.dp, "$tile")
            onNodeWithText("Record video").performClick()
            runOnIdle { assertEquals("Record video", picked) }
        }
        runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f, 2f)) {
            setContent {
                Phone {
                    BottomSheet(visible = true, onDismiss = {}) {
                        SheetTiles { words.forEach { word -> SheetAction(word, Glyphs.Copy, onClick = {}) } }
                    }
                }
            }
            waitForIdle()
            val rows = words.map { onNodeWithText(it).getUnclippedBoundsInRoot() }
            for ((above, below) in rows.zipWithNext()) assertTrue(below.top >= above.bottom, "One under the other at large text")
        }
    }

    @Test
    fun aMenusHeadingIsNotARowAndItsChoicesSayWhichIsPicked() {
        for (desktop in listOf(false, true)) runSkikoComposeUiTest(size = Size(400f, 640f), density = Density(1f)) {
            var picked = ""
            setContent {
                hermesTheme(AccentPalette.Moonlight)(ColorScheme.Light) {
                    CompositionLocalProvider(LocalDesktopLayout provides desktop) {
                        DropdownMenu(
                            expanded = true,
                            onExpandedChange = {},
                            items = {
                                MenuChoiceTiles(
                                    listOf("Got it", "Continue", "Verify", "Explain").map { word ->
                                        MenuTileChoice(word, Glyphs.Copy, selected = word == "Verify", onClick = { picked = word })
                                    },
                                )
                                MenuHeading("Respond")
                                MenuAction("Reply", Glyphs.Copy) { picked = "Reply" }
                                MenuAction("Delete", Glyphs.Trash2, destructive = true) { picked = "Delete" }
                            },
                        ) { Box(Modifier.size(48.dp)) }
                    }
                }
            }
            waitForIdle()
            onNodeWithText("Respond").assertIsDisplayed().assertHasNoClickAction()
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            onNodeWithText("Verify").assertIsDisplayed().assertIsSelected()
            val (first, second) = listOf("Got it", "Continue").map { onNodeWithText(it).getUnclippedBoundsInRoot() }
            if (desktop) assertTrue(second.top >= first.bottom, "A desktop's menu keeps a row for each choice")
            else assertTrue(second.top == first.top && first.height >= 44.dp && first.width >= 90.dp, "$first beside $second")
            onNodeWithText("Continue").performClick()
            runOnIdle { assertEquals("Continue", picked) }
        }
    }
}
