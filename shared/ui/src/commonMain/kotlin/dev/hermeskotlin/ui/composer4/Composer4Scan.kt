package dev.hermeskotlin.ui.composer4

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.danger as dangerColor
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.ScanText
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.AttachmentPicker
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.WordKey
import dev.hermeskotlin.ui.composer3.ComposerSheetForm
import dev.hermeskotlin.ui.composer3.ComposerSheetKey
import dev.hermeskotlin.ui.composer3.inShortWindow
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * Scan a document into a PDF attachment (composer4, R4-1-11): + › Scan document. The full build opens Google's document
 * scanner (edges found, pages straightened, several pages), which hands back one PDF; the foss build takes the pages with
 * the camera, one after another, and Luna puts them into one PDF. Either way it waits in the composer as one PDF
 * attachment and goes to the gateway only when the message is sent. After Redde's scan-to-PDF (goosehouse-llc/redde,
 * FSL-1.1-MIT): reimplemented, no code copied.
 */

/** Most pages one camera scan takes; Google's scanner is given the same limit. */
const val COMPOSER4_SCAN_MAX_PAGES = 20

/** A scan's file name, from the local time it was made: `Scan 2026-12-18 14.05.pdf`. */
fun composer4ScanName(year: Int, month: Int, day: Int, hour: Int, minute: Int): String =
    "Scan $year-${pad(month)}-${pad(day)} ${pad(hour)}.${pad(minute)}.pdf"

private fun pad(n: Int) = n.toString().padStart(2, '0')

/** A scanned page's long side in pixels: about 200 dpi on A4's 11.7 inches. */
const val COMPOSER4_SCAN_PAGE_LONG_EDGE = 2339

/** A page [widthPx] by [heightPx] at 200 dpi, in PDF points (72 to the inch), each side at least 1. */
fun composer4PdfPageSize(widthPx: Int, heightPx: Int): Pair<Int, Int> =
    (widthPx * 72 / 200).coerceAtLeast(1) to (heightPx * 72 / 200).coerceAtLeast(1)

/** The + sheet's Scan document row, where the picker can scan (Android). */
@Composable
fun Composer4AttachScan(picker: AttachmentPicker, pick: (() -> Unit) -> Unit) {
    if (!picker.canScanDocument) return
    SheetAction(stringResource(Res.string.composer4_scan), Glyphs.ScanText, onClick = { pick(picker::scanDocument) })
}

/**
 * The camera scan's pages so far (the foss build, or where Google's scanner can't run), on a sheet of their own. [busy]
 * while the PDF is being made. Closing the sheet discards the pages, as Discard does.
 */
@Composable
fun Composer4ScanPagesDialog(
    pages: List<ImageBitmap?>?,
    busy: Boolean,
    onAddPage: () -> Unit,
    onAttach: () -> Unit,
    onDiscard: () -> Unit,
) {
    // Kept while the sheet slides away, so it doesn't empty as it goes.
    var shown by remember { mutableStateOf(pages.orEmpty()) }
    if (pages != null) shown = pages
    val open = pages != null
    BottomSheet(visible = open, onDismiss = onDiscard) {
        // Its keys do nothing on the way out: there are no pages left to attach or to add to.
        Composer4ScanPages(shown, busy, { if (open) onAddPage() }, { if (open) onAttach() }, { if (open) onDiscard() })
    }
}

/** What stands on that sheet: the pages, what becomes of them, Attach PDF, and Discard in words alone under it. */
@Composable
internal fun ColumnScope.Composer4ScanPages(pages: List<ImageBitmap?>, busy: Boolean, onAddPage: () -> Unit, onAttach: () -> Unit, onDiscard: () -> Unit) {
    ComposerSheetForm(
        stringResource(Res.string.composer4_scan_pages_title),
        pluralStringResource(Res.plurals.composer4_scan_pages, pages.size, pages.size),
        foot = {
            ComposerSheetKey(stringResource(Res.string.composer4_scan_attach), onAttach, enabled = pages.isNotEmpty(), loading = busy)
            WordKey(
                stringResource(Res.string.composer4_scan_discard),
                onDiscard,
                Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
                tint = Theme[colors][dangerColor],
                enabled = !busy,
            )
        },
    ) {
        PageStrip(pages, canAdd = !busy && pages.size < COMPOSER4_SCAN_MAX_PAGES, onAddPage)
        Text(stringResource(Res.string.composer4_scan_pages_note), style = Theme[typography][caption], color = Theme[colors][textTertiary])
    }
}

/** How tall the pages stand, and in a short window (the cover screen), where the keys want their room. */
private val PAGE_TALL = 148.dp
private val PAGE_SMALL = 88.dp

/** A page whose picture isn't there yet has a phone photo's shape, width to height. */
private const val PAGE_SHAPE = 3f / 4f

/** The pages from side to side of the sheet, in order, and after the last one the place for the next. */
@Composable
private fun PageStrip(pages: List<ImageBitmap?>, canAdd: Boolean, onAddPage: () -> Unit) {
    val tall = if (inShortWindow()) PAGE_SMALL else PAGE_TALL
    val scroll = rememberScrollState()
    // The page just taken and the place for the next one stay in sight as the strip grows.
    LaunchedEffect(scroll) { snapshotFlow { scroll.maxValue }.collect { if (it != Int.MAX_VALUE) scroll.scrollTo(it) } }
    Row(
        Modifier.reach(LunaSheetEdge, LunaSheetEdge).fadeWhereMore(scroll, sideways = true).horizontalScroll(scroll).padding(horizontal = LunaSheetEdge),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        pages.forEachIndexed { index, page -> ScannedPage(page, index + 1, tall) }
        NextPage(tall, canAdd, onAddPage)
    }
}

/** One page, seen whole: all are as tall as each other, and a photo taken on its side is wider. */
@Composable
private fun ScannedPage(page: ImageBitmap?, number: Int, tall: Dp) {
    val shape = if (page == null) PAGE_SHAPE else (page.width.toFloat() / page.height).coerceIn(0.4f, 2.5f)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .height(tall)
                .aspectRatio(shape, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(Theme[radii][radiusXSmall]))
                .background(Theme[colors][surface2]),
            contentAlignment = Alignment.Center,
        ) {
            if (page != null) {
                Image(page, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            } else {
                UnstyledIcon(Glyphs.FileText.duotone(), contentDescription = null, tint = Theme[colors][textMuted], modifier = Modifier.size(26.dp))
            }
        }
        Text(stringResource(Res.string.composer4_scan_page_number, number), style = Theme[typography][caption], color = Theme[colors][textTertiary])
    }
}

/** The page still to be taken: blank, as large as the others, and pressed to take it. */
@Composable
private fun NextPage(tall: Dp, enabled: Boolean, onClick: () -> Unit) {
    val corners = RoundedCornerShape(Theme[radii][radiusXSmall])
    val press = remember { MutableInteractionSource() }
    Column(
        Modifier.handCursor(enabled).clickable(press, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .height(tall)
                .aspectRatio(PAGE_SHAPE, matchHeightConstraintsFirst = true)
                .clip(corners)
                .background(pressFill(press, rest = Theme[colors][surface2]))
                .indication(press, rememberHoverIndication(Theme[colors][textColor], corners)),
            contentAlignment = Alignment.Center,
        ) {
            UnstyledIcon(Glyphs.Plus, contentDescription = null, tint = Theme[colors][if (enabled) accentText else textMuted], modifier = Modifier.size(26.dp))
        }
        Text(stringResource(Res.string.composer4_scan_add_page), style = Theme[typography][labelStyle], color = Theme[colors][if (enabled) textColor else textMuted])
    }
}
