package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chatextras4.ChatReplay
import dev.hermeskotlin.core.chatextras4.ChatReplays
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.icons.FileCode
import dev.hermeskotlin.designsystem.icons.FileJson
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Image as ImageIcon
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.skyBottom
import dev.hermeskotlin.designsystem.skyTop
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.composer3.ComposerChoice
import dev.hermeskotlin.ui.composer3.ComposerSheetKey
import dev.hermeskotlin.ui.composer3.ComposerSheetList
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Share replay: the chat as a redacted HTML page, Markdown, JSON or a 1200x630 PNG card, made on this device and
 * written only where the user saves or shares it. Safe Share is on each time the sheet opens.
 */
@Composable
internal fun ReplaySheet(visible: Boolean, state: ChatState, title: String, sessionId: String?, onDismiss: () -> Unit) {
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        var safe by rememberSaveable(visible) { mutableStateOf(true) }
        val model = state.model
        val replay = remember(state.messages, title, safe, model) {
            runCatching { ChatReplays.build(title, sessionId, model, state.messages, safeShare = safe) }.getOrNull()
        }
        val media = rememberMediaActions()
        val scope = rememberCoroutineScope()
        val measurer = rememberTextMeasurer()
        val card = ReplayCardColors(
            top = Theme[colors][skyTop], bottom = Theme[colors][skyBottom], accent = Theme[colors][accentText],
            ink = Theme[colors][textColor], dim = Theme[colors][textSecondary],
        )
        val labels = ReplayCardWords(
            eyebrow = stringResource(Res.string.cx4_replay_card_eyebrow),
            counts = replay?.let { stringResource(Res.string.moon_composer_replay_counts, it.prompts, it.replies, it.toolCalls) }.orEmpty(),
            safe = stringResource(Res.string.cx4_replay_card_safe),
        )
        val serif = Theme[typography][titleStyle]
        val sans = Theme[typography][body]
        val image = remember(replay, card, labels, serif, sans) {
            replay?.let { runCatching { drawReplayCard(it, measurer, card, labels, serif, sans) }.getOrNull() }
        }
        var notice by remember { mutableStateOf<String?>(null) }
        fun export(bytes: ByteArray, name: String) {
            scope.launch {
                if (isDesktop) notice = media.saveOutcome(bytes, name)?.text else media.share(bytes, name)
            }
        }
        ReplaySheetView(
            safe = safe,
            onSafe = { safe = it },
            replay = replay,
            card = image,
            notice = notice,
            onHtml = { replay?.let { export(ChatReplays.html(it).encodeToByteArray(), ChatReplays.fileName(it, "html")) } },
            onMarkdown = { replay?.let { export(ChatReplays.markdown(it).encodeToByteArray(), ChatReplays.fileName(it, "md")) } },
            onJson = { replay?.let { export(ChatReplays.json(it).encodeToByteArray(), ChatReplays.fileName(it, "json")) } },
            onCard = {
                val r = replay ?: return@ReplaySheetView
                val png = image?.let { runCatching { dev.hermeskotlin.ui.files.filesEncodePng(it) }.getOrNull() } ?: return@ReplaySheetView
                export(png, ChatReplays.fileName(r, "png"))
            },
        )
    }
}

/** What a replay can go out as, the likeliest first. */
private enum class ReplayFormat { Page, Picture, Markdown, Json }

/**
 * The sheet, pure: the replay's picture, what Safe Share does with it, and the format it goes out in, which the one key at
 * the foot shares (saves, on a desktop).
 */
