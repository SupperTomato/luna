package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chatextras4.ForMeTask
import dev.hermeskotlin.core.chatextras4.ForMeTasks
import dev.hermeskotlin.core.chatextras4.forMeCandidates
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.danger as dangerColor
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.BareKeyAir
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.WordKey
import dev.hermeskotlin.ui.composer3.ComposerSheetKey
import dev.hermeskotlin.ui.composer3.ComposerSheetLastRow
import dev.hermeskotlin.ui.composer3.ComposerSheetList
import dev.hermeskotlin.ui.composer3.ComposerSheetNote
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The moon one ticks with: dark until the thing is done or picked, then full. */
@Composable
private fun TickMoon(full: Boolean) = PhaseMark(if (full) 1f else 0f, size = 20.dp)

/** How far above its first line a row's words start, so that the line stands level with the moon in a finger's target. */
@Composable
private fun aboveFirstLine(style: TextStyle): Dp {
    val target = MinTouchTarget
    return with(LocalDensity.current) { ((target - style.lineHeight.toDp()) / 2).coerceAtLeast(4.dp) }
}

/**
 * One task: the moon that ticks it, dark while it's to be done and full once it is, then its words and a [quiet] line under
 * them. The moon stands [edge] in from the row's start and the words start at [words]. A press on the row beside the moon
 * does [onPress], said as [pressDoes]. What [under] draws stands below the words, on their edge.
 */
@Composable
internal fun ForMeTaskRow(
    task: ForMeTask,
    edge: Dp,
    words: Dp,
    onToggle: () -> Unit,
    onPress: () -> Unit,
    pressDoes: String,
    modifier: Modifier = Modifier,
    quiet: String? = null,
    style: TextStyle = lunaRowWords,
    lines: Int = 3,
    under: (@Composable () -> Unit)? = null,
) {
    val tick = stringResource(if (task.open) Res.string.cx4_forme_tick else Res.string.cx4_forme_untick, task.text)
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val ink = Theme[colors][textColor]
    val press = remember { MutableInteractionSource() }
    val moonPress = remember { MutableInteractionSource() }
    val above = aboveFirstLine(style)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .clickable(press, rememberHoverIndication(ink, shape), onClickLabel = pressDoes, role = Role.Button, onClick = onPress),
    ) {
        Box(Modifier.width(words)) {
            Box(
                Modifier
                    .size(MinTouchTarget)
                    .clip(shape)
                    .background(pressFill(moonPress))
                    .toggleable(!task.open, moonPress, rememberHoverIndication(ink, shape), role = Role.Checkbox, onValueChange = { onToggle() })
                    .semantics { contentDescription = tick }
                    .padding(start = edge),
                contentAlignment = Alignment.CenterStart,
            ) { TickMoon(!task.open) }
        }
        Column(Modifier.weight(1f).padding(top = above, bottom = above, end = edge)) {
            Text(
                task.text,
                style = style,
                color = if (task.open) ink else Theme[colors][textTertiary],
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
            )
            if (quiet != null) Text(quiet, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            under?.invoke()
        }
    }
}

/** A chat's For me list: what's open, a line to add to it, and what's done. */
@Composable
internal fun ForMeSheet(visible: Boolean, store: ForMeTasks?, chatKey: String?, onDismiss: () -> Unit) {
    BottomSheet(visible = visible && store != null && chatKey != null, onDismiss = onDismiss) {
        if (store == null || chatKey == null) return@BottomSheet
        val scope = rememberCoroutineScope()
        LaunchedEffect(store) { store.load() }
        val all by store.tasks.collectAsStateWithLifecycle()
        ForMeListView(
            tasks = all[chatKey].orEmpty(),
            onAdd = { line -> scope.launch { store.add(chatKey, line) } },
            onToggle = { id -> scope.launch { store.toggle(chatKey, id) } },
            onRemove = { id -> scope.launch { store.remove(chatKey, id) } },
            onClearDone = { scope.launch { store.clearDone(chatKey) } },
        )
    }
}

/**
 * The list itself, pure, for the sheet and for snapshots. The line that adds to it stays at the sheet's foot while the
 * tasks scroll. A press on a task opens it in place: all its words, and Remove under them.
 */
