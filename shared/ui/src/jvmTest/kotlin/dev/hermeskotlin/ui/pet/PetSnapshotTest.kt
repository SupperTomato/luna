package dev.hermeskotlin.ui.pet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.pet.PetChoice
import dev.hermeskotlin.core.pet.PetGallery
import dev.hermeskotlin.core.pet.PetSprite
import dev.hermeskotlin.core.pet.PetState
import dev.hermeskotlin.ui.magpie.magpieSnapshot
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertTrue

/** Pets on their worlds, over the composer and in the gallery, drawn to PNGs in build/magpie-snapshots to look at. All invented. */
class PetSnapshotTest {

    /** A round creature with two eyes, one to a frame: orange, so that the picture shows whether the moonlight took its colour. */
    private fun picture(columns: Int, rows: Int): ByteArray {
        val surface = Surface.makeRasterN32Premul(WIDTH * columns, HEIGHT * rows)
        val body = Paint().apply { color = Color.makeRGB(222, 128, 40) }
        val belly = Paint().apply { color = Color.makeRGB(250, 226, 180) }
        val eye = Paint().apply { color = Color.makeRGB(20, 16, 12) }
        for (row in 0 until rows) for (column in 0 until columns) {
            val x = WIDTH * column + WIDTH / 2f
            val y = HEIGHT * row + HEIGHT / 2f
            surface.canvas.drawOval(Rect.makeLTRB(x - 70, y - 60, x + 70, y + 90), body)
            surface.canvas.drawOval(Rect.makeLTRB(x - 38, y + 6, x + 38, y + 80), belly)
            for (side in listOf(-28f, 28f)) surface.canvas.drawCircle(x + side, y - 18, 11f, eye)
        }
        return requireNotNull(surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)).bytes
    }

    private val sprite = PetSprite(
        slug = "marrow", displayName = "Marrow", sheet = picture(columns = 6, rows = PetSprite.DEFAULT_ROWS.size), revision = "r1",
        frameW = WIDTH, frameH = HEIGHT, loopMs = 1_100, scale = 0.33,
        framesPerState = 6, framesByState = emptyMap(), framesByRow = emptyMap(), stateRows = PetSprite.DEFAULT_ROWS,
    )

    private val pets = listOf("Marrow", "Tansy", "Bolt", "Old Harbour Cat", "Pip", "Clover", "Ember").map { name ->
        PetChoice(slug = name.lowercase().replace(' ', '-'), displayName = name, installed = true, spritesheetUrl = "", generated = false)
    }

    @Test
    fun petsStandOnTheirWorlds() {
        val thumbnail = picture(columns = 1, rows = 1)
        val state = PetGalleryState(gallery = PetGallery(enabled = true, active = "marrow", pets = pets))
        for (dark in listOf(false, true)) {
            val file = magpieSnapshot("pets-${if (dark) "dark" else "light"}", 360, 520, dark) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        for (pose in listOf(PetState.Idle, PetState.Run, PetState.Waiting)) PetView(sprite, pose, onClick = {})
                    }
                    PetGalleryView(state, query = "", thumbnail = { thumbnail }, onRetry = {}, search = {}, onAdopt = {})
                }
            }
            assertTrue(file.length() > 0)
        }
    }

    private companion object {
        const val WIDTH = 192
        const val HEIGHT = 208
    }
}
