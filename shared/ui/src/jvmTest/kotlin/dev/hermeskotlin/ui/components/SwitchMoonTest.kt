package dev.hermeskotlin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.background as ground
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.hermesTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** A switch says on by its moon: full and lit at the far end, on a track that stays quiet. Drawn to `build/magpie-snapshots`. */
@OptIn(ExperimentalTestApi::class)
class SwitchMoonTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun onAndOffAreToldApartByTheMoonAlone() {
        for ((mode, scheme) in listOf("night" to MoonlightNight, "dawn" to MoonlightDawn)) runDesktopComposeUiTest(width = 520, height = 260) {
            setContent {
                hermesTheme(AccentPalette.Moonlight)(scheme) {
                    CompositionLocalProvider(LocalLunaMotion provides false, LocalDesktopLayout provides false, LocalDensity provides Density(4f)) {
                        Box(Modifier.testTag("page").background(Theme[colors][ground])) {
                            Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column { Switch(true, Modifier.testTag("on")) }
                                Column { Switch(false, Modifier.testTag("off")) }
                            }
                        }
                    }
                }
            }
            waitForIdle()
            val picture = onNodeWithTag("page").captureToImage()
            File("build/magpie-snapshots").mkdirs()
            Image.makeFromBitmap(picture.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.let { File("build/magpie-snapshots/luna-switch-$mode.png").writeBytes(it.bytes) }
            val on = onNodeWithTag("on").captureToImage().toPixelMap()
            val off = onNodeWithTag("off").captureToImage().toPixelMap()
            // The middle of the thumb at either end, and the bare track at the other.
            fun PixelMap.near() = this[height / 2, height / 2]
            fun PixelMap.far() = this[width - height / 2, height / 2]
            assertTrue(contrast(on.far(), on.near()) >= 4.5f, "$mode: the full moon on its track, ${contrast(on.far(), on.near())}")
            // The unlit middle of a crescent shows its track; the lit moon is far from that.
            if (mode == "night") assertTrue(contrast(on.far(), off.near()) >= 3f, "the full moon beside the crescent: ${contrast(on.far(), off.near())}")
            // At night only the moon shines; by day it is the track that goes dark round a pale moon.
            if (mode == "night") {
                assertTrue(contrast(on.near(), off.far()) <= 2f, "the track itself hardly changes: ${contrast(on.near(), off.far())}")
            } else {
                assertTrue(on.far().luminance() > on.near().luminance(), "the moon is the pale one")
            }
        }
    }
}
