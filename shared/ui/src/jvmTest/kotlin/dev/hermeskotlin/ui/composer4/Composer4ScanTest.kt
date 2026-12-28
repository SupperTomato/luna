package dev.hermeskotlin.ui.composer4

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.chat.AttachSheet
import dev.hermeskotlin.ui.chat.AttachmentPicker
import dev.hermeskotlin.ui.magpie.magpieLunaSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals

/** Scan document: where + offers it, the scan's name, and the sheet of the camera's pages. */
@OptIn(ExperimentalTestApi::class)
class Composer4ScanTest {

    private class Picker(override val canScanDocument: Boolean) : AttachmentPicker {
        var scans = 0
        override fun pickPhotos() {}
        override fun takePhoto() {}
        override fun pickFiles() {}
        override fun scanDocument() { scans++ }
    }

    @Test
    fun aScanIsNamedForWhenItWasMade() {
        assertEquals("Scan 2026-12-08 09.05.pdf", composer4ScanName(2026, 12, 8, 9, 5))
    }

    @Test
    fun aPageIsSizedAt200Dpi() {
        // A4 at 200 dpi is 1654 x 2339 px: about 595 x 842 points.
        assertEquals(595 to 842, composer4PdfPageSize(1654, 2339))
        assertEquals(842 to 595, composer4PdfPageSize(2339, 1654))
        assertEquals(1 to 1, composer4PdfPageSize(1, 0))
    }

    @Test
    fun plusOffersScanDocumentOnlyWhereThePickerCanScan() = runComposeUiTest {
        val scanning = Picker(canScanDocument = true)
        setContent { hermesTheme(AccentPalette.Moonlight)(ColorScheme.Dark) { AttachSheet(visible = true, onDismiss = {}, picker = scanning) } }
        waitForIdle()
        onNodeWithText("Scan document").assertExists()
    }

    @Test
    fun noScanRowWithoutAScanner() = runComposeUiTest {
        setContent { hermesTheme(AccentPalette.Moonlight)(ColorScheme.Dark) { AttachSheet(visible = true, onDismiss = {}, picker = Picker(canScanDocument = false)) } }
        waitForIdle()
        onNodeWithText("Scan document").assertDoesNotExist()
    }

    @Test
    fun theBlankPageTakesTheNextUntilTheScanIsFull() = runComposeUiTest {
        var taken by mutableIntStateOf(COMPOSER4_SCAN_MAX_PAGES - 1)
        setContent {
            hermesTheme(AccentPalette.Moonlight)(ColorScheme.Dark) {
                Column { Composer4ScanPages(List(taken) { null }, busy = false, onAddPage = { taken++ }, onAttach = {}, onDiscard = {}) }
            }
        }
        onNodeWithText("Page 20").assertDoesNotExist()
        onNodeWithText("Add page").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        onNodeWithText("Page 20").assertExists()
        onNodeWithText("Add page").assertIsNotEnabled()
        onNodeWithText("Attach PDF").assertIsEnabled()
    }

    @Test
    fun nothingChangesThePagesWhileThePdfIsMade() = runComposeUiTest {
        setContent {
            hermesTheme(AccentPalette.Moonlight)(ColorScheme.Dark) {
                Column { Composer4ScanPages(listOf(null, null), busy = true, onAddPage = {}, onAttach = {}, onDiscard = {}) }
            }
        }
        for (key in listOf("Add page", "Attach PDF", "Discard")) onNodeWithText(key).assertIsNotEnabled()
    }

    @Test
    fun thePagesSheet() {
        val pages: List<ImageBitmap?> = listOf(null, null, null)
        for (dark in listOf(true, false)) {
            val mode = if (dark) "night" else "dawn"
            for ((name, w, h) in listOf(Triple("phone", 412, 760), Triple("cover", 340, 350))) {
                magpieLunaSnapshot("composer4-scan-pages-$name-$mode", w, h, dark) {
                    Column(Modifier.padding(top = 34.dp, bottom = 16.dp)) { Composer4ScanPages(pages, busy = false, onAddPage = {}, onAttach = {}, onDiscard = {}) }
                }
            }
        }
    }
}
