package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.preview.PageSamples
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Round 5 upstream5's new views in Luna's look, drawn to `shared/ui/build/magpie-snapshots/upstream5-*.png` in Night
 * and Dawn at phone width (360 dp) and on the 340×350 cover screen: the quick picker's Recommended row (B1-12) and
 * the HTML viewer's notices (upstream #751). Invented sample data only.
 */
class Upstream5SnapshotsTest {

    private fun snapshot(name: String, scheme: ColorScheme, width: Int, height: Int, content: @Composable () -> Unit): File {
        val scale = 2f
        val out = File("build/magpie-snapshots/$name.png").absoluteFile
        out.parentFile.mkdirs()
        val errors = mutableListOf<Throwable>()
        val handler = CoroutineExceptionHandler { _, e -> errors += e }
        ImageComposeScene((width * scale).toInt(), (height * scale).toInt(), Density(scale), coroutineContext = Dispatchers.Unconfined + handler) {
            hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(scheme) {
                CompositionLocalProvider(
                    LocalLunaMotion provides false, LocalAccentPalette provides AccentPalette.Moonlight, LocalLunaSheetInline provides true,
                ) {
                    SkyBackground(Modifier.fillMaxSize()) { content() }
                }
            }
        }.use { scene ->
            var frame = 0L
            while (frame < 14) {
                scene.render(frame * 100_000_000L).close()
                Thread.sleep(40)
                frame++
            }
            scene.render(frame * 100_000_000L).use { image ->
                requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { out.writeBytes(it.bytes) }
            }
        }
        errors.firstOrNull { "during measure layout" !in it.message.orEmpty() }?.let { throw it }
        assertTrue(out.length() > 1000, "nothing drawn to $out")
        return out
    }

    private fun each(name: String, content: @Composable () -> Unit) {
        for ((mode, scheme) in listOf("night" to MoonlightNight, "dawn" to MoonlightDawn)) {
            snapshot("upstream5-$name-$mode", scheme, 360, 880, content)
            snapshot("upstream5-$name-cover-$mode", scheme, 340, 350, content)
        }
    }

    @Test
    fun theQuickPickerWithTheGatewaysRecommendedModel() {
        val catalog = PageSamples.modelCatalog
        val current = catalog.providers.first { it.slug == "openrouter" }.models.first()
        each("quick-recommended") {
            CompositionLocalProvider(LocalRecommendedModel provides { _: String -> "deepseek/deepseek-v4" }) {
                Column(Modifier.fillMaxSize()) {
                    QuickModelList(
                        picker = ModelPickerState(catalog = catalog), selection = ModelSelection(current.id, current.provider, current),
                        query = TextFieldState(), note = null, onBack = {}, onRefresh = {}, onPick = {}, onSettings = {}, currentEffort = null,
                    )
                }
            }
        }
    }

    @Test
    fun theHtmlViewersNotices() {
        each("html-limit") {
            FileViewerPage(
                GatewayFile("/reports/trip-plan.html"), {}, load = { error("unused") },
                download = { FileDownload.Failed(FileProblem.Unreachable) },
                htmlPreview = { FileDownload.Failed(FileProblem.TooLargeToPreview) },
            )
        }
        each("html-encoding") {
            FileViewerPage(
                GatewayFile("/reports/legacy.html"), {}, load = { error("unused") },
                download = { error("unused") },
                htmlPreview = { FileDownload.Ready("<p>Caf".encodeToByteArray() + 0xe9.toByte() + "</p>".encodeToByteArray()) },
            )
        }
    }
}
