package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import dev.hermeskotlin.designsystem.icons.BookMarked
import dev.hermeskotlin.designsystem.icons.GitCompare
import dev.hermeskotlin.designsystem.icons.Glyphs
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.applyAppLanguage
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The + sheet: what can be attached comes first and together, the message's tools after it under their own heading. */
@OptIn(ExperimentalTestApi::class)
class ObsidianAttachTest {
    private val locale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() {
        applyAppLanguage(null)
        Locale.setDefault(locale)
    }

    private class Picker(private val picked: (String) -> Unit) : AttachmentPicker {
        override val canScanDocument = true
        override val canRecordVideo = true
        override fun pickPhotos() = picked("photos")
        override fun takePhoto() = picked("camera")
        override fun pickFiles() = picked("files")
        override fun scanDocument() = picked("scan")
        override fun recordVideo() = picked("video")
    }

    @Composable
    private fun Phone(scheme: ColorScheme, language: String = "en", content: @Composable () -> Unit) {
        ProvideAppLanguage(language) {
            HermesTheme(scheme) { CompositionLocalProvider(LocalDesktopLayout provides false, content = content) }
        }
    }

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun mediaAndToolsAreTwoNamedGroupsAndEachChoiceClosesTheSheetFirst() {
        val media = listOf("Photos" to "photos", "Camera" to "camera", "Files" to "files", "Scan document" to "scan", "Record video" to "video")
        for (scheme in listOf(ColorScheme.Light, ColorScheme.Dark)) runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
            val done = mutableListOf<String>()
            setContent {
                Phone(scheme) {
                    AttachSheet(
                        visible = true, onDismiss = { done += "closed" }, picker = Picker { done += it },
                        more = listOf(
                            ComposerTool("Compare two models", Glyphs.GitCompare) { done += "compare" },
                            ComposerTool("Prompts and modes", Glyphs.BookMarked) { done += "prompts" },
                        ),
                    )
                }
            }
            waitForIdle()
            val tools = onNodeWithText("Tools for this message").performScrollTo().assertIsDisplayed().assert(isHeading).getUnclippedBoundsInRoot()
            val attach = onNodeWithText("Photos and files").assert(isHeading).getUnclippedBoundsInRoot()
            for ((name, _) in media) {
                val tile = onNodeWithText(name).getUnclippedBoundsInRoot()
                assertTrue(tile.top >= attach.bottom && tile.bottom <= tools.top, "$name belongs with what can be attached")
            }
            assertTrue(onNodeWithText("Compare two models").getUnclippedBoundsInRoot().top >= tools.bottom)
            for ((name, action) in media + listOf("Compare two models" to "compare", "Prompts and modes" to "prompts")) {
                onNodeWithText(name).performScrollTo().performClick()
                runOnIdle {
                    assertEquals(listOf("closed", action), done)
                    done.clear()
                }
            }
        }
    }

    @Test
    fun withNoToolsThereIsNoToolsHeading() = runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
        setContent { Phone(ColorScheme.Dark) { AttachSheet(visible = true, onDismiss = {}, picker = Picker {}, subtitle = "Up to 4 files, 5 MB each") } }
        waitForIdle()
        onNodeWithText("Up to 4 files, 5 MB each").assertIsDisplayed()
        onNodeWithText("Tools for this message").assertDoesNotExist()
        onNodeWithText("Drafts").assertDoesNotExist()
    }

    @Test
    fun everythingToAttachShowsOnACoverScreenWithoutScrolling() {
        for (language in listOf("en", "de", "hu")) runSkikoComposeUiTest(size = Size(340f, 350f), density = Density(1f)) {
            setContent { Phone(ColorScheme.Dark, language) { AttachSheet(visible = true, onDismiss = {}, picker = Picker {}) } }
            waitForIdle()
            val words = when (language) {
                "de" -> listOf("Fotos", "Kamera", "Dateien", "Dokument scannen", "Video aufnehmen")
                "hu" -> listOf("Fotók", "Kamera", "Fájlok", "Dokumentum beolvasása", "Videó felvétele")
                else -> listOf("Photos", "Camera", "Files", "Scan document", "Record video")
            }
            for (word in words) onNodeWithText(word).assertIsDisplayed()
        }
    }
}
