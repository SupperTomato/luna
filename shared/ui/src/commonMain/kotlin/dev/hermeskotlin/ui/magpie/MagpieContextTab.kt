package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.CONTEXT_OTHER
import dev.hermeskotlin.core.magpie.ContextAgent
import dev.hermeskotlin.core.magpie.ContextGrade
import dev.hermeskotlin.core.magpie.ContextReply
import dev.hermeskotlin.core.magpie.ContextSession
import dev.hermeskotlin.core.magpie.ContextSort
import dev.hermeskotlin.core.magpie.ContextTag
import dev.hermeskotlin.core.magpie.ContextWho
import dev.hermeskotlin.core.magpie.contextGrade
import dev.hermeskotlin.core.magpie.contextMine
import dev.hermeskotlin.core.magpie.contextParts
import dev.hermeskotlin.core.magpie.contextSessions
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.ArrowDownUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.AdminFold
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The Context tab: how big prompts get, how fast they grow and how full the model's window gets. It leads with the fullest of
// Hermes's chats and how its prompt grew, shows what a prompt holds as the page of text it is, then lists the sessions and the
// agents Magpie scores. A session and an agent open as sheets.

private val CONTEXT_DAYS = listOf(1, 7, 30)

/** The share of a model's window from which agents start to compact: a warning, and the tick on every line of one. */
private const val COMPACTS_FROM = 0.75

/** How many sessions the list starts with. */
private const val SESSIONS_FIRST = 8

/** The Context tab: how big prompts get, how fast sessions grow, how full the window gets, per agent and session. */
@Composable
internal fun MagpieContextTab() {
    var days by rememberSaveable { mutableIntStateOf(7) }
    val load = trafficKeep(rememberMagpie("context", mapOf("days" to "$days")) { it.decodeMagpie<ContextReply>() })
    MagpieLoaded(load, Modifier.fillMaxSize()) { reply ->
        MagpieContextView(reply, days = days, onDays = { days = it }, notes = load.notes, fetchedAt = load.fetchedAt)
    }
}

/** The Context tab drawn from its reply. */
@Composable
internal fun MagpieContextView(
    reply: ContextReply,
    days: Int = reply.days,
    onDays: (Int) -> Unit = {},
    notes: List<String> = emptyList(),
    fetchedAt: String? = null,
) {
    var session by remember { mutableStateOf<ContextSession?>(null) }
    var agent by remember { mutableStateOf<ContextAgent?>(null) }
    val mine = remember(reply) { reply.mine }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 792.dp
        MagpieTabScroll {
            MagpieChoices(CONTEXT_DAYS, days, onDays, {
                if (it == 1) stringResource(Res.string.magpie_context_today) else stringResource(Res.string.magpie_context_days, it)
            })
            MagpieNotes(notes)
            when {
                reply.agents.isEmpty() -> {
                    MagpieState(
                        stringResource(Res.string.magpie_context_none),
                        line = stringResource(Res.string.magpie_context_none_detail),
                        tone = MagpieTone.Neutral,
                    )
                    ContextWhy()
                }
                wide -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
                    Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                        ContextLead(reply, mine)
                        ContextHolds(reply, mine) { agent = it }
                        ContextSessions(reply, mine) { session = it }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                        ContextAgents(reply, mine) { agent = it }
                        ContextWhy()
                    }
                }
                else -> {
                    ContextLead(reply, mine)
                    ContextHolds(reply, mine) { agent = it }
                    ContextSessions(reply, mine) { session = it }
                    ContextAgents(reply, mine) { agent = it }
                    ContextWhy()
                }
            }
            MagpieUpdated(fetchedAt)
        }
    }
    val openSession = session
    ContextSheet(openSession != null, { session = null }) { if (openSession != null) MagpieContextSession(openSession) }
    val openAgent = agent
    ContextSheet(openAgent != null, { agent = null }) { if (openAgent != null) MagpieContextAgent(openAgent, hermes = reply.isHermes(openAgent, mine)) }
}

@Composable
private fun ContextSheet(visible: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar().padding(bottom = 16.dp)) { content() }
    }
}

// ── names, tones and colours ────────────────────────────────────────────────────────────────

/** Whether [a] is the agent Magpie files Hermes's requests under, which only its own chats in the range ([mine]) can tell. */
private fun ContextReply.isHermes(a: ContextAgent, mine: List<ContextSession>): Boolean = mine.isNotEmpty() && a.agent == hermes.agent

