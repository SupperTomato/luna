package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalFileLinks
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.surface
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.chat_close
import dev.hermeskotlin.ui.resources.common_back
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil

internal class TranscriptPreview(val title: String, val content: @Composable () -> Unit)

internal val LocalOpenTranscriptPreview = staticCompositionLocalOf<((TranscriptPreview) -> Unit)?> { null }
internal val LocalTranscriptInlineBudget = compositionLocalOf { 0.dp }
internal val LocalTranscriptContentWidth = compositionLocalOf { 0.dp }

internal fun transcriptInlineBudget(viewport: Dp): Dp = viewport.coerceAtLeast(0.dp) * 0.4f

private val reasoningBlockStart = Regex("""^(?:#{1,6}|[-+*]|([0-9]{1,9})[.)])[ \t]""")

/** Only skip measuring when the prose alone is clearly too tall. Soft breaks needn't start a new line. */
internal fun obviouslyExceedsInlineBudget(
    text: String,
    budget: Dp,
    contentWidth: Dp,
    lineHeight: TextUnit,
    fontSize: TextUnit,
    density: Density,
): Boolean {
    if (budget <= 0.dp || !budget.value.isFinite() || !lineHeight.isSp || !fontSize.isSp) return false
    val height = with(density) { lineHeight.toDp() }
    val em = with(density) { fontSize.toDp() }
    if (height <= 0.dp || em <= 0.dp || !height.value.isFinite() || !em.value.isFinite()) return false

    // The box has 12 dp padding and an 8 dp gap. Allow another half a body and two lines of slack,
    // counting just letters and digits at a quarter em each, even for a single long paragraph.
    val overflow = ((budget - 32.dp).coerceAtLeast(0.dp) / height).toInt() + 1L
    val safeLines = overflow * 3 / 2 + 2
    val width = if (contentWidth.value > 0f) contentWidth else READING_WIDTH
    val lettersPerLine = ceil((width - 24.dp) / (em * 0.25f)).toInt().coerceAtLeast(1)
    var lines = 0
    var paragraphLetters = 0
    var orderedList = false
    var fence: String? = null
    for (raw in text.lineSequence()) {
        // Indented code can scroll sideways and an indented marker needn't close a fence.
        if (raw.startsWith("    ") || raw.startsWith('\t')) continue
        val line = raw.trim()
        val open = fence
        if (open != null) {
            if (line.length >= open.length && line.all { it == open[0] }) fence = null
            continue
        }
        if (line.isEmpty() || line.startsWith("```") || line.startsWith("~~~")) {
            paragraphLetters = 0
            orderedList = false
            if (line.isEmpty()) continue
            // Any fence can become a compact card. Leave code height to the actual renderer too.
            val marker = line.takeWhile { it == line[0] }
            if (marker[0] == '`' && line.indexOf('`', marker.length) >= 0) return false
            fence = marker
            if (++lines >= safeLines) return true
            continue
        }

        // A whole block can disappear into folded HTML or one formula. Don't estimate it from source.
        if ('<' in line || "$$" in line || "\\[" in line || "```" in line || "~~~" in line) return false
        val block = reasoningBlockStart.find(line)
        if (block != null) {
            val number = block.groups[1]?.value
            // Only a list starting with 1 can interrupt a paragraph (e.g. a run of years is prose).
            if (number == null || number == "1" || orderedList || paragraphLetters == 0) {
                paragraphLetters = 0
                orderedList = number != null
            }
        }
        // Stop at links, inline math, tables or chips rather than count hidden text.
        for (ch in line) {
            when (ch) {
                '[', ']', '$', '\\', '|', '&', '\uE200' -> break
            }
            if (!ch.isLetterOrDigit()) continue
            if (paragraphLetters % lettersPerLine == 0) {
                lines++
                if (lines >= safeLines) return true
            }
            paragraphLetters++
        }
    }
    return false
}

