package dev.hermeskotlin.ui.bots

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowDownUp
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Hand
import com.composables.icons.lucide.ListOrdered
import com.composables.icons.lucide.Lucide
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotsOrder5
import dev.hermeskotlin.core.bots.BotsOrder5Store
import dev.hermeskotlin.core.bots.botsInManualOrder
import dev.hermeskotlin.core.bots.frozenBotsOrder
import dev.hermeskotlin.core.bots.movedBot
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

internal fun botsOrder5Store(): BotsOrder5Store? =
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<BotsOrder5Store>() }.getOrNull()

/** The bots list's sort on the gateway [orderKey], and how to change it; By activity where there's no store (previews). */
internal class BotsOrder5Control(val order: BotsOrder5, val set: (BotsOrder5) -> Unit)

@Composable
internal fun rememberBotsOrder5(orderKey: String?): BotsOrder5Control {
    val store = remember { botsOrder5Store() }
    val scope = rememberCoroutineScope()
    if (store == null || orderKey == null) return remember { BotsOrder5Control(BotsOrder5()) {} }
    LaunchedEffect(store) { store.load() }
    val all by store.orders.collectAsState()
    val order = all[orderKey] ?: BotsOrder5()
    return remember(order, orderKey) { BotsOrder5Control(order) { next -> scope.launch { store.set(orderKey, next) } } }
}

/**
 * [shown] and [hidden] as the list draws them: by activity, or in the manual order, which is kept up to date as the
 * roster changes (a new bot joins at the end of its group, and stays where it is from then on).
 */
@Composable
internal fun botsOrder5Arranged(control: BotsOrder5Control, shown: List<Bot>, hidden: List<Bot>): Pair<List<Bot>, List<Bot>> {
    val order = control.order
    val arranged = remember(order, shown, hidden) {
        if (!order.manual) shown to hidden else botsInManualOrder(shown, order.order) to botsInManualOrder(hidden, order.order)
    }
    val names = remember(arranged) { (arranged.first + arranged.second).map { it.name } }
    LaunchedEffect(order.manual, names) {
        if (!order.manual) return@LaunchedEffect
        val frozen = frozenBotsOrder(names, order.order)
        if (frozen != order.order) control.set(order.copy(order = frozen))
    }
    return arranged
}

/** The Bots section's sort: By activity or Manual, and Reorder, which turns Manual on. */
@Composable
internal fun BotsOrder5Menu(control: BotsOrder5Control, shown: List<Bot>, hidden: List<Bot>, onReorder: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val manual = control.order.manual
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        items = {
            MenuChoice(stringResource(Res.string.projects5_bots_by_activity), Lucide.Clock, selected = !manual, onClick = {
                control.set(control.order.copy(manual = false))
            })
            MenuChoice(stringResource(Res.string.projects5_bots_manual), Lucide.Hand, selected = manual, onClick = {
                // Freezes the order the list shows now.
                control.set(BotsOrder5(manual = true, order = frozenBotsOrder((shown + hidden).map { it.name }, control.order.order)))
            })
            MenuAction(stringResource(Res.string.projects5_bots_reorder), Lucide.ListOrdered, onClick = onReorder)
        },
    ) {
        IconButton(Lucide.ArrowDownUp, contentDescription = stringResource(Res.string.projects5_bots_sort), onClick = { open = true }, tint = Theme[colors][textTertiary])
    }
}

/**
 * The bots list being put in order: each group (pinned, the rest, hidden) on its own, each bot with a handle to drag
 * it within its group and Move up / Move down for a screen reader or the cover screen. Done saves it as the manual
 * order; Cancel leaves the list as it was.
 */
@Composable
internal fun BotsOrder5Reorder(shown: List<Bot>, hidden: List<Bot>, onDone: (List<String>) -> Unit, onCancel: () -> Unit) {
    val (pinned, rest) = remember { shown.partition { it.meta.pinned } }
    val groups = remember {
        listOf(pinned, rest, hidden).map { group -> mutableStateListOf<String>().apply { addAll(group.map { it.name }) } }
    }
    val byName = remember(shown, hidden) { (shown + hidden).associateBy { it.name } }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp).semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.projects5_bots_reorder_hint),
                style = Theme[typography][caption],
                color = Theme[colors][textTertiary],
                modifier = Modifier.weight(1f),
            )
            Button(stringResource(Res.string.projects5_cancel), onClick = onCancel, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.projects5_done), onClick = { onDone(groups.flatMap { it.toList() }) }, size = ButtonSize.Small)
        }
        val titles = listOf(Res.string.projects5_bots_group_pinned, Res.string.projects5_bots_group_bots, Res.string.projects5_bots_group_hidden)
        groups.forEachIndexed { i, group ->
            if (group.isEmpty()) return@forEachIndexed
            Text(
                stringResource(titles[i]),
                style = Theme[typography][label],
                color = Theme[colors][textTertiary],
                modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 2.dp).semantics { heading() },
            )
            ReorderGroup(group) { name -> byName[name]?.label ?: name }
        }
    }
}

@Composable
private fun ReorderGroup(order: SnapshotStateList<String>, labelOf: (String) -> String) {
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableStateOf(0f) }
    var rowHeight by remember { mutableStateOf(1f) }
    order.toList().forEach { name ->
        // Keyed, so a row that swaps places keeps its drag going rather than starting over.
        key(name) {
            val lifted = dragging == name
            val shownName = labelOf(name)
            val at = order.indexOf(name)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = MinTouchTarget)
                    .onSizeChanged { rowHeight = it.height.toFloat().coerceAtLeast(1f) }
                    .zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer { translationY = if (lifted) offset else 0f }
                    .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                    .then(if (lifted) Modifier.background(Theme[colors][surface2]) else Modifier)
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(shownName, style = Theme[typography][body], color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                // A bot alone in its group has nowhere to go: no arrows or grip that do nothing.
                if (order.size < 2) return@Row
                IconButton(Lucide.ArrowUp, stringResource(Res.string.projects5_bots_move_up, shownName), onClick = {
                    order.replaceWith(movedBot(order, name, up = true))
                }, enabled = at > 0, iconSize = 16.dp)
                IconButton(Lucide.ArrowDown, stringResource(Res.string.projects5_bots_move_down, shownName), onClick = {
                    order.replaceWith(movedBot(order, name, up = false))
                }, enabled = at < order.lastIndex, iconSize = 16.dp)
                val dragLabel = stringResource(Res.string.projects5_bots_drag, shownName)
                Box(
                    Modifier
                        .size(MinTouchTarget)
                        .handCursor()
                        .pointerInput(name) {
                            detectDragGestures(
                                onDragStart = { dragging = name; offset = 0f },
                                onDragEnd = { dragging = null; offset = 0f },
                                onDragCancel = { dragging = null; offset = 0f },
                            ) { change, amount ->
                                change.consume()
                                offset += amount.y
                                val now = order.indexOf(name)
                                // Past half a row, it takes the neighbour's place and the offset starts from there.
                                if (offset > rowHeight / 2 && now < order.lastIndex) {
                                    order.add(now + 1, order.removeAt(now))
                                    offset -= rowHeight
                                } else if (offset < -rowHeight / 2 && now > 0) {
                                    order.add(now - 1, order.removeAt(now))
                                    offset += rowHeight
                                }
                            }
                        }
                        .semantics { contentDescription = dragLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    UnstyledIcon(Lucide.GripVertical, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

private fun SnapshotStateList<String>.replaceWith(names: List<String>) {
    if (names == toList()) return
    clear()
    addAll(names)
}