@Composable
private fun contextAgentName(id: String): String = when (id) {
    "scripts" -> stringResource(Res.string.magpie_context_agent_scripts)
    "claude" -> "Claude Code"
    "codex" -> "Codex"
    "pi" -> "Pi"
    "opencode" -> "OpenCode"
    "gemini" -> "Gemini CLI"
    "" -> stringResource(Res.string.magpie_context_agent_unnamed)
    else -> id
}

private val PART_NAMES: Map<String, StringResource> = mapOf(
    "system" to Res.string.magpie_context_part_system,
    "tools" to Res.string.magpie_context_part_tools,
    "skills" to Res.string.magpie_context_part_skills,
    "memory" to Res.string.magpie_context_part_memory,
    "files" to Res.string.magpie_context_part_files,
    "results" to Res.string.magpie_context_part_results,
    "chat" to Res.string.magpie_context_part_chat,
    "upstream" to Res.string.magpie_context_part_upstream,
    CONTEXT_OTHER to Res.string.magpie_context_part_other,
)

private val PART_COLORS: Map<String, Int> = mapOf(
    "system" to 0, "tools" to 4, "skills" to 6, "memory" to 7, "files" to 2, "results" to 3, "chat" to 5,
)

@Composable
private fun contextPartColor(kind: String): Color = PART_COLORS[kind]?.let { magpieSeriesColor(it) } ?: trafficOtherColor()

/** How full a window got, as a tone: the page's own light until agents start to compact there, a problem from nine tenths. */
private fun contextFillTone(fill: Double?): MagpieTone = if (fill == null) MagpieTone.Good else magpieUsedTone(fill, warn = COMPACTS_FROM)

/** A good score says nothing about how full a session got, so it is no more than the page's own light. */
private fun contextGradeTone(grade: ContextGrade): MagpieTone = when (grade) {
    ContextGrade.Excellent, ContextGrade.Good -> MagpieTone.Good
    ContextGrade.Fair -> MagpieTone.Warn
    ContextGrade.NeedsCare -> MagpieTone.Bad
}

@Composable
private fun contextGradeName(grade: ContextGrade): String = stringResource(
    when (grade) {
        ContextGrade.Excellent -> Res.string.magpie_context_grade_excellent
        ContextGrade.Good -> Res.string.magpie_context_grade_good
        ContextGrade.Fair -> Res.string.magpie_context_grade_fair
        ContextGrade.NeedsCare -> Res.string.magpie_context_grade_care
    },
)

private fun contextTokens(value: Double): String = magpieCount(value.toLong())

/** The Hermes chat a session belongs to, or whose session it is. */
@Composable
private fun contextTitle(s: ContextSession): String =
    s.hermes?.title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.magpie_context_session_of, contextAgentName(s.agent))

/** Which model a session ran on, how many requests it took, how often it was compacted and when it last ran. */
@Composable
private fun contextFacts(s: ContextSession): String = listOfNotNull(
    s.modelLabel.takeIf { it.isNotBlank() },
    chatsRequests(s.requests),
    if (s.compacts > 0) pluralStringResource(Res.plurals.magpie_context_n_compactions, s.compacts, s.compacts) else null,
    s.last.takeIf { it.isNotBlank() }?.let { magpieAgo(it) },
).joinToString(", ")

/** Whether an agent is Hermes's, and how much was read of it. */
@Composable
private fun contextFacts(a: ContextAgent, hermes: Boolean): String = listOfNotNull(
    if (hermes) stringResource(Res.string.magpie_context_who_hermes) else null,
    pluralStringResource(Res.plurals.magpie_agents_sessions, a.sessions, a.sessions),
    chatsRequests(a.requests),
).joinToString(", ")

// ── the fullest, and how it got there ───────────────────────────────────────────────────────

/** The session to lead with: the one that filled its model's window the most, or the biggest where no window is known. */
internal fun contextFullest(sessions: List<ContextSession>): ContextSession? =
    sessions.filter { it.fill != null }.maxByOrNull { it.fill ?: 0.0 } ?: sessions.maxByOrNull { it.peak }

/**
 * How full a window got at most, in Hermes's chats ([mine]) or, when the range has none of them, in any session, as the tab's
 * one large figure; how that prompt grew as its one chart; and what Hermes's sessions come to.
 */