@Composable
internal fun ColumnScope.ReplaySheetView(
    safe: Boolean,
    onSafe: (Boolean) -> Unit,
    replay: ChatReplay?,
    card: ImageBitmap?,
    notice: String?,
    onHtml: () -> Unit,
    onMarkdown: () -> Unit,
    onJson: () -> Unit,
    onCard: () -> Unit,
) {
    var format by remember { mutableStateOf(ReplayFormat.Page) }
    ComposerSheetList(
        top = { SheetHeader(stringResource(Res.string.cx4_replay_title), stringResource(Res.string.cx4_replay_subtitle)) },
        foot = {
            if (notice != null) {
                Text(
                    notice,
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                    modifier = Modifier.padding(bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            ComposerSheetKey(
                stringResource(if (isDesktop) Res.string.chat_save else Res.string.chat_share),
                onClick = when (format) {
                    ReplayFormat.Page -> onHtml
                    ReplayFormat.Picture -> onCard
                    ReplayFormat.Markdown -> onMarkdown
                    ReplayFormat.Json -> onJson
                },
                enabled = replay != null && replay.events.isNotEmpty() && (format != ReplayFormat.Picture || card != null),
            )
        },
        most = Dp.Unspecified,
    ) {
        if (card != null) {
            Image(
                card,
                contentDescription = stringResource(Res.string.cx4_replay_card_preview),
                modifier = Modifier
                    .padding(horizontal = LunaSheetEdge)
                    .fillMaxWidth()
                    .aspectRatio(CARD_WIDTH.toFloat() / CARD_HEIGHT)
                    .clip(RoundedCornerShape(Theme[radii][radiusMedium])),
            )
        }
        Column(Modifier.padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, top = 8.dp)) {
            SwitchRow(stringResource(Res.string.cx4_replay_safe), stringResource(if (safe) Res.string.cx4_replay_safe_on else Res.string.cx4_replay_safe_off), safe, onSafe)
        }
        val found = replay?.redactions?.total ?: 0
        Text(
            when {
                !safe -> stringResource(Res.string.cx4_replay_unsafe_warning)
                found > 0 -> pluralStringResource(Res.plurals.moon_composer_replay_replaced, found, found)
                else -> stringResource(Res.string.cx4_replay_nothing_found)
            },
            style = Theme[typography][bodySmall],
            // What one has to know before sharing stands out; that all is well doesn't.
            color = Theme[colors][if (safe) textSecondary else textColor],
            modifier = Modifier.padding(horizontal = LunaSheetEdge),
        )
        LunaSheetLabel(stringResource(Res.string.moon_composer_replay_format), Modifier.padding(top = 6.dp))
        Column(Modifier.selectableGroup()) {
            ReplayFormat.entries.forEach { one ->
                val (name, detail, icon) = when (one) {
                    ReplayFormat.Page -> Triple(Res.string.cx4_replay_html, Res.string.moon_composer_replay_page, Glyphs.FileCode)
                    ReplayFormat.Picture -> Triple(Res.string.cx4_replay_card, Res.string.moon_composer_replay_picture, Glyphs.ImageIcon)
                    ReplayFormat.Markdown -> Triple(Res.string.cx4_replay_markdown, Res.string.moon_composer_replay_markdown, Glyphs.FileText)
                    ReplayFormat.Json -> Triple(Res.string.cx4_replay_json, Res.string.moon_composer_replay_json, Glyphs.FileJson)
                }
                ComposerChoice(stringResource(name), picked = one == format, onPick = { format = one }, detail = stringResource(detail), icon = icon)
            }
        }
    }
}

internal data class ReplayCardColors(val top: Color, val bottom: Color, val accent: Color, val ink: Color, val dim: Color)
internal data class ReplayCardWords(val eyebrow: String, val counts: String, val safe: String)

private const val CARD_WIDTH = 1200
private const val CARD_HEIGHT = 630

/**
 * The 1200x630 share card: a young moon in the page's sky, the chat's title in the [serif], and at its foot, in the
 * [sans], its counts and the Safe Share mark.
 */
internal fun drawReplayCard(
    replay: ChatReplay,
    measurer: TextMeasurer,
    colors: ReplayCardColors,
    words: ReplayCardWords,
    serif: TextStyle = TextStyle.Default,
    sans: TextStyle = TextStyle.Default,
): ImageBitmap {
    val image = ImageBitmap(CARD_WIDTH, CARD_HEIGHT)
    val cardDensity = Density(1f)
    CanvasDrawScope().draw(cardDensity, LayoutDirection.Ltr, Canvas(image), Size(CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat())) {
        drawRect(Brush.verticalGradient(listOf(colors.top, colors.bottom)))
        // Lit from the right, as it is while it grows: the disc, and its own shadow over the rest of it.
        val moon = Offset(1064f, 136f)
        drawCircle(colors.accent, radius = 64f, center = moon)
        drawCircle(colors.top, radius = 62f, center = moon + Offset(-26f, -8f))
        val margin = 72f
        // Measured at the card's own scale (1 px = 1 unit), not the screen's, so the layout is the same on every device.
        fun line(text: String, style: TextStyle, maxLines: Int = 1) = measurer.measure(
            text, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines, density = cardDensity,
            // Clear of the moon.
            constraints = Constraints(maxWidth = (moon.x - 64f - 40f - margin).toInt()),
        )
        fun small(text: String, color: Color) = line(text, sans.copy(color = color, fontSize = 28.sp, lineHeight = 38.sp))
        drawText(small(words.eyebrow, colors.dim), topLeft = Offset(margin, margin))
        drawText(line(replay.title, serif.copy(color = colors.ink, fontSize = 72.sp, lineHeight = 82.sp), maxLines = 3), topLeft = Offset(margin, 136f))
        // From the foot up: without the Safe Share mark the counts take its place.
        var foot = CARD_HEIGHT - margin
        val last = if (replay.safeShare) listOf(small(words.safe, colors.accent), small(words.counts, colors.dim)) else listOf(small(words.counts, colors.dim))
        for (text in last) {
            foot -= text.size.height
            drawText(text, topLeft = Offset(margin, foot))
        }
    }
    return image
}
