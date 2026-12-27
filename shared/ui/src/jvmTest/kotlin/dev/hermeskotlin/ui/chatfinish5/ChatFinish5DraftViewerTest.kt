package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.designsystem.HermesTheme
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Draft photos open in Luna's image viewer with Mark up and Remove (chatfinish5). Invented pictures only. */
@OptIn(ExperimentalTestApi::class)
class ChatFinish5DraftViewerTest {
    private fun jpeg(color: Color, w: Int = 120, h: Int = 160): ByteArray {
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.color = color
        g.fillRect(0, 0, w, h)
        g.color = Color(0xE8, 0xD9, 0xA8)
        g.fillOval(w / 4, h / 3, w / 2, w / 2)
        g.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(image, "jpg", it) }.toByteArray()
    }

    private val a = OutgoingAttachment("att-a", "garden-a.jpg", "image/jpeg", jpeg(Color(0x4F, 0x6B, 0x4A)))
    private val b = OutgoingAttachment("att-b", "garden-b.jpg", "image/jpeg", jpeg(Color(0x3A, 0x50, 0x68)))
    private val clip = OutgoingAttachment("att-v", "clip.mp4", "video/mp4", ByteArray(64))
    private val streamed = OutgoingAttachment("att-s", "big.jpg", "image/jpeg", ByteArray(0))

    @Test
    fun onlyPhotosHeldInTheDraftAreShown() {
        assertEquals(listOf("att-a", "att-b"), chatFinish5DraftPhotos(listOf(a, clip, b, streamed)).map { it.id })
        assertEquals(listOf("luna-draft:att-a"), chatFinish5DraftMedia(listOf(a)).map { it.source })
    }

    @Test
    fun removingShowsTheNextPhotoElseTheOneBefore() {
        val ids = listOf("p1", "p2", "p3")
        assertEquals("p2", chatFinish5AfterRemove(ids, "p1"))
        assertEquals("p3", chatFinish5AfterRemove(ids, "p2"))
        assertEquals("p2", chatFinish5AfterRemove(ids, "p3"))
        assertNull(chatFinish5AfterRemove(listOf("p1"), "p1"))
    }

    @Test
    fun aDraftPhotoOpensWithMarkUpAndRemove() = runDesktopComposeUiTest(width = 360, height = 760) {
        val removed = mutableListOf<String>()
        val marked = mutableListOf<String>()
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Box(Modifier.fillMaxSize()) {
                    var draft by remember { mutableStateOf(listOf(a, clip, b)) }
                    val open = rememberChatFinish5DraftViewer(draft, { id ->
                        removed += id
                        draft = draft.filterNot { it.id == id }
                    }, { marked += it.id })
                    LaunchedEffect(Unit) {
                        // A video's tap isn't the viewer's: nothing opens.
                        open(clip)
                        open(a)
                    }
                }
            }
        }
        waitForIdle()
        onNodeWithText("garden-a.jpg").assertExists()
        onNodeWithContentDescription("Mark up").assertExists()
        onNodeWithContentDescription("Remove from the message").performClick()
        waitForIdle()
        assertEquals(listOf("att-a"), removed)
        // The next photo shows; the last one left keeps the viewer open.
        onNodeWithText("garden-b.jpg").assertExists()
        onNodeWithContentDescription("Mark up").performClick()
        waitForIdle()
        assertEquals(listOf("att-b"), marked)
        onNodeWithContentDescription("Mark up").assertDoesNotExist()
    }

    @Test
    fun theViewerDraws() {
        for ((name, w, h) in listOf(Triple("phone", 360, 760), Triple("cover", 340, 350))) {
            runDesktopComposeUiTest(width = w * 2, height = h * 2) {
                setContent {
                    HermesTheme(ColorScheme.Dark) {
                        CompositionLocalProvider(LocalDensity provides Density(2f)) {
                            Box(Modifier.fillMaxSize()) {
                                val open = rememberChatFinish5DraftViewer(listOf(a, b), {}, {})
                                LaunchedEffect(Unit) { open(b) }
                            }
                        }
                    }
                }
                waitForIdle()
                onNodeWithText("garden-b.jpg").assertExists()
                val out = File("build/magpie-snapshots/chatfinish5-draft-viewer-$name.png").absoluteFile
                out.parentFile.mkdirs()
                // The viewer is a dialog: its own root, drawn over the window's.
                val roots = onAllNodes(isRoot())
                ImageIO.write(roots[roots.fetchSemanticsNodes().size - 1].captureToImage().toAwtImage(), "png", out)
                assertTrue(out.length() > 1000)
            }
        }
    }
}