@Composable
private fun ContextLead(reply: ContextReply, mine: List<ContextSession>) {
    val top = remember(reply, mine) { contextFullest(mine.ifEmpty { reply.sessions }) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (mine.isEmpty()) MagpieNotice(stringResource(Res.string.magpie_context_no_hermes, reply.totalSessions), MagpieTone.Neutral)
        if (top != null) {
            val fill = top.fill
            val words = if (mine.isEmpty()) Res.string.moon_magpiea_context_fullest_any else Res.string.moon_magpiea_context_fullest_mine
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LunaHermesStat(
                    if (fill != null) magpiePercent(fill) else contextTokens(top.peak),
                    if (fill != null) stringResource(words, contextTokens(top.window)) else contextUnknown(),
                    big = true,
                )
                MagpieQuiet(
                    listOfNotNull(
                        contextTitle(top),
                        if (fill != null) stringResource(Res.string.magpie_traffic_n_tokens, contextTokens(top.peak)) else null,
                        top.last.takeIf { it.isNotBlank() }?.let { magpieAgo(it) },
                    ).joinToString(", "),
                )
            }
            ContextCurve(top)
        }
        if (mine.isNotEmpty()) {
            val sum = remember(mine) { contextMine(mine) }
            ContextFigures(
                listOf(
                    Triple(stringResource(Res.string.magpie_context_chats_seen), reply.hermes.chats.toString(), pluralStringResource(Res.plurals.magpie_context_n_sessions, mine.size, mine.size)),
                    Triple(stringResource(Res.string.magpie_context_per_request), "+" + contextTokens(sum.growth), stringResource(Res.string.magpie_context_median_growth)),
                    Triple(
                        stringResource(Res.string.magpie_context_compactions),
                        sum.compacts.toString(),
                        stringResource(if (sum.compacts > 0) Res.string.magpie_context_compacted else Res.string.magpie_context_none_needed),
                    ),
                    Triple(stringResource(Res.string.magpie_context_from_cache), magpiePercent(sum.cache), stringResource(Res.string.magpie_context_of_the_prompt)),
                ),
            )
        }
    }
}

/** What stands under a prompt's size where nobody knows the window it went into. */
@Composable
private fun contextUnknown(): String = stringResource(Res.string.magpie_context_biggest) + ", " + stringResource(Res.string.magpie_context_window_unknown)

/** A few figures beside each other, each a name, a value and what it is of. */
@Composable
private fun ContextFigures(figures: List<Triple<String, String, String>>) {
    TrafficGrid(figures, minWidth = 128.dp, maxPerRow = 4, spacing = 16.dp, rowSpacing = 14.dp) { (name, value, detail), modifier ->
        MagpieFigure(name, value, modifier, detail = detail)
    }
}

/**
 * A session's prompt growing request by request, against the model's window where that is known: a dashed line stands where
 * agents start to compact, which is where the curve falls back.
 */
@Composable
private fun ContextCurve(s: ContextSession) {
    val sizes = remember(s) { s.curve }
    if (sizes.size < 2) return
    val window = s.window
    val biggest = sizes.max()
    val most = maxOf(biggest, window)
    val spoken = stringResource(
        Res.string.moon_magpiea_context_curve,
        contextTokens(sizes.first()),
        contextTokens(sizes.last()),
        contextTokens(maxOf(biggest, s.peak)),
    )
    val level = Theme[colors][textMuted]
    val small = Theme[typography][caption].magpieFigures().copy(color = Theme[colors][textTertiary])
    val measurer = rememberTextMeasurer()
    val limit = remember(small, measurer) { measurer.measure(magpiePercent(COMPACTS_FROM), small) }
    MagpiePlot(Modifier.clearAndSetSemantics { contentDescription = spoken }, spacing = 5.dp) {
        Box {
            MagpieSparkline(sizes, color = contextFillTone(s.fill).color(), height = 112.dp, fill = true, range = 0.0..most)
            if (window > 0) {
                Canvas(Modifier.matchParentSize()) {
                    val y = size.height * (1 - COMPACTS_FROM * window / most).toFloat()
                    drawLine(level, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = magpieDashes(4.dp, 3.dp))
                    drawText(limit, topLeft = Offset(0f, y - limit.size.height))
                }
            }
        }
        MagpieAxis(listOf(stringResource(Res.string.moon_magpiea_context_first_request), stringResource(Res.string.magpie_context_last_request)))
    }
}

// ── what a prompt holds ─────────────────────────────────────────────────────────────────────

