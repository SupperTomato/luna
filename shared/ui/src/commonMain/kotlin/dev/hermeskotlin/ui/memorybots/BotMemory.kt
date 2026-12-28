package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.agents4.ForgetTopic
import dev.hermeskotlin.core.agents4.ForgetTopicBot
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.journey.JourneyGraph
import dev.hermeskotlin.core.journey.JourneyNode
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesFittedRow
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.journey.JourneyController
import dev.hermeskotlin.ui.journey.JourneyNodeEditing
import dev.hermeskotlin.ui.journey.JourneyNodeEditor
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaRowInset
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * What a bot remembers, on its own page: the sentences of its memory under the names of the days they are from, each to be
 * read whole, corrected or forgotten in a sheet of its own. They are read when the page opens and after a change, never in
 * between. Nothing without the app's objects (previews, tests).
 */
@Composable
internal fun BotMemorySection(bot: Bot) {
    val koin = remember { KoinPlatform.getKoinOrNull() } ?: return
    val api = remember { koin.getOrNull<JourneyApi>() } ?: return
    val bodies = remember { koin.getOrNull<ForgetTopic>() } ?: return
    val connection = remember { koin.getOrNull<GatewayConnection>() } ?: return
    // The gateway of the last connection, so that a moment without one doesn't take the end of the page away.
    val gateways = remember { connection.state.filterIsInstance<ConnectionState.Connected>().map { it.gateway } }
    val gateway by gateways.collectAsState((connection.state.value as? ConnectionState.Connected)?.gateway)
    gateway?.let { BotMemories(bot, it, api, bodies) }
}

@Composable
private fun BotMemories(bot: Bot, gateway: GatewayUrl, api: JourneyApi, bodies: ForgetTopic) {
    // The gateway's own profile is asked for by no name.
    val profile = if (bot.isDefault) null else bot.name
    val scope = rememberCoroutineScope()
    val journey = remember(gateway, bot.name) { JourneyController(api, scope) }
    val state by journey.state.collectAsState()
    var days by remember(journey) { mutableStateOf<List<MemoryDay>?>(null) }
    // The answer the days are from: once another is asked for they may have moved, and none of them can be opened.
    var source by remember(journey) { mutableStateOf<JourneyGraph?>(null) }
    var all by remember(journey) { mutableStateOf(false) }
    var opened by remember(journey) { mutableStateOf<OpenMemory?>(null) }
    var showing by remember(journey) { mutableStateOf(false) }
    val load = { journey.load(gateway, profile) { true } }
    DisposableEffect(journey) {
        load()
        onDispose { journey.close() }
    }
    LaunchedEffect(state.graph) {
        val graph = state.graph ?: return@LaunchedEffect
        // The journey has only each one's title; the whole of it comes with the same nodes elsewhere.
        val whole = if (graph.memories == 0) null else bodies.entries(gateway, ForgetTopicBot(profile, bot.label)) as? ApiResult.Success
        days = rememberedDays(graph.nodes, whole?.value.orEmpty().associate { it.id to it.body })
        source = graph
    }
    LunaGroup(stringResource(Res.string.moon_people_remembers), flat = true) {
        val known = days
        when {
            state.error != null -> Unanswered(stringResource(Res.string.moon_people_remembers_failed), LunaRowInset, load)
            known == null -> MemoriesOnTheirWay()
            known.isEmpty() -> Text(
                stringResource(Res.string.moon_people_remembers_none),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                modifier = Modifier.padding(horizontal = LunaRowInset, vertical = 8.dp),
            )
            else -> {
                val count = remember(known) { known.sumOf { it.memories.size } }
                val shown = remember(known, all) { if (all) known else known.upTo(FIRST_MEMORIES) }
                val ready = source != null && source === state.graph
                shown.forEachIndexed { i, day ->
                    DayName(day.name ?: stringResource(Res.string.journey_undated), first = i == 0)
                    day.memories.forEach { memory ->
                        MemoryRow(memory.words, ready) {
                            opened = OpenMemory(memory)
                            showing = true
                        }
                    }
                }
                if (count > FIRST_MEMORIES) {
                    MoreRow(if (all) stringResource(Res.string.moon_people_remembers_fewer) else stringResource(Res.string.moon_people_remembers_all, count.toString())) { all = !all }
                }
            }
        }
    }
    opened?.let { MemorySheet(it, showing, journey, onClose = { showing = false }) }
}

