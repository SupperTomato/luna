package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Offset
import dev.hermeskotlin.ui.magpie.magpieLunaSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Luna's camera screen (chatfinish5) over a stand-in picture: photo, recording, a video's review. Night and Dawn. */
class LunaCamera5SnapshotsTest {
    /** A soft gradient where the camera's picture would be. */
    private val fakePreview: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A5068), Color(0xFF8A7A5C), Color(0xFF2B2B2B)))))
    }

    /** Built inside the composition: a bitmap made before it fails when the class runs alone. */
    @Composable
    private fun frame(): ImageBitmap {
        val bitmap = ImageBitmap(320, 480)
        val canvas = Canvas(bitmap)
        canvas.drawRect(0f, 0f, 320f, 480f, Paint().apply { color = Color(0xFF4F6B4A) })
        canvas.drawCircle(Offset(160f, 220f), 90f, Paint().apply { color = Color(0xFFD8C79A) })
        return bitmap
    }

    private fun both(name: String, widthDp: Int, heightDp: Int, content: @Composable () -> Unit) {
        for ((mode, dark) in listOf("night" to true, "dawn" to false)) {
            assertTrue(magpieLunaSnapshot("chatfinish5-camera-$name-$mode", widthDp, heightDp, dark, content = content).length() > 1000)
        }
    }

    private fun screen(state: LunaCamera5State): @Composable () -> Unit = {
        LunaCamera5View(state, fakePreview, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun photoMode() {
        both("photo", 360, 760, screen(LunaCamera5State()))
        both("photo-cover", 340, 350, screen(LunaCamera5State()))
    }

    @Test
    fun recordingWithoutTheMic() {
        val state = LunaCamera5State(mode = LunaCamera5Mode.Video, recording = true, recordedMs = 67_000, recordedBytes = 12_340_000, noMic = true)
        both("recording", 360, 760, screen(state))
        both("recording-cover", 340, 350, screen(state))
    }

    @Test
    fun aVideosReview() {
        val review: @Composable () -> Unit = {
            LunaCamera5View(
                LunaCamera5State(mode = LunaCamera5Mode.Video, review = LunaCamera5Shot(LunaCamera5Mode.Video, frame(), seconds = 12, bytes = 4_200_000, withSound = false)),
                fakePreview, {}, {}, {}, {}, {}, {},
            )
        }
        both("review", 360, 760, review)
        both("review-cover", 340, 350, review)
    }

    @Test
    fun theTimerAndSizesRead() {
        assertEquals("0:00", lunaCamera5Timer(0))
        assertEquals("1:07", lunaCamera5Timer(67_900))
        assertEquals("12.3", lunaCamera5Megabytes(12_340_000))
        assertEquals("0.0", lunaCamera5Megabytes(-5))
        assertTrue(LunaCamera5Shot(LunaCamera5Mode.Video, null, bytes = Long.MAX_VALUE).tooLarge)
    }
}
