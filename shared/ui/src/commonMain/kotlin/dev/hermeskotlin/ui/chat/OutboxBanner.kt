package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.OutboxEntry
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.components.outerShadow
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Only prompts still waiting for the open chat. A preview has no outbox. */
@Composable
internal fun OutboxBanner(model: ChatViewModel?) {
    val outbox = model?.offlineOutbox ?: return
    val session by model.outboxSession.collectAsState()
    val chat = session ?: return
    key(model, chat) {
        val scope = rememberCoroutineScope()
        val waiting by remember(outbox) { outbox.editable(chat) }.collectAsState(initial = emptyList())
        var missed by remember { mutableStateOf(false) }
        if (missed) DockLine(stringResource(Res.string.mobile85_outbox_changed), lit = 0f, tone = PhaseTone.Quiet, onDismiss = { missed = false })
        val edit: (List<OutboxEntry>) -> Unit = { selected ->
            scope.launch {
                // Once withdrawn, the text must reach its own draft even if this view goes away during storage.
                withContext(NonCancellable) {
                    val complete = model.editOutbox(chat, selected.mapTo(HashSet()) { it.id }) { scope.isActive }
                    if (scope.isActive) missed = !complete
                }
            }
        }
        val (drafts, queued) = waiting.partition { it.reviewOnly }
        if (drafts.isNotEmpty()) OutboxControls(drafts, edit)
        if (queued.isNotEmpty()) OutboxControls(queued, edit)
    }
}

/**
 * The line that says how many prompts wait, a dark moon for ones that go by themselves once the link is back and a copper
 * one for those only the user can send again. Edit brings a single one straight back to the composer; of several it asks
 * which.
 */
@Composable
internal fun OutboxControls(waiting: List<OutboxEntry>, onEdit: (List<OutboxEntry>) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    // Once: the sheet's rows and its key are still there to be tapped while it slides away.
    val choose: (List<OutboxEntry>) -> Unit = { picked ->
        if (choosing) {
            choosing = false
            onEdit(picked)
        }
    }
    val review = waiting.firstOrNull()?.reviewOnly == true
    val words = if (review) pluralStringResource(Res.plurals.moon_composer_outbox_unsure, waiting.size, waiting.size)
        else stringResource(Res.string.chat_outbox_waiting, waiting.size)
    DockLine(
        words,
        lit = if (review) 1f else 0f,
        tone = if (review) PhaseTone.NeedsYou else PhaseTone.Quiet,
        action = stringResource(Res.string.chat_outbox_edit),
        onAction = { if (waiting.size == 1) onEdit(waiting) else choosing = true },
    )
    BottomSheet(visible = choosing, onDismiss = { choosing = false }) {
        SheetHeader(words, subtitle = stringResource(if (review) Res.string.moon_composer_outbox_review else Res.string.mobile85_outbox_hint))
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            waiting.forEach { entry ->
                key(entry.id) { WaitingRow(entry, onClick = { choose(listOf(entry)) }) }
            }
        }
        Button(
            stringResource(Res.string.mobile85_outbox_edit_all),
            onClick = { choose(waiting) },
            modifier = Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 12.dp),
            size = ButtonSize.Large,
        )
    }
}

