package dev.hermeskotlin.ui.inbox

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.home.lunaNight
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** How large an asker's face is, and how far after it the words beside it start. */
internal val LunaAskFace = 40.dp
private val AskGap = 14.dp
private val KeyGap = 10.dp

/** How much of the eclipse's copper is in the pane of what needs the user first. */
private const val LEAD_WARMTH = 0.07f

/**
 * One thing that waits for the user, on a pane of its own: whose it is ([face]), the thing itself as the title, whole
 * however long, [where] it comes from, cut after [whereLines], and, when that is known, how long it has waited ([time]);
 * under them its answers. The [lead]ing one is a step brighter, with a little of the eclipse in it. With [onOpen] its head
 * is a key to the chat it is from, for a pane that has no key of that name.
 */
@Composable
internal fun LunaAskPane(
    title: String,
    where: String?,
    face: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    time: String? = null,
    lead: Boolean = false,
    onOpen: (() -> Unit)? = null,
    whereLines: Int = 2,
    content: @Composable ColumnScope.() -> Unit,
) {
    val rest = Theme[colors][surface]
    // By day the brightest pane there is is the plain one, white paper: only its warmth tells the first.
    val fill = if (lead) Theme[colors][eclipse].fade(LEAD_WARMTH).compositeOver(if (lunaNight()) Theme[colors][surface2] else rest) else rest
    val opens = if (onOpen != null) {
        Modifier.handCursor().clickable(onClickLabel = stringResource(Res.string.luna_inbox_open_chat), role = Role.Button, onClick = onOpen)
    } else Modifier
    Surface(modifier.fillMaxWidth(), color = fill, overMoon = true) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().then(opens).padding(start = LunaFeedInset, end = LunaFeedInset, top = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(AskGap),
            ) {
                face()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = Theme[typography][body].copy(lineHeight = 22.sp, fontWeight = FontWeight.SemiBold), color = Theme[colors][text])
                    if (!where.isNullOrBlank()) {
                        Text(where, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = whereLines, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!time.isNullOrBlank()) {
                    Text(time, style = Theme[typography][caption], color = Theme[colors][textTertiary], singleLine = true, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(start = LunaFeedInset, end = LunaFeedInset, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

/**
 * A pane's keys: on one line under the words beside its face where they fit there, else on one from the pane's own edge,
 * and over several lines where large text or a narrow phone leaves room for neither.
 */
@Composable
internal fun LunaAskKeys(modifier: Modifier = Modifier, keys: @Composable () -> Unit) {
    Layout(keys, modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = KeyGap.roundToPx()
        val most = constraints.maxWidth
        val placed = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val line = placed.sumOf { it.width } + gap * (placed.size - 1).coerceAtLeast(0)
        val indent = (LunaAskFace + AskGap).roundToPx()
        val from = if (indent + line <= most || line > most && indent + (placed.maxOfOrNull { it.width } ?: 0) <= most) indent else 0
        var x = from
        var y = 0
        var tallest = 0
        val spots = placed.map { key ->
            if (x > from && x + key.width > most) {
                x = from
                y += tallest + gap
                tallest = 0
            }
            IntOffset(x, y).also {
                x += key.width + gap
                tallest = maxOf(tallest, key.height)
            }
        }
        layout(most, y + tallest) { placed.forEachIndexed { i, key -> key.placeRelative(spots[i]) } }
    }
}

/** A quiet key of a pane, tall enough for a thumb: an answer among several, or the way to the chat it is from. */
@Composable
internal fun LunaAskKey(words: String, onClick: () -> Unit, enabled: Boolean = true, loading: Boolean = false, lit: Boolean = false) = Button(
    words, onClick = onClick, variant = if (lit) ButtonVariant.Primary else ButtonVariant.Secondary, size = ButtonSize.Small,
    enabled = enabled, loading = loading, modifier = Modifier.heightIn(min = DecisionButtonHeight),
)

/** Allow and Deny, as wide and as tall as each other, so that neither is the easier one to hit; Allow is [lit] on the pane that comes first. */
@Composable
internal fun LunaVerdictKeys(allow: String, deny: String, onAllow: () -> Unit, onDeny: () -> Unit, lit: Boolean, enabled: Boolean = true, allowing: Boolean = false, denying: Boolean = false) {
    Row(Modifier.width(IntrinsicSize.Max).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
        val half = Modifier.weight(1f).fillMaxHeight().heightIn(min = DecisionButtonHeight)
        Button(allow, onAllow, half, if (lit) ButtonVariant.Primary else ButtonVariant.Secondary, ButtonSize.Small, enabled = enabled, loading = allowing)
        Button(deny, onDeny, half, ButtonVariant.Secondary, ButtonSize.Small, enabled = enabled, loading = denying)
    }
}

/** The command an approval would run, in its well: [lines] of it at first, and the whole of it a tap away. */
@Composable
internal fun LunaCommandWell(command: String, lines: Int = COMMAND_LINES) {
    var open by rememberSaveable(command) { mutableStateOf(false) }
    var cut by remember(command) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(
            command,
            style = Theme[typography][code].copy(color = Theme[colors][text]),
            maxLines = if (open) Int.MAX_VALUE else lines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) cut = it.hasVisualOverflow },
            modifier = Modifier.lunaFeedWell(),
        )
        if (open || cut) {
            Button(
                stringResource(if (open) Res.string.chat_show_less else Res.string.chat_approval_full_command),
                onClick = { open = !open },
                variant = ButtonVariant.Ghost,
                size = ButtonSize.Small,
                leadingIcon = if (open) Glyphs.ChevronUp else Glyphs.ChevronDown,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            )
        }
    }
}

private const val COMMAND_LINES = 4

/**
 * [items] one under another. One that leaves the list, its answer given, folds away in its place rather than being gone
 * from one frame to the next; [content] hears that it is leaving, so that it takes no second answer on the way. Without
 * motion it just goes.
 */
@Composable
internal fun <T> LunaFolding(items: List<T>, id: (T) -> String, content: @Composable (item: T, leaving: Boolean) -> Unit) {
    if (!lunaMotionAllowed()) {
        for (item in items) key(id(item)) { content(item, false) }
        return
    }
    var held by remember { mutableStateOf(items) }
    val all = withLeaving(held, items, id)
    SideEffect { held = all }
    val here = items.map(id)
    for (item in all) key(id(item)) {
        val leaving = id(item) !in here
        val showing = remember { MutableTransitionState(true) }
        showing.targetState = !leaving
        AnimatedVisibility(showing, enter = EnterTransition.None, exit = fadeOut() + shrinkVertically()) { content(item, leaving) }
        if (leaving && showing.isIdle && !showing.currentState) {
            LaunchedEffect(Unit) { held = held.filterNot { id(it) == id(item) } }
        }
    }
}

/** [now], with those that have left it since [before] still where they stood, each after the one it followed. */
internal fun <T> withLeaving(before: List<T>, now: List<T>, id: (T) -> String): List<T> {
    val here = now.map(id).toSet()
    val all = now.toMutableList()
    before.forEachIndexed { i, item ->
        if (id(item) !in here) {
            // The one before it is in the list by then, whether it stays or is on its way out too.
            val after = if (i == 0) -1 else all.indexOfFirst { id(it) == id(before[i - 1]) }
            all.add(after + 1, item)
        }
    }
    return all
}