@Composable
internal fun AdaptiveTranscriptDisclosure(
    icon: @Composable () -> Unit,
    label: String,
    disclosureKey: String? = null,
    initiallyOpen: Boolean = false,
    obviouslyOverBudget: Boolean = false,
    content: @Composable () -> Unit,
) {
    val openPreview = LocalOpenTranscriptPreview.current
    val budget = LocalTranscriptInlineBudget.current
    var inline by rememberSaveable(disclosureKey) { mutableStateOf<Boolean?>(if (initiallyOpen) null else false) }
    if (openPreview == null || budget <= 0.dp) {
        val expanded = inline ?: initiallyOpen
        Disclosure(icon, label, expanded, { inline = !expanded }, content = content)
        return
    }

    val previewBody by rememberUpdatedState(content)
    val showPreview = { openPreview(TranscriptPreview(label) { previewBody() }) }
    if (obviouslyOverBudget && inline == false) {
        Disclosure(icon, label, expanded = false, onToggle = showPreview, opensPreview = true)
        return
    }
    SubcomposeLayout { constraints ->
        val gap = 8.dp.roundToPx()
        val threshold = budget.roundToPx()
        // Measure the real content at chat width. A closed row only needs one pixel over budget.
        val bodyLimit = if (inline == true) constraints.maxHeight else minOf(constraints.maxHeight, (threshold - gap + 1).coerceAtLeast(1))
        val body = subcompose("body") {
            val shape = RoundedCornerShape(Theme[radii][radiusMedium])
            Box(
                Modifier.fillMaxWidth().border(1.dp, Theme[colors][stroke], shape)
                    .background(Theme[colors][surface], shape).padding(12.dp),
            ) { content() }
        }.single().measure(constraints.copy(minHeight = 0, maxHeight = bodyLimit))
        val usePreview = body.height + gap > threshold
        val expanded = inline ?: (initiallyOpen && !usePreview)
        val header = subcompose("header") {
            SideEffect { if (inline == null) inline = expanded }
            Disclosure(
                icon, label, expanded,
                onToggle = {
                    if (!expanded && usePreview) showPreview()
                    else inline = !expanded
                },
                opensPreview = !expanded && usePreview,
            )
        }.single().measure(constraints.copy(minHeight = 0))
        layout(
            constraints.constrainWidth(maxOf(header.width, if (expanded) body.width else 0)),
            constraints.constrainHeight(header.height + if (expanded) gap + body.height else 0),
        ) {
            header.placeRelative(0, 0)
            if (expanded) body.placeRelative(0, header.height + gap)
        }
    }
}

@Composable
internal fun TranscriptPreviewViewer(
    preview: TranscriptPreview,
    docked: Boolean,
    onOpenFile: (GatewayFile) -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    PlatformBackHandler(enabled = docked, onBack = onDismiss)
    LaunchedEffect(docked) { if (docked) focus.requestFocus() }
    val page = @Composable {
        Column(
            Modifier.fillMaxSize().background(Theme[colors][background])
                .then(if (docked) Modifier.focusRequester(focus).focusable() else Modifier.windowInsetsPadding(WindowInsets.safeDrawing)),
        ) {
            Row(
                Modifier.fillMaxWidth().clearOfWindowControls().padding(start = if (docked) 16.dp else 4.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!docked) IconButton(Lucide.ArrowLeft, stringResource(Res.string.common_back), onDismiss)
                Text(preview.title, modifier = Modifier.weight(1f), style = Theme[typography][title], color = Theme[colors][text])
                if (docked) IconButton(Lucide.X, stringResource(Res.string.chat_close), onDismiss)
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScrollWithBar().padding(horizontal = 16.dp, vertical = 8.dp)) {
                // Keep any nested disclosures in the preview the reader already opened.
                CompositionLocalProvider(
                    LocalOpenTranscriptPreview provides null,
                    LocalFileLinks provides { link -> GatewayFile.fromLink(link)?.let(onOpenFile) },
                ) { preview.content() }
            }
        }
    }
    if (docked) page() else Dialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) { page() }
}
