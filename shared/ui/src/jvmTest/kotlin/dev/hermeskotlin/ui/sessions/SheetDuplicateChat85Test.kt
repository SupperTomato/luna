package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.threads.ChatThread
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.resources.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class SheetDuplicateChat85Test {
    @Test fun phoneAt360InNight() = checkAction(ColorScheme.Dark)
    @Test fun phoneAt360InDawn() = checkAction(ColorScheme.Light)

    @Test
    fun aThreadsCopyUsesItsListedTipAndAnUnsupportedGatewayDoesNotOfferOpen() =
        runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
            val thread = ChatThread("thread", "Notes", "root")
            val target = mutableStateOf<ThreadRow?>(ThreadRow(thread, SessionSummary("tip", lineageIds = listOf("root", "tip"))))
            val requested = mutableStateOf<String?>(null)
            setContent {
                ProvideAppLanguage("en") {
                    CompositionLocalProvider(LocalDesktopLayout provides false) {
                        HermesTheme(ColorScheme.Dark) {
                            ThreadActionsSheet(
                                row = target.value, shown = listOf(thread), onDismiss = { target.value = null },
                                onStartFresh = {}, onRename = {}, onMove = { _, _ -> }, onReorder = {}, onRemove = {},
                                onDuplicate = { requested.value = it.id },
                            )
                            if (requested.value != null) DuplicateChatDialog(
                                DuplicateChatState(failure = said(Res.string.branch85_unsupported)),
                                onDismiss = {}, onOpen = { error("No copy") },
                            )
                        }
                    }
                }
            }
            onNodeWithText("Duplicate chat").assertIsDisplayed().performClick()
            assertEquals("tip", requested.value)
            onNodeWithText("Try /branch", substring = true).assertIsDisplayed()
            onNodeWithText("Open").assertDoesNotExist()
            onNodeWithText("Done").assertIsDisplayed()
        }

    private fun checkAction(scheme: ColorScheme) = runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
        val parent = SessionSummary("saved", title = "Original", archived = true)
        val target = mutableStateOf<SessionSummary?>(parent)
        val copy = SessionSummary("new", title = "Long title ".repeat(100))
        val completed = mutableStateOf(false)
        var requested: String? = null
        var opened: String? = null
        setContent {
            ProvideAppLanguage("en") {
                CompositionLocalProvider(LocalDesktopLayout provides false) {
                    HermesTheme(scheme) {
                        ChatActionsSheet(
                            session = target.value, onDismiss = { target.value = null },
                            onTogglePinned = {}, onRename = {}, onToggleArchived = {}, onDelete = {},
                            onDuplicate = { requested = it.id; completed.value = true },
                        )
                        if (completed.value) {
                            DuplicateChatDialog(DuplicateChatState(child = copy), onDismiss = {}, onOpen = { opened = copy.id })
                        }
                    }
                }
            }
        }
        onNodeWithText("Duplicate chat").assertIsDisplayed().performClick()
        onNodeWithText("Chat duplicated").assertIsDisplayed()
        assertEquals("saved", requested)
        assertNull(opened)
        onNodeWithText("Open").assertIsDisplayed().performClick()
        assertEquals("new", opened)
    }
}