/** A prompt that waits, a line of the ledger: when it was written, then as much of it as tells it from the others. */
@Composable
private fun WaitingRow(entry: OutboxEntry, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageCardSide)
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button, onClick = onClick)
            .padding(horizontal = SheetGutter - PageCardSide, vertical = 11.dp),
    ) {
        Text(
            ledgerTime(entry.createdAtMillis / 1000.0),
            style = Theme[typography][caption].copy(lineHeight = 24.sp),
            color = Theme[colors][textMuted],
            singleLine = true,
            modifier = Modifier.width(ledgerTimeWidth()),
        )
        Text(
            entry.text.trim().replace('\n', ' '),
            style = Theme[typography][body].copy(fontWeight = FontWeight.Medium),
            color = Theme[colors][textColor],
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * One line of the dock over the composer, for how the chat stands: a small moon ([lit] and [tone] as [PhaseMark] draws
 * them), what is so in plain [words], what to know about it ([detail]), and at most one thing to do ([action]). The action
 * stands at the line's end, and under the words once they would run to more than [DOCK_LINES] lines beside it.
 * [onDismiss] puts the line away. There is no box round it: it stands on the page's own ground ([dockGround]), its words
 * on the page's margin.
 */
@Composable
internal fun DockLine(
    words: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    lit: Float = 1f,
    tone: PhaseTone = PhaseTone.Lit,
    maxLines: Int = Int.MAX_VALUE,
    action: String? = null,
    onAction: () -> Unit = {},
    onDismiss: (() -> Unit)? = null,
) {
    DockLineLayout(
        words = words,
        modifier = modifier.fillMaxWidth().dockGround(),
        edge = PageGutter,
        markWidth = DOCK_MARK,
        detail = detail,
        maxLines = maxLines,
        live = true,
        action = action,
        onAction = onAction,
        dismiss = stringResource(Res.string.chat_dismiss),
        onDismiss = onDismiss,
    ) {
        // The moon stands on the first line as a letter does, whatever the text size.
        PhaseMark(lit, Modifier.alignBy { it.measuredHeight }, size = DOCK_MARK, tone = tone)
    }
}

/**
 * The same line inside the composer's own pane, over the words being written: how they will be sent, or what the app
 * offers to do with them. [icon] says which it is; without one a moon says that something is done, or that it isn't ([lit]
 * 0), and the words are read out as they show.
 */
@Composable
internal fun ComposerLine(
    words: String,
    icon: ImageVector? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    dismiss: String = stringResource(Res.string.chat_dismiss),
    onDismiss: (() -> Unit)? = null,
    lit: Float = 1f,
) {
    DockLineLayout(
        words = words,
        modifier = Modifier.fillMaxWidth(),
        edge = ComposerEdge,
        markWidth = if (icon == null) DOCK_MARK else LINE_GLYPH,
        detail = null,
        maxLines = Int.MAX_VALUE,
        live = icon == null,
        action = action,
        onAction = onAction,
        dismiss = dismiss,
        onDismiss = onDismiss,
    ) {
        if (icon == null) {
            PhaseMark(lit, Modifier.alignBy { it.measuredHeight }, size = DOCK_MARK, tone = if (lit > 0f) PhaseTone.Lit else PhaseTone.Quiet)
        } else {
            // Its middle on the middle of the first line's small letters.
            UnstyledIcon(
                icon.duotone(),
                contentDescription = null,
                tint = Theme[colors][accentText],
                modifier = Modifier.size(LINE_GLYPH).alignBy { it.measuredHeight * 3 / 4 },
            )
        }
    }
}

/**
 * A key with nothing round it until it is held: a finger's size, its [content] [BareKeyAir] in from its sides, so that a
 * row of them which starts that much before a margin has its words on the margin.
 */
@Composable
internal fun BareKey(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    Box(
        modifier
            .clip(shape)
            .background(pressFill(press))
            .handCursor(enabled)
            .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), enabled = enabled, role = Role.Button, onClick = onClick)
            .sizeIn(minWidth = MinTouchTarget, minHeight = MinTouchTarget)
            .padding(horizontal = BareKeyAir),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

internal val BareKeyAir = 12.dp

/**
 * A [BareKey] that is its [words] alone: what one can do about the line it stands beside or under, in the danger colour where
 * that destroys something. It keeps [BareKeyAir] at each side of its words. [spoken] is what a screen reader says where the
 * word alone doesn't tell.
 */
@Composable
internal fun WordKey(
    words: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Theme[colors][textColor], enabled: Boolean = true,
    spoken: String? = null,
) {
    BareKey(onClick, if (spoken == null) modifier else modifier.semantics { contentDescription = spoken }, enabled) {
        Text(words, style = Theme[typography][eyebrow], color = if (enabled) tint else Theme[colors][textMuted])
    }
}

/** How a [DockLine] and a [ComposerLine] are laid out: the [mark] and the words from [edge], what to do about it at the other end. */
@Composable
private fun DockLineLayout(
    words: String,
    modifier: Modifier,
    edge: Dp,
    markWidth: Dp,
    detail: String?,
    maxLines: Int,
    live: Boolean,
    action: String?,
    onAction: () -> Unit,
    dismiss: String,
    onDismiss: (() -> Unit)?,
    mark: @Composable RowScope.() -> Unit,
) {
    val style = Theme[typography][bodySmall]
    val target = if (action != null || onDismiss != null) MinTouchTarget else 0.dp
    // The cross's glyph, or the action's last letter, ends on the margin; both have more round them than they show.
    val end = (edge - if (onDismiss != null) (MinTouchTarget - DISMISS_GLYPH) / 2 else ButtonSize.Small.horizontalPadding).coerceAtLeast(0.dp)
    val says = @Composable {
        Box(
            Modifier.heightIn(min = target).padding(top = DOCK_FADE, bottom = DOCK_FADE, end = ButtonSize.Small.horizontalPadding),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                Modifier.semantics(mergeDescendants = true) { if (live) liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(MARK_GAP),
            ) {
                mark()
                Column(Modifier.weight(1f, fill = false).alignByBaseline()) {
                    Text(words, style = style, color = Theme[colors][textColor], maxLines = maxLines, overflow = TextOverflow.Ellipsis)
                    if (detail != null) Text(detail, style = style, color = Theme[colors][textSecondary])
                }
            }
        }
    }
    val does = @Composable {
        if (action != null) {
            Button(
                action,
                onClick = onAction,
                // Under the words, it starts where they do.
                modifier = Modifier.padding(start = markWidth + MARK_GAP - ButtonSize.Small.horizontalPadding).heightIn(min = MinTouchTarget),
                variant = ButtonVariant.Ghost,
                size = ButtonSize.Small,
            )
        }
    }
    val closes = @Composable {
        if (onDismiss != null) {
            IconButton(Glyphs.X, contentDescription = dismiss, onClick = onDismiss, tint = Theme[colors][textTertiary], iconSize = DISMISS_GLYPH)
        }
    }
    Layout(contents = listOf(says, does, closes), modifier = modifier.padding(start = edge, end = end)) { (said, keys, crosses), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val key = keys.firstOrNull()?.measure(loose)
        val cross = crosses.firstOrNull()?.measure(loose)
        val room = (constraints.maxWidth - (cross?.width ?: 0)).coerceAtLeast(0)
        val beside = (room - (key?.width ?: 0)).coerceAtLeast(0)
        val most = (style.lineHeight * DOCK_LINES).roundToPx() + (DOCK_FADE * 2).roundToPx()
        val under = key != null && said.first().minIntrinsicHeight(beside) > most
        val text = said.first().measure(loose.copy(maxWidth = if (under) room else beside))
        val line = maxOf(text.height, cross?.height ?: 0, if (under) 0 else key?.height ?: 0)
        layout(constraints.maxWidth, line + if (under) key?.height ?: 0 else 0) {
            text.placeRelative(0, (line - text.height) / 2)
            key?.placeRelative(if (under) 0 else room - key.width, if (under) line else (line - key.height) / 2)
            cross?.placeRelative(constraints.maxWidth - cross.width, if (under) 0 else (line - cross.height) / 2)
        }
    }
}

/**
 * The page's own ground under something that stands over the conversation, gone at its top and foot: what scrolls
 * underneath doesn't run through its words, and there is no edge to see.
 */
@Composable
internal fun Modifier.dockGround(): Modifier {
    val page = Theme[colors][groundColor].copy(alpha = 1f)
    return drawWithCache {
        val fade = (DOCK_FADE.toPx() / size.height.coerceAtLeast(1f)).coerceAtMost(0.5f)
        val ground = Brush.verticalGradient(0f to page.copy(alpha = 0f), fade to page, 1f - fade to page, 1f to page.copy(alpha = 0f))
        onDrawBehind { drawRect(ground) }
    }
}

/**
 * The page's own ground under a few words that stand over something else, soft all round: what is underneath doesn't run
 * through them, and there is no edge to see. It goes on for about 18 dp around them, which a layer they fade in needs room for.
 */
@Composable
internal fun Modifier.softGround(): Modifier {
    val page = Theme[colors][groundColor].copy(alpha = 1f)
    return outerShadow(CircleShape, Shadow(radius = 12.dp, spread = 5.dp, color = page)).background(page, CircleShape)
}

/** How far in from the composer's pane the words over the writing line start: with the pane's own 4 dp, clear of its corners. */
internal val ComposerEdge = 12.dp

/** The moon of a line, its symbol where it has one instead, and the air after either. */
private val DOCK_MARK = 10.dp
private val LINE_GLYPH = 20.dp
private val MARK_GAP = 10.dp

/** How far the ground of a line takes to come up, which its words stay clear of. */
private val DOCK_FADE = 8.dp

/** How much of a row that scrolls sideways fades at its end. */
private val SIDE_FADE = 28.dp

/** As many lines as are read at a glance beside an action. */
private const val DOCK_LINES = 3

private val DISMISS_GLYPH = 18.dp
