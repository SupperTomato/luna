package dev.hermeskotlin.ui.terminal

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.terminal.TerminalGateway
import dev.hermeskotlin.core.terminal.TerminalKind
import dev.hermeskotlin.core.terminal.TerminalSession
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.ui.files.FilesMarkupEditor
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ObsidianToolsTest {
    @Test fun unpaintedTerminalCellsFollowTheNightCanvas() = runComposeUiTest {
        val fake = TerminalGateway(mintTicket = { _, _ -> ApiResult.Failed(404, "offline") }, dial = { _, _, _ -> error("not dialled") })
        val session = TerminalSession(TerminalKind.HostShell, GatewayUrl.parse("http://gateway.test"), null, fake, CoroutineScope(Dispatchers.Unconfined), cols = 30, rows = 8)
        setContent {
            HermesTheme(MoonlightNight) {
                TerminalView(session, remember { TerminalViewState() }, remember { FocusRequester() }, Modifier.size(288.dp, 160.dp).testTag("terminal"))
            }
        }
        val image = onNodeWithTag("terminal").captureToImage().toPixelMap()
        assertEquals(Color.Black, image[image.width / 2, image.height / 2])
        runOnIdle { assertEquals(0, session.emulator.defaultBackground) }
    }

    @Test fun whiteInkIsSelectableAndKeepsItsFullHitArea() = runComposeUiTest {
        val bytes = ByteArrayOutputStream().apply { ImageIO.write(BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", this) }.toByteArray()
        val image = OutgoingAttachment("ink", "sample.png", "image/png", bytes, null)
        setContent { HermesTheme(MoonlightNight) { FilesMarkupEditor(image, {}, {}) } }
        val white = onNodeWithContentDescription("White")
        val before = white.getUnclippedBoundsInRoot()
        white.performClick().assertIsSelected()
        val after = white.getUnclippedBoundsInRoot()
        assertTrue(before.width >= 48.dp && before.height >= 48.dp, "Ink target too small: $before")
        assertEquals(before, after)
    }
}