/** The lines a prompt is drawn on, and how far the last of them goes, short as a paragraph's is. */
private const val PAGE_LINES = 5
private const val PAGE_LAST = 0.62
private val LINE_TALL = 3.dp
private val LINE_STEP = 9.dp

/** A stretch of a page's [line], [from] and [to] across it (0..1), that the [part]th of the things on it takes. */
internal data class ContextStretch(val part: Int, val line: Int, val from: Double, val to: Double)

/** [shares] of a whole laid out as words are, one after the other over [lines] lines, the last of them [last] of a line long. */
internal fun contextStretches(shares: List<Double>, lines: Int, last: Double): List<ContextStretch> {
    val whole = shares.sumOf { it.coerceAtLeast(0.0) }
    if (whole <= 0) return emptyList()
    val length = lines - 1 + last
    val out = mutableListOf<ContextStretch>()
    var at = 0.0
    shares.forEachIndexed { part, share ->
        val end = at + share.coerceAtLeast(0.0) / whole * length
        for (line in at.toInt() until lines) {
            val from = maxOf(at, line.toDouble()) - line
            val to = minOf(end, line + 1.0) - line
            // What rounding leaves over at a line's end is no stretch of the next.
            if (to - from > 1e-6) out += ContextStretch(part, line, from, to)
        }
        at = end
    }
    return out
}

/**
 * What a prompt holds, by kind and size ([held]): the prompt as the page of text it is, its lines in the colours of what
 * takes them, and under it the kinds in words, marked in the same colours. Five lines rather than one bar leave even a
 * fiftieth of a prompt long enough to see. [counted] tells the tokens too, where [held] has them and not only shares.
 */
@Composable
private fun ContextHeld(held: List<Pair<String, Double>>, counted: Boolean) {
    val parts = remember(held) { contextParts(held) }
    if (parts.isEmpty()) return
    val inks = parts.map { (kind) -> contextPartColor(kind) }
    val stretches = remember(parts) { contextStretches(parts.map { it.third }, PAGE_LINES, PAGE_LAST) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.widthIn(max = 520.dp).fillMaxWidth().height(LINE_TALL + LINE_STEP * (PAGE_LINES - 1))) {
            val tall = LINE_TALL.toPx()
            val step = LINE_STEP.toPx()
            val gap = 2.dp.toPx()
            magpieFromStart {
                stretches.forEach { at ->
                    val wide = size.width * (at.to - at.from).toFloat() - if (at.to < 1.0) gap else 0f
                    drawRoundRect(
                        inks[at.part],
                        topLeft = Offset(size.width * at.from.toFloat(), step * at.line),
                        size = Size(wide.coerceAtLeast(1f), tall),
                        cornerRadius = CornerRadius(tall / 2),
                    )
                }
            }
        }
        MagpieMarked(
            buildList<MagpieWords> {
                parts.forEachIndexed { i, (kind, tokens, share) ->
                    val name = PART_NAMES[kind]?.let { stringResource(it) } ?: kind
                    val much = if (counted) contextTokens(tokens) + " (" + magpiePercent(share) + ")" else magpiePercent(share)
                    if (i > 0) add(MagpieWords(", "))
                    add(MagpieWords("$name $much", inks[i]))
                }
            },
        )
    }
}

/** What the prompts hold of the agent Hermes's requests are filed under, with its score as a way to the rest of it. */
@Composable
private fun ContextHolds(reply: ContextReply, mine: List<ContextSession>, onAgent: (ContextAgent) -> Unit) {
    val agent = reply.hermesAgent ?: return
    if (mine.isEmpty() || agent.shares.isEmpty()) return
    MagpieCard(
        title = stringResource(Res.string.moon_magpiea_context_holds_mine),
        subtitle = stringResource(Res.string.magpie_context_hermes_hint, contextAgentName(agent.agent)),
        trailing = { MagpieLink(stringResource(Res.string.magpie_context_score, agent.score), { onAgent(agent) }) },
    ) { ContextHeld(agent.shares.toList(), counted = false) }
}

// ── the sessions ────────────────────────────────────────────────────────────────────────────

/**
 * The sessions, each with how full it got and what a request adds to it. Hermes's own come first while the range has some
 * and nobody asked for others.
 */
