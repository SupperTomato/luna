package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.core.media.MediaType
import dev.hermeskotlin.designsystem.HermesTheme
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow

/** The clip card, the video window's buttons and the full-screen viewer, at the sizes a phone gives them. */
@OptIn(ExperimentalTestApi::class)
class ObsidianMediaViewsTest {
    private val song = PlayableMedia("song", null, "A long recording of the morning walk.mp3", MediaType.Audio)
    private val film = PlayableMedia("film", null, "Film.mp4", MediaType.Video)
    private val coast = ReplyMedia("/coast.png", "Coast", isImage = true)
    private val hills = ReplyMedia("/hills.png", "Hills", isImage = true)
    private val png = ByteArrayOutputStream().also {
        ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", it)
    }.toByteArray()

    private class FakePlayer(playing: PlaybackState, shown: ShownVideo? = null) : ChatMediaPlayer by NoMediaPlayer {
        val seeks = mutableListOf<Long>()
        override val available = true
        override val state = MutableStateFlow(playing)
        override val video = MutableStateFlow(shown)
        override fun seekTo(key: String, positionMs: Long) {
            seeks += positionMs
        }
    }

    private fun playingSong() = FakePlayer(
        PlaybackState(song.key, song, PlaybackPhase.Playing, positionMs = 10_000, durationMs = 100_000),
    )

    private fun fullScreenFilm(phase: PlaybackPhase) = FakePlayer(
        PlaybackState(film.key, film, phase, positionMs = 10_000, durationMs = 100_000),
        ShownVideo(film, VideoMode.Full),
    )

    private val seekBar = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)

    private fun ComposeUiTest.bounds(description: String): Rect =
        onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot

    @Test
    fun aPlayingClipsSeekBarHasTheCardsWidthOnANarrowPhone() = runDesktopComposeUiTest(width = 320, height = 400) {
        val player = playingSong()
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalChatMediaPlayer provides player) {
                    // A clip stands on its message's margin, and its keys' targets reach a little past that.
                    Box(Modifier.width(320.dp).padding(horizontal = 16.dp)) { MediaCard(song, save = { null }) }
                }
            }
        }
        val bar = onNode(seekBar).fetchSemanticsNode().boundsInRoot
        val save = bounds("Save ${song.name}")
        val share = bounds("Share: ${song.name}")
        assertTrue(bar.width >= 200f, "The seek bar is too short to aim at: $bar")
        assertTrue(bar.top >= save.bottom && bar.top >= share.bottom, "The seek bar $bar sits beside the file's buttons $save $share")
        assertTrue(save.width >= 36f && share.right <= 320f, "The file's buttons don't fit: $save $share")
    }

    @Test
    fun aClipIsSoughtFromTheRightInARightToLeftLayout() = runDesktopComposeUiTest(width = 320, height = 400) {
        val player = playingSong()
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(
                    LocalChatMediaPlayer provides player,
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                ) {
                    Box(Modifier.width(320.dp)) { MediaCard(song, save = null) }
                }
            }
        }
        onNode(seekBar).performMouseInput { click(Offset(width * 0.25f, height / 2f)) }
        runOnIdle {
            assertTrue(player.seeks.single() in 70_000L..80_000L, "A quarter in from the left is three quarters through: ${player.seeks}")
        }
    }

    @Test
    fun aNarrowVideoWindowKeepsItsButtonsApart() = runDesktopComposeUiTest(width = 200, height = 300) {
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Box(Modifier.width(84.dp).height(150.dp)) {
                    VideoControls(
                        Modifier.matchParentSize(), film.name, film,
                        PlaybackState(film.key, film, PlaybackPhase.Paused), {}, {}, {},
                    )
                }
            }
        }
        val close = bounds("Close ${film.name}")
        val play = bounds("Play ${film.name}")
        val full = bounds("Full screen")
        assertTrue(close.bottom <= play.top && play.bottom <= full.top, "Buttons overlap: $close $play $full")
        assertTrue(full.right <= 84f && full.bottom <= 150f, "Full screen leaves the window: $full")
    }

    @Test
    fun aPlayingFilmsNameAndKeysLeaveAndComeBackWithAPress() = runDesktopComposeUiTest(width = 360, height = 640) {
        val player = fullScreenFilm(PlaybackPhase.Playing)
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalChatMediaPlayer provides player) { VideoViewer() }
            }
        }
        val name = onNodeWithText(film.name)
        val close = onNodeWithContentDescription("Close")
        name.assertExists()
        close.assertExists()
        mainClock.advanceTimeBy(4_000)
        name.assertDoesNotExist()
        close.assertDoesNotExist()
        onNode(isDialog()).performMouseInput { click(center) }
        name.assertExists()
        close.assertExists()
    }

    @Test
    fun aFilmThatStandsStillKeepsItsNameAndKeys() = runDesktopComposeUiTest(width = 360, height = 640) {
        val player = fullScreenFilm(PlaybackPhase.Paused)
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalChatMediaPlayer provides player) { VideoViewer() }
            }
        }
        onNodeWithContentDescription("Close").assertExists()
        mainClock.advanceTimeBy(10_000)
        onNodeWithText(film.name).assertExists()
        onNodeWithContentDescription("Close").assertExists()
    }

    @Test
    fun theViewerSaysWhichOfTheReplysPicturesItShows() = runDesktopComposeUiTest(width = 360, height = 640) {
        val gallery = ViewerGallery(listOf(coast, hills), ReplyImageGalleryState())
        val request = ViewerImage(coast.name, coast.source, gallery = gallery)
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalMediaLoader provides { png }) {
                    ImageViewer(request, onDismiss = {})
                }
            }
        }
        waitUntil { onAllNodes(hasContentDescription(coast.name) and !isSelectable()).fetchSemanticsNodes().size == 1 }
        onNodeWithText("1 / 2").assertExists()
        onNode(isSelectable() and hasContentDescription(hills.name)).performClick()
        onNodeWithText("2 / 2").assertExists()
        onNodeWithText("1 / 2").assertDoesNotExist()
    }

    @Test
    fun hidingTheViewersBarNeverRefitsThePictureEvenAtALargeFont() = runDesktopComposeUiTest(width = 360, height = 640) {
        val gallery = ViewerGallery(listOf(coast, hills), ReplyImageGalleryState())
        val request = ViewerImage(coast.name, coast.source, gallery = gallery)
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(
                    LocalMediaLoader provides { png },
                    LocalDensity provides Density(1f, fontScale = 2f),
                ) {
                    ImageViewer(request, onDismiss = {})
                }
            }
        }
        val large = hasContentDescription(coast.name) and !isSelectable()
        waitUntil { onAllNodes(large).fetchSemanticsNodes().size == 1 }
        val shown = onNode(large).fetchSemanticsNode().boundsInRoot
        onNode(large).performMouseInput { click(center) }
        mainClock.advanceTimeBy(400)
        onNodeWithContentDescription("Close").assertDoesNotExist()
        assertEquals(shown, onNode(large).fetchSemanticsNode().boundsInRoot)
    }
}
