package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.designsystem.HermesTheme
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ViewerPreviewReuseTest {
    @Test
    fun anUncachedPreviewOpensFullScreenWithoutASecondDownload() = runDesktopComposeUiTest(width = 900, height = 600) {
        val item = ReplyMedia("/coast.png", "Coast", isImage = true)
        val png = ByteArrayOutputStream().use { out ->
            ImageIO.write(BufferedImage(16, 12, BufferedImage.TYPE_INT_RGB), "png", out)
            out.toByteArray()
        }
        val loads = AtomicInteger()
        setContent {
            HermesTheme {
                var request by remember { mutableStateOf<ViewerImage?>(null) }
                CompositionLocalProvider(
                    LocalMediaLoader provides { loads.incrementAndGet(); png },
                    LocalOpenImage provides { request = it },
                ) {
                    ReplyMediaList(listOf(item))
                    request?.let { ImageViewer(it) { request = null } }
                }
            }
        }
        val picture = hasContentDescription(item.name) and !isSelectable()
        val preview = picture and hasClickAction()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(preview).fetchSemanticsNodes().size == 1 }
        assertEquals(1, loads.get())
        onNode(preview).performClick()
        val opened = hasAnyAncestor(isDialog()) and picture
        waitUntil(timeoutMillis = 5_000) { onAllNodes(opened).fetchSemanticsNodes().size == 1 }
        assertEquals(1, loads.get())
    }
}