/** How many memories a bot's page shows before it is asked for the rest. */
private const val FIRST_MEMORIES = 6

/** A day's name over what is remembered from it: a step smaller and quieter than the name of the part it is in. */
@Composable
private fun DayName(name: String, first: Boolean) {
    Text(
        name,
        style = Theme[typography][section].copy(fontSize = 17.sp, lineHeight = 22.sp),
        color = Theme[colors][textTertiary],
        modifier = Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = if (first) 4.dp else 14.dp, bottom = 2.dp).semantics { heading() },
    )
}

/** One thing it remembers, as a sentence on the page. */
@Composable
private fun MemoryRow(words: String, enabled: Boolean, onOpen: () -> Unit) {
    Text(
        words,
        style = Theme[typography][body],
        color = Theme[colors][if (enabled) text else textTertiary],
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor(enabled)
            .clickable(enabled = enabled, role = Role.Button, onClick = onOpen)
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = LunaRowInset, vertical = 12.dp),
    )
}

/** Shows the rest, or only the first again, in the words of a key on the page's margin. */
@Composable
private fun MoreRow(words: String, onClick: () -> Unit) {
    Text(
        words,
        style = Theme[typography][label],
        color = Theme[colors][textSecondary],
        modifier = Modifier
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaRowInset, vertical = 15.dp),
    )
}

/** The gateway didn't answer: what that means here, and another try. */
@Composable
internal fun Unanswered(words: String, inset: Dp, onRetry: () -> Unit) {
    LunaHermesFittedRow(
        Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 8.dp),
        controls = { Button(stringResource(Res.string.app_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, size = ButtonSize.Small) },
    ) {
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
}

/** Sentences on their way. */
@Composable
private fun MemoriesOnTheirWay() {
    val loading = stringResource(Res.string.app_loading)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 12.dp).semantics(mergeDescendants = true) { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        for (width in listOf(0.86f, 0.62f, 0.74f)) Skeleton(Modifier.fillMaxWidth(width).height(12.dp), CircleShape)
    }
}

/** A memory whose sheet is open, with what is being done to it; each opening starts afresh. */
private class OpenMemory(val memory: Memory) {
    val editing = JourneyNodeEditing(memory.node)
}

/**
 * One memory in a sheet: the whole of it, where it came from, and under that the two things to do about it. What a
 * correction changes is reviewed before it is saved, forgetting asks first (journey/JourneyEditing.kt), and a correction
 * that was begun isn't dropped without asking. After either the memories are read again.
 */
