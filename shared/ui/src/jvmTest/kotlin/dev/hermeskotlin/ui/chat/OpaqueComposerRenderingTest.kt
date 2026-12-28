package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.TodoItem
import dev.hermeskotlin.core.chat.TodoList
import dev.hermeskotlin.core.chat.TodoStatus
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.WallpaperStrength
import dev.hermeskotlin.core.slash.SlashSuggestion
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.preview.PreviewChatActions
import dev.hermeskotlin.ui.voice.DictationState
import dev.hermeskotlin.ui.voice.VoiceChatState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OpaqueComposerRenderingTest {
    @Test
    fun bottomBackdropCoversPlanAndComposerButLeavesCommandListOverWallpaper() = runComposeUiTest {
        val opaque = mutableStateOf(false)
        val showCommands = mutableStateOf(false)
        val wallpaperColor = mutableStateOf(Color.Magenta)
        var page = Color.Unspecified
        setContent {
            HermesTheme(ColorScheme.Dark) {
                page = Theme[colors][background]
                Conversation(opaque.value, desktop = false, empty = false, commands = showCommands.value, wallpaperColor = wallpaperColor.value)
            }
        }

        // The composer's horizon is solid by itself, whatever the setting.
        fun assertOpaqueDraft(nextWallpaper: Color) {
            val draftY = rowCenter("Draft")
            val exposedY = onNodeWithTag("conversation").fetchSemanticsNode().boundsInRoot.center.y
            val draft = edgePixel(draftY)
            val exposed = edgePixel(exposedY)
            runOnIdle { wallpaperColor.value = nextWallpaper }
            assertNotEquals(exposed, edgePixel(exposedY), "The exposed wallpaper must change")
            assertEquals(draft, edgePixel(draftY), "The wallpaper must not show through the composer")
            assertEquals(1f, draft.alpha)
        }

        // Under the plan, over the end of the horizon's curve, which has fallen away at the screen's side.
        fun overTheCurve() = edgePixel(rowBottom("Last plan, 1 of 1 done") + 6)
        assertNotEquals(page, overTheCurve())
        assertOpaqueDraft(Color.Green)
        runOnIdle { opaque.value = true }
        assertEquals(page, overTheCurve())
        assertEquals(page, edgePixel(rowCenter("Last plan, 1 of 1 done")))
        assertOpaqueDraft(Color.Magenta)

        runOnIdle { showCommands.value = true }
        assertTrue(rowBottom("/help") < rowTop("Last plan, 1 of 1 done"))
        assertEquals(page, overTheCurve())
        assertNotEquals(page, edgePixel(rowCenter("/help")))
        assertEquals(page, edgePixel(rowCenter("Last plan, 1 of 1 done")))
        assertOpaqueDraft(Color.Green)
    }

    @Test
    fun aWideWindowKeepsItsWallpaperBesideTheComposer() = runComposeUiTest {
        val opaque = mutableStateOf(false)
        var page = Color.Unspecified
        setContent {
            HermesTheme(ColorScheme.Dark) {
                page = Theme[colors][background]
                Conversation(opaque.value, desktop = true, empty = true, commands = true, width = 1000.dp)
            }
        }

        val before = edgePixel(rowCenter("Draft"))
        assertNotEquals(page, before)
        runOnIdle { opaque.value = true }
        assertEquals(before, edgePixel(rowCenter("Draft")))
    }

    private fun ComposeUiTest.rowTop(text: String) = onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top
    private fun ComposeUiTest.rowBottom(text: String) = onNodeWithText(text).fetchSemanticsNode().boundsInRoot.bottom
    private fun ComposeUiTest.rowCenter(text: String) = (rowTop(text) + rowBottom(text)) / 2

    private fun ComposeUiTest.edgePixel(y: Float): Color {
        val root = onNodeWithTag("conversation")
        val top = root.fetchSemanticsNode().boundsInRoot.top
        return root.captureToImage().toPixelMap()[2, (y - top).toInt()]
    }

    @Composable
    private fun Conversation(
        opaque: Boolean,
        desktop: Boolean,
        empty: Boolean,
        commands: Boolean,
        wallpaperColor: Color = Color.Magenta,
        width: Dp = 360.dp,
    ) {
        // Create the bitmap inside the scene, after Compose has registered its graphics.
        val wallpaper = remember(wallpaperColor) {
            ImageBitmap(8, 8).also {
                Canvas(it).drawRect(Rect(0f, 0f, 8f, 8f), Paint().apply { color = wallpaperColor })
            }
        }
        CompositionLocalProvider(
            LocalDesktopLayout provides desktop,
            LocalAppSettings provides AppSettings(opaqueComposer = opaque, showPet = false, wallpaperStrength = WallpaperStrength.Strong),
        ) {
            Box(Modifier.size(width, 640.dp).testTag("conversation")) {
                ChatView(
                    title = "Conversation",
                    state = ChatState(
                        storedSessionId = "chat",
                        historyLoaded = true,
                        messages = if (empty) emptyList() else listOf(ChatMessage.User("user", "Plan the work")),
                        todos = if (empty) null else TodoList(listOf(TodoItem("1", "Do the work", TodoStatus.Completed)), 1),
                    ),
                    picker = ModelPickerState(), connected = true, attachments = emptyList(), attachmentError = null,
                    voiceChat = VoiceChatState(), dictation = DictationState(), sprite = null,
                    suggestions = if (commands) listOf(SlashSuggestion("/help", "/help")) else emptyList(),
                    placeholder = "Message", notice = null, actions = remember { PreviewChatActions("Draft") },
                    onOpenSidebar = {}, onNewChat = null, onOpenMenu = null, onOpenModels = {},
                    onAttach = {}, onDictate = {}, onVoiceChat = {}, onOpenPets = {}, onViewImage = {}, onNotice = {},
                    wallpaper = wallpaper,
                )
            }
        }
    }
}
