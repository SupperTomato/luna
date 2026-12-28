package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.composeunstyled.theme.ColorScheme
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.components.SkyBackground
import dev.hermeskotlin.designsystem.hermesTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Draws [content] in the app's theme, [widthDp] by [heightDp] at 2x, to `shared/ui/build/magpie-snapshots/[name].png`,
 * so a tab's look can be checked by eye. Draw a tab's view from a decoded reply (not its loading wrapper): frames
 * are drawn for about a second, enough for the strings and fonts, not for a network read.
 */
internal fun magpieSnapshot(
    name: String,
    widthDp: Int = 412,
    heightDp: Int = 1600,
    dark: Boolean = false,
    content: @Composable () -> Unit,
): File {
    val scale = 2f
    val out = File("build/magpie-snapshots/$name.png").absoluteFile
    out.parentFile.mkdirs()
    ImageComposeScene((widthDp * scale).toInt(), (heightDp * scale).toInt(), Density(scale)) {
        HermesTheme(if (dark) ColorScheme.Dark else ColorScheme.Light) {
            Box(Modifier.fillMaxSize().background(Theme[colors][background])) { content() }
        }
    }.use { scene ->
        var image = scene.render(0)
        for (frame in 1..12) {
            Thread.sleep(80)
            image = scene.render(frame * 100_000_000L)
        }
        out.writeBytes(requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
    }
    return out
}

/**
 * [magpieSnapshot] in Luna's look: Moonlight's Night ([dark]) or Dawn over the sky, still (one frame of each
 * animation), 360dp wide like the design's phones. With [page], [content] is drawn as that tab opened from the page's
 * list, under its head.
 */
internal fun magpieLunaSnapshot(
    name: String,
    widthDp: Int = 360,
    heightDp: Int = 1600,
    dark: Boolean = false,
    page: MagpieTab? = null,
    place: String = "Home gateway",
    content: @Composable () -> Unit,
): File {
    val scale = 2f
    val out = File("build/magpie-snapshots/$name.png").absoluteFile
    out.parentFile.mkdirs()
    ImageComposeScene((widthDp * scale).toInt(), (heightDp * scale).toInt(), Density(scale)) {
        hermesTheme(AccentPalette.Moonlight)(if (dark) MoonlightNight else MoonlightDawn) {
            CompositionLocalProvider(
                LocalLunaMotion provides false,
                LocalAccentPalette provides AccentPalette.Moonlight,
                // A wide page is a desktop's, with its controls a mouse's size.
                LocalDesktopLayout provides (widthDp >= 760),
            ) {
                SkyBackground(Modifier.fillMaxSize()) {
                    if (page == null) {
                        content()
                    } else {
                        MagpieView(MagpieUiState(tab = page), onBack = {}, onSelect = {}, onRefresh = {}, place = place, startsOpen = true) { content() }
                    }
                }
            }
        }
    }.use { scene ->
        var image = scene.render(0)
        for (frame in 1..12) {
            Thread.sleep(80)
            image = scene.render(frame * 100_000_000L)
        }
        out.writeBytes(requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
    }
    return out
}

/** A phone's visible area with long synthetic labels, using the same content in both themes. */
internal fun magpieLunaPhoneSnapshots(
    page: MagpieTab,
    name: String = page.name.lowercase(),
    content: @Composable () -> Unit,
) {
    for ((mode, dark) in listOf("night" to true, "dawn" to false)) {
        val file = magpieLunaSnapshot(
            "$name-viewport-$mode",
            heightDp = 800,
            dark = dark,
            page = page,
            place = "Northern Research and Development Gateway",
            content = content,
        )
        assertTrue(file.length() > 1000, "nothing drawn to $file")
    }
}

class MagpieSnapshotsTest {

    /** A phone's list of every tab, whole; a wide window's list with a tab beside it; and a flip phone's cover. */
    @Test
    fun drawsThePageWithItsListOfTabs() {
        for ((mode, dark) in listOf("night" to true, "dawn" to false)) {
            for ((size, width, height) in listOf(Triple("phone", 360, 1500), Triple("wide", 1000, 700), Triple("cover", 340, 350))) {
                val file = magpieLunaSnapshot("page-list-$size-$mode", widthDp = width, heightDp = height, dark = dark) {
                    MagpieView(
                        MagpieUiState(),
                        onBack = {},
                        onSelect = {},
                        onRefresh = {},
                        place = "Home gateway",
                        now = { MagpieNow("2 requests under way, and every account answers", busy = true) },
                    ) {
                        MagpieTabScroll { MagpieEmpty() }
                    }
                }
                assertTrue(file.length() > 1000, "nothing drawn to $file")
            }
        }
    }
}