@Composable
private fun MemorySheet(opened: OpenMemory, visible: Boolean, journey: JourneyController, onClose: () -> Unit) {
    val editing = opened.editing
    val node = editing.node
    var readings by remember(opened) { mutableIntStateOf(0) }
    LaunchedEffect(opened, readings) {
        editing.detail = null
        editing.detail = Result.success(journey.detail(node))
    }
    // A phone says that a sheet was dismissed once it has slid away: it stays away while the question is asked, and
    // Keep editing brings it back with every word.
    var hidden by remember(opened) { mutableStateOf(false) }
    val discard = editing.discard
    if (discard != null) {
        val keep = { editing.discard = null; hidden = false }
        Dialog(
            visible = true,
            onDismissRequest = keep,
            title = stringResource(Res.string.af2_edit_discard_title),
            message = stringResource(Res.string.af2_edit_discard_detail, node.title.take(48)),
            actions = {
                Button(stringResource(Res.string.af2_edit_keep_editing), onClick = keep, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                Button(stringResource(Res.string.af2_edit_discard), onClick = {
                    if (editing.discard != null) {
                        editing.discard = null
                        discard()
                    }
                }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
            },
        )
    }
    BottomSheet(
        visible = visible && !hidden,
        onDismiss = {
            if (editing.dirty) {
                hidden = true
                editing.leave(onClose)
            } else {
                onClose()
            }
        },
        onEscape = if (!editing.editing) null else ({
            editing.leave {
                editing.editing = false
                editing.error = null
            }
        }),
    ) {
        val content = editing.detail?.getOrNull()?.content?.takeIf { it.isNotBlank() }
        val checked = editing.checked(journey)
        LunaSheetTitle(
            stringResource(if (node.memoryFile == "USER.md") Res.string.moon_people_memory_about_you else Res.string.moon_people_memory_kept),
            node.timestamp?.let { messageTime(it.toDouble(), uses24HourClock()) }?.ifEmpty { null },
            // Its earlier versions, as far as this device replaced them.
            trailing = { if (content != null && checked != null) JourneyNodeHistory(node, editing, content, journey) },
        )
        if (!editing.editing) SheetReading { SelectionContainer { MarkdownText(opened.memory.body) } }
        JourneyNodeEditor(node, editing, journey, onChanged = { onClose() })
        if (editing.editing) return@BottomSheet
        if (editing.detail != null && content == null) Unanswered(stringResource(Res.string.moon_people_memory_unanswered), LunaSheetEdge) { readings++ }
        if (content == null) return@BottomSheet
        JourneyMemoryMarks(node, content, journey)
        if (checked != null) {
            LunaSheetCard(Modifier.padding(top = 10.dp)) {
                LunaSheetRow(stringResource(Res.string.moon_people_correct), icon = Glyphs.Pencil, onClick = { if (!editing.busy) editing.start(content) })
                LunaSheetRow(
                    stringResource(Res.string.ag4_forget_confirm),
                    icon = Glyphs.Trash2,
                    danger = true,
                    onClick = { if (!editing.busy && editing.removal == null) editing.removal = JourneyNodeEditing.Removal(checked) },
                )
            }
        }
    }
}

/** One thing a bot remembers: the [node] it is in the bot's journey, its whole text, and the same as one sentence for a list. */
internal data class Memory(val node: JourneyNode, val body: String, val words: String)

/** What a bot remembers from one day; [name] is null for what has no date. */
internal data class MemoryDay(val name: String?, val memories: List<Memory>)

/**
 * The memories among [nodes] by the day they are from, the newest first and those without a date last. [bodies] has the
 * whole of each by its id; one that isn't in it goes by its title.
 */
internal fun rememberedDays(nodes: List<JourneyNode>, bodies: Map<String, String>, dayOf: (Long) -> String = { dayHeading(it) }): List<MemoryDay> =
    nodes.filter { it.isMemory }
        // The agent writes at the end of its file: of what has the same time, the later is the younger.
        .asReversed()
        .sortedByDescending { it.timestamp ?: Long.MIN_VALUE }
        .groupBy { node -> node.timestamp?.let(dayOf) }
        .map { (day, kept) ->
            MemoryDay(
                day,
                kept.map { node ->
                    val body = bodies[node.id].orEmpty().replace(COMMENT, " ").trim().ifEmpty { node.title }
                    Memory(node, body, memoryWords(body).ifEmpty { node.title })
                },
            )
        }

/** The first [count] memories of these days, under the names of the days they fall on. */
internal fun List<MemoryDay>.upTo(count: Int): List<MemoryDay> {
    var left = count
    return mapNotNull { day ->
        val kept = day.memories.take(left)
        left -= kept.size
        if (kept.isEmpty()) null else day.copy(memories = kept)
    }
}

/** [body] as one running sentence: without line breaks, a list's marks at its start, or Markdown's round its words. */
internal fun memoryWords(body: String): String =
    body.trim().replace(LIST_MARK, "").replace("**", "").replace("`", "").replace(BLANKS, " ").trim()

/** The bookkeeping an agent keeps beside a memory (`<!-- observed: … -->`), on however many lines. */
private val COMMENT = Regex("""<!--[\s\S]*?(-->|$)""")

private val LIST_MARK = Regex("""^([-*•]|#+)\s+""")

private val BLANKS = Regex("""\s+""")
