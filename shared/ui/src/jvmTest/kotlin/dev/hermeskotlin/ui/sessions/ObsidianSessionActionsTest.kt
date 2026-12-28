package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.ProvideAppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ObsidianSessionActionsTest {
    @Test
    fun destructiveActionHasItsOwnHitAreaAfterArchive() =
        runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
            val calls = mutableListOf<String>()
            setContent {
                ProvideAppLanguage("en") {
                    CompositionLocalProvider(LocalDesktopLayout provides false) {
                        HermesTheme(ColorScheme.Dark) {
                            ChatActionsSheet(
                                session = SessionSummary("example", title = "Project"), onDismiss = {},
                                onTogglePinned = {}, onRename = {}, onUsage = {}, onExport = {},
                                onToggleArchived = { calls += "archive" }, onDelete = { calls += "delete" },
                            )
                        }
                    }
                }
            }
            val archive = onNodeWithText("Archive").assertIsDisplayed().getUnclippedBoundsInRoot()
            val delete = onNodeWithText("Delete").assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(delete.top - archive.bottom >= 8.dp, "Separate destructive action from Archive: $archive / $delete")
            onNodeWithText("Archive").performClick()
            runOnIdle { assertEquals(listOf("archive"), calls) }
        }
}