@Composable
private fun ContextSessions(reply: ContextReply, mine: List<ContextSession>, onOpen: (ContextSession) -> Unit) {
    var asked by rememberSaveable { mutableStateOf<ContextWho?>(null) }
    var sort by rememberSaveable { mutableStateOf(ContextSort.Biggest) }
    val who = asked ?: if (mine.isEmpty()) ContextWho.All else ContextWho.Hermes
    var all by remember(reply.days, who) { mutableStateOf(false) }
    val list = remember(reply, who, sort) { contextSessions(reply.sessions, who, sort) }
    val more = if (all) 0 else list.size - SESSIONS_FIRST
    MagpieCard(
        title = stringResource(Res.string.magpie_context_sessions),
        subtitle = stringResource(Res.string.magpie_context_sessions_hint, reply.sessions.size, reply.totalSessions.coerceAtLeast(reply.sessions.size)),
        trailing = {
            MagpiePick(ContextSort.entries, sort, { sort = it }, {
                stringResource(
                    when (it) {
                        ContextSort.Biggest -> Res.string.magpie_context_sort_biggest
                        ContextSort.Growing -> Res.string.magpie_context_sort_growing
                        ContextSort.Latest -> Res.string.magpie_context_sort_latest
                    },
                )
            }, Glyphs.ArrowDownUp)
        },
    ) {
        MagpieChoices(ContextWho.entries, who, { asked = it }, {
            stringResource(
                when (it) {
                    ContextWho.All -> Res.string.magpie_context_who_all
                    ContextWho.Hermes -> Res.string.magpie_context_who_hermes
                    ContextWho.Others -> Res.string.magpie_context_who_others
                },
            )
        })
        if (list.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_context_no_match))
        } else {
            Column {
                list.take(if (all) list.size else SESSIONS_FIRST).forEach { s ->
                    val fill = s.fill
                    val hermes = if (who == ContextWho.All && s.hermes != null) stringResource(Res.string.magpie_context_who_hermes) + ", " else ""
                    ContextRow(
                        contextTitle(s),
                        if (fill != null) stringResource(Res.string.magpie_context_full, magpiePercent(fill)) else stringResource(Res.string.magpie_traffic_n_tokens, contextTokens(s.peak)),
                        fill,
                        stringResource(Res.string.moon_magpiea_context_each, contextTokens(s.growth)),
                        hermes + contextFacts(s),
                        contextFillTone(fill),
                        mark = if (fill != null) COMPACTS_FROM else null,
                    ) { onOpen(s) }
                }
                if (more > 0) MagpieLink(stringResource(Res.string.magpie_chats_show_more, more), { all = true })
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MagpieQuiet(stringResource(Res.string.moon_magpiea_context_tick))
                MagpieQuiet(stringResource(Res.string.magpie_context_fill_note))
            }
        }
    }
}

/**
 * A session or an agent: its [name] and its figure ([value]) over a thin line lit to its [share], a few [words] with that line,
 * then its [facts] and, in the ink of a warning, what most needs looking at ([matter]).
 */
@Composable
private fun ContextRow(
    name: String,
    value: String,
    share: Double?,
    words: String,
    facts: String,
    tone: MagpieTone,
    mark: Double? = null,
    matter: String? = null,
    matterTone: MagpieTone = MagpieTone.Warn,
    onClick: () -> Unit,
) {
    Column(
        Modifier.magpieKey(onClick = onClick).padding(horizontal = LunaRowInset, vertical = 10.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        MagpieShareLines(name, value, share, detail = words, tone = tone, mark = mark)
        MagpieQuiet(facts)
        if (matter != null) Text(matter, style = Theme[typography][bodySmall], color = matterTone.color())
    }
}

/** One session in full, as a sheet reads: how full it got and how it grew there, its figures, and what its latest prompt held. */
@Composable
internal fun MagpieContextSession(s: ContextSession) {
    val fill = s.fill
    val chat = s.hermes
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(contextTitle(s), contextFacts(s), leading = if (chat == null) null else ({ World(chat.chat, size = 44.dp) }))
        Column(Modifier.fillMaxWidth().padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            LunaHermesStat(
                if (fill != null) magpiePercent(fill) else contextTokens(s.peak),
                if (fill != null) stringResource(Res.string.magpie_context_of_a_window, contextTokens(s.window)) else contextUnknown(),
                big = true,
            )
            ContextCurve(s)
            ContextFigures(
                listOf(
                    Triple(
                        stringResource(Res.string.magpie_context_peak),
                        contextTokens(s.peak),
                        if (s.window > 0) stringResource(Res.string.magpie_context_of_a_window, contextTokens(s.window)) else stringResource(Res.string.magpie_context_window_unknown),
                    ),
                    Triple(stringResource(Res.string.magpie_context_latest), contextTokens(s.latest), stringResource(Res.string.magpie_context_last_request)),
                    Triple(stringResource(Res.string.magpie_context_per_request), "+" + contextTokens(s.growth), stringResource(Res.string.magpie_context_median_growth)),
                    Triple(stringResource(Res.string.magpie_context_from_cache), magpiePercent(s.cache), stringResource(Res.string.magpie_context_of_its_prompts)),
                ),
            )
            val held = s.partList
            if (held.isNotEmpty()) MagpieCard(title = stringResource(Res.string.magpie_context_latest_held)) { ContextHeld(held, counted = true) }
        }
    }
}