@Composable
internal fun ColumnScope.ForMeListView(
    tasks: List<ForMeTask>,
    onAdd: (String) -> Unit,
    onToggle: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearDone: () -> Unit,
    field: TextFieldState = remember { TextFieldState() },
) {
    val (open, done) = remember(tasks) { tasks.partition { it.open } }
    var unfolded by remember { mutableStateOf<String?>(null) }
    val add = {
        val line = field.text.toString()
        if (line.isNotBlank()) {
            onAdd(line)
            field.clearText()
        }
    }
    val row: @Composable (ForMeTask) -> Unit = { task ->
        key(task.id) {
            val whole = unfolded == task.id
            val state = stringResource(if (whole) Res.string.chat_expanded else Res.string.chat_collapsed)
            ForMeTaskRow(
                task,
                edge = LunaSheetRowEdge,
                words = LunaSheetRowEdge + LunaMarkColumn + LunaMarkGap,
                onToggle = { onToggle(task.id) },
                onPress = { unfolded = if (whole) null else task.id },
                pressDoes = stringResource(if (whole) Res.string.chat_collapse else Res.string.chat_expand),
                modifier = Modifier.padding(horizontal = LunaSheetCardEdge).semantics { stateDescription = state },
                quiet = if (task.by == ForMeTask.BY_AGENT) stringResource(Res.string.cx4_forme_by_agent) else null,
                lines = if (whole) Int.MAX_VALUE else 3,
            ) {
                if (whole) WordKey(stringResource(Res.string.cx4_forme_remove), { onRemove(task.id) }, Modifier.offset(x = -BareKeyAir), tint = Theme[colors][dangerColor])
            }
        }
    }
    ComposerSheetList(
        top = { SheetHeader(stringResource(Res.string.cx4_forme_title), stringResource(Res.string.cx4_forme_subtitle)) },
        foot = {
            TextField(
                field,
                Modifier.fillMaxWidth(),
                placeholder = stringResource(Res.string.cx4_forme_add_hint),
                onKeyboardAction = { add() },
                trailing = { WordKey(stringResource(Res.string.cx4_forme_add), add, enabled = field.text.isNotBlank()) },
            )
        },
    ) {
        if (open.isEmpty()) ComposerSheetNote(stringResource(Res.string.cx4_forme_empty))
        open.forEach { row(it) }
        if (done.isNotEmpty()) {
            LunaSheetLabel(stringResource(Res.string.moon_composer_forme_done), count = done.size)
            done.forEach { row(it) }
            ComposerSheetLastRow(stringResource(Res.string.cx4_forme_clear_done), onClearDone)
        }
    }
}

/** Add to For me from a reply: its lines that could be tasks, each to pick with a moon, and one key that files the picked. */
@Composable
fun ChatExtras4Sheets(chat: ChatExtras4Chat) {
    // A command tapped in a reply, and /restart's reconnect (CommandViews.kt).
    ChatExtras4CommandEffects(chat)
    CommandAskDialog(chat)
    ForMeSheet(chat.forMeOpen, chat.forMe, chat.forMeKey, onDismiss = { chat.forMeOpen = false })
    // A task card's board, and what a For me notification asked for (chatfinish5).
    dev.hermeskotlin.ui.chatfinish5.ChatFinish5ChatHost(chat)
    val from = chat.addingFrom
    // Kept while the sheet slides away, so it doesn't empty as it goes.
    var shown by remember { mutableStateOf(from) }
    if (from != null) shown = from
    BottomSheet(visible = from != null, onDismiss = { chat.addingFrom = null }) {
        val reply = shown ?: return@BottomSheet
        val candidates = remember(reply.key, reply.text) { runCatching { forMeCandidates(reply.text) }.getOrDefault(emptyList()) }
        var picked by remember(reply.key) { mutableStateOf(candidates.take(1).toSet()) }
        AddForMeView(
            candidates, picked,
            onToggle = { line -> picked = if (line in picked) picked - line else picked + line },
            onAdd = {
                val key = chat.forMeKey
                val store = chat.forMe
                val lines = candidates.filter { it in picked }
                chat.addingFrom = null
                if (key != null && store != null) chat.scope.launch { lines.forEach { store.add(key, it) } }
            },
        )
    }
}

@Composable
internal fun ColumnScope.AddForMeView(candidates: List<String>, picked: Set<String>, onToggle: (String) -> Unit, onAdd: () -> Unit) {
    ComposerSheetList(
        top = { SheetHeader(stringResource(Res.string.cx4_forme_add_from_reply), stringResource(Res.string.cx4_forme_pick_lines)) },
        foot = {
            ComposerSheetKey(
                if (picked.isEmpty()) stringResource(Res.string.cx4_forme_add) else pluralStringResource(Res.plurals.cx4_forme_add_steps, picked.size, picked.size),
                onAdd,
                enabled = picked.isNotEmpty(),
            )
        },
    ) {
        candidates.forEach { line -> CandidateRow(line, line in picked) { onToggle(line) } }
    }
}

/** A line of the reply that may be a task: the whole row picks it, its moon full when it is. */
@Composable
private fun CandidateRow(line: String, picked: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    val style = Theme[typography][body]
    val above = aboveFirstLine(style)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = LunaSheetCardEdge)
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .toggleable(picked, press, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = LunaSheetRowEdge),
    ) {
        Box(Modifier.size(LunaMarkColumn + LunaMarkGap, MinTouchTarget), contentAlignment = Alignment.CenterStart) { TickMoon(picked) }
        Text(line, style = style, color = Theme[colors][textColor], modifier = Modifier.weight(1f).padding(vertical = above))
    }
}