// ── the agents ──────────────────────────────────────────────────────────────────────────────

/** What most needs looking at of an agent's [tags]: the first that is a problem, or else a warning; null when neither is there. */
internal fun contextMatter(tags: List<ContextTag>): ContextTag? = tags.firstOrNull { it.tone == "bad" } ?: tags.firstOrNull { it.tone == "warn" }

private fun contextTagTone(tag: ContextTag): MagpieTone = when (tag.tone) {
    "good" -> MagpieTone.Good
    "warn" -> MagpieTone.Warn
    "bad" -> MagpieTone.Bad
    else -> MagpieTone.Neutral
}

/** Every agent with Magpie's score as a line out of a hundred, and what most needs looking at. */
@Composable
private fun ContextAgents(reply: ContextReply, mine: List<ContextSession>, onOpen: (ContextAgent) -> Unit) {
    MagpieCard(title = stringResource(Res.string.magpie_context_by_agent), subtitle = stringResource(Res.string.moon_magpiea_context_scores)) {
        Column {
            reply.agents.forEach { a ->
                val grade = contextGrade(a.score)
                val matter = contextMatter(a.tags)
                ContextRow(
                    contextAgentName(a.agent),
                    a.score.toString(),
                    a.score / 100.0,
                    contextGradeName(grade),
                    contextFacts(a, reply.isHermes(a, mine)),
                    contextGradeTone(grade),
                    matter = matter?.let { contextTagName(it.key) },
                    matterTone = matter?.let { contextTagTone(it) } ?: MagpieTone.Warn,
                ) { onOpen(a) }
            }
        }
    }
}

/** One agent in full, as a sheet reads: its score, what stands out, how big its prompts are and what they hold, and how the score is made up. */
@Composable
internal fun MagpieContextAgent(a: ContextAgent, hermes: Boolean) {
    val grade = contextGradeName(contextGrade(a.score))
    val spoken = "${a.score} / 100, $grade"
    val fill = a.peakFill
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(contextAgentName(a.agent), contextFacts(a, hermes))
        Column(Modifier.fillMaxWidth().padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
            LunaHermesStat(
                a.score.toString(),
                stringResource(Res.string.moon_magpiea_context_out_of, grade),
                Modifier.clearAndSetSemantics { contentDescription = spoken },
                big = true,
            )
            if (a.tags.isNotEmpty()) {
                MagpieCard(title = stringResource(Res.string.moon_magpiea_context_stands_out)) {
                    Column { a.tags.forEach { tag -> MagpieState(contextTagName(tag.key), line = contextTagWhy(tag), tone = contextTagTone(tag)) } }
                }
            }
            MagpieCard(title = stringResource(Res.string.moon_magpiea_context_prompts)) {
                ContextFigures(
                    listOf(
                        Triple(stringResource(Res.string.magpie_context_typical), contextTokens(a.median), stringResource(Res.string.moon_magpiea_context_one_in_ten, contextTokens(a.p90))),
                        Triple(stringResource(Res.string.magpie_context_fixed_start), contextTokens(a.baseline), stringResource(Res.string.magpie_context_system_tools)),
                        Triple(stringResource(Res.string.magpie_context_growth), "+" + contextTokens(a.growth), stringResource(Res.string.magpie_context_per_request_lower)),
                        Triple(stringResource(Res.string.magpie_context_cache), magpiePercent(a.cache), pluralStringResource(Res.plurals.magpie_context_n_compactions, a.compacts, a.compacts)),
                    ),
                )
                MagpieShareRow(
                    stringResource(Res.string.magpie_context_fullest),
                    if (fill != null) stringResource(Res.string.magpie_context_fill_of, magpiePercent(fill), contextTokens(a.window)) else "—",
                    fill,
                    tone = contextFillTone(fill),
                    mark = COMPACTS_FROM,
                )
            }
            if (a.shares.isNotEmpty()) {
                MagpieCard(title = stringResource(Res.string.moon_magpiea_context_holds)) { ContextHeld(a.shares.toList(), counted = false) }
            }
            MagpieCard(title = stringResource(Res.string.moon_magpiea_context_made_up), subtitle = stringResource(Res.string.magpie_context_by_agent_hint)) {
                Column {
                    a.scores.forEach { part ->
                        MagpieShareRow(contextScoreName(part.key), "${part.points}/${part.most}", if (part.most > 0) part.points.toDouble() / part.most else null)
                    }
                }
            }
        }
    }
}

@Composable
private fun contextScoreName(key: String): String = when (key) {
    "cache" -> stringResource(Res.string.magpie_context_score_cache)
    "lean" -> stringResource(Res.string.magpie_context_score_lean)
    "pace" -> stringResource(Res.string.magpie_context_score_pace)
    "reliable" -> stringResource(Res.string.magpie_context_score_reliable)
    else -> key
}

@Composable
private fun contextTagName(key: String): String = when (key) {
    "cache-friendly" -> stringResource(Res.string.magpie_context_tag_cache_friendly)
    "cache-misses" -> stringResource(Res.string.magpie_context_tag_cache_misses)
    "lean" -> stringResource(Res.string.magpie_context_tag_lean)
    "heavy-start" -> stringResource(Res.string.magpie_context_tag_heavy_start)
    "mcp-heavy" -> stringResource(Res.string.magpie_context_tag_mcp_heavy)
    "tool-heavy" -> stringResource(Res.string.magpie_context_tag_tool_heavy)
    "file-reader" -> stringResource(Res.string.magpie_context_tag_file_reader)
    "memory-heavy" -> stringResource(Res.string.magpie_context_tag_memory_heavy)
    "fills-fast" -> stringResource(Res.string.magpie_context_tag_fills_fast)
    "near-full" -> stringResource(Res.string.magpie_context_tag_near_full)
    "compacts" -> stringResource(Res.string.magpie_context_tag_compacts)
    "steady" -> stringResource(Res.string.magpie_context_tag_steady)
    "flaky" -> stringResource(Res.string.magpie_context_tag_flaky)
    else -> key
}

/** The number behind a tag, in a sentence; null for one this app doesn't know, whose name has to do. */
@Composable
private fun contextTagWhy(t: ContextTag): String? {
    val share = magpiePercent(t.value)
    val tokens = contextTokens(t.value)
    return when (t.key) {
        "cache-friendly" -> stringResource(Res.string.magpie_context_why_cache_friendly, share)
        "cache-misses" -> stringResource(Res.string.magpie_context_why_cache_misses, share)
        "lean" -> stringResource(Res.string.magpie_context_why_lean, tokens)
        "heavy-start" -> stringResource(Res.string.magpie_context_why_heavy_start, tokens)
        "mcp-heavy" -> stringResource(Res.string.magpie_context_why_mcp_heavy, tokens)
        "tool-heavy" -> stringResource(Res.string.magpie_context_why_tool_heavy, share)
        "file-reader" -> stringResource(Res.string.magpie_context_why_file_reader, share)
        "memory-heavy" -> stringResource(Res.string.magpie_context_why_memory_heavy, share)
        "fills-fast" -> stringResource(Res.string.magpie_context_why_fills_fast, tokens)
        "near-full" -> stringResource(Res.string.magpie_context_why_near_full, share)
        "compacts" -> stringResource(Res.string.magpie_context_why_compacts, t.value.toLong().toString())
        "steady" -> stringResource(Res.string.magpie_context_why_steady)
        "flaky" -> stringResource(Res.string.magpie_context_why_flaky, share)
        else -> null
    }
}

// ── what it is about ────────────────────────────────────────────────────────────────────────

/** Why any of this matters, behind a line of its own at the end. */
@Composable
private fun ContextWhy() {
    AdminFold(stringResource(Res.string.magpie_context_why_title), Modifier.padding(top = 8.dp).magpieReach()) {
        Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MagpieQuiet(stringResource(Res.string.magpie_context_intro))
            MagpieQuiet(stringResource(Res.string.magpie_context_why))
        }
    }
}
