package dev.hermeskotlin.ui.roomsbots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.models.HiddenTurnRunner
import dev.hermeskotlin.core.profiles.Profile
import dev.hermeskotlin.core.profiles.ProfileRoster
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.roomsbots.ARENA_MAX_BOTS
import dev.hermeskotlin.core.roomsbots.ArenaAnswer
import dev.hermeskotlin.core.roomsbots.ArenaMode
import dev.hermeskotlin.core.roomsbots.ArenaPrompts
import dev.hermeskotlin.core.roomsbots.arenaOthers
import dev.hermeskotlin.core.roomsbots.arenaReady
import dev.hermeskotlin.core.roomsbots.arenaTurns
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.bots.PlainField
import dev.hermeskotlin.ui.chat.READING_WIDTH
import dev.hermeskotlin.ui.components.LocalPageEnd
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.rooms.AsideLine
import dev.hermeskotlin.ui.rooms.BotPicks
import dev.hermeskotlin.ui.rooms.ChoiceRow
import dev.hermeskotlin.ui.rooms.CopyWords
import dev.hermeskotlin.ui.rooms.SpeakerRow
import dev.hermeskotlin.ui.rooms.UserLine
import dev.hermeskotlin.ui.rooms.WorkingLine
import dev.hermeskotlin.ui.sessions.SubpageHeader
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A run as it was started. What is set for the next one can change while this one's answers still stand under it. */
private class ArenaRun(val topic: String, val mode: ArenaMode, val bots: List<String>) {
    val turns: Int = arenaTurns(mode, bots.size)
}

/**
 * The Bot Arena, one topic to several bots at once: each answers on its own (Single), then reads the others and revises
 * (Battle), or brings ideas that one of them merges into five points (Brainstorm). What to ask, whom and how comes first;
 * once they are at it that folds away, and the page reads as a room does, the question and under it who said what.
 *
 * Each answer is a hidden one-off turn, so nothing lands in the bots' chats. They run only when the user taps Start and
 * confirms how many paid turns it takes, and Stop (or leaving the page) ends them.
 */
@Composable
internal fun ArenaPage(roster: ProfileRoster?, onBack: () -> Unit) {
    val faces = LocalBotFaces.current
    val bots = remember(roster, faces) { roster?.profiles.orEmpty().map { it.asBot(faces) } }
    val topic = rememberTextFieldState()
    val picked = remember { mutableStateListOf<String>() }
    var mode by remember { mutableStateOf(ArenaMode.Single) }
    var asking by remember { mutableStateOf(true) }
    var confirming by remember { mutableStateOf(false) }

    var arena by remember { mutableStateOf<ArenaRun?>(null) }
    var answers by remember { mutableStateOf<List<ArenaAnswer>>(emptyList()) }
    var live by remember { mutableStateOf<Map<Pair<String, Int>, String>>(emptyMap()) }
    var running by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val runner = remember { koinOrNull<GatewayConnection>()?.let(::HiddenTurnRunner) }
    val noAnswer = stringResource(Res.string.arena_failed)

    fun toTop() {
        scope.launch { scroll.scrollTo(0) }
    }

    fun start() {
        val hidden = runner ?: return
        val started = ArenaRun(topic.text.toString().trim(), mode, picked.toList())
        arena = started
        answers = emptyList()
        live = emptyMap()
        asking = false
        running = true
        toTop()
        job = scope.launch {
            suspend fun ask(bot: String, round: Int, prompt: String): ArenaAnswer {
                val result = hidden.run(bot, null, null, prompt) { text -> live = live + ((bot to round) to text) }
                val answer = ArenaAnswer(bot, round, result.text, result.error ?: noAnswer.takeIf { result.text.isBlank() })
                answers = answers + answer
                return answer
            }
            suspend fun everyone(round: Int, prompt: (String) -> String): List<ArenaAnswer> = coroutineScope {
                started.bots.map { bot -> async { ask(bot, round, prompt(bot)) } }.awaitAll()
            }
            when (started.mode) {
                ArenaMode.Single -> everyone(1) { ArenaPrompts.first(started.topic) }
                ArenaMode.Battle -> {
                    val first = everyone(1) { ArenaPrompts.first(started.topic) }
                    everyone(2) { bot -> ArenaPrompts.battle(started.topic, first.firstOrNull { it.bot == bot }?.text.orEmpty(), arenaOthers(first, bot)) }
                }
                ArenaMode.Brainstorm -> {
                    val ideas = everyone(1) { ArenaPrompts.brainstorm(started.topic) }
                    val good = ideas.filter { it.ok }.map { it.bot to it.text }
                    if (good.isNotEmpty()) ask(started.bots.first(), 2, ArenaPrompts.synthesis(started.topic, good))
                }
            }
            // One that was stopped never gets here: Stop has said so already.
            running = false
        }
    }

    fun stop() {
        job?.cancel()
        running = false
    }

    val turns = arenaTurns(mode, picked.size)
    Dialog(
        visible = confirming,
        onDismissRequest = { confirming = false },
        title = stringResource(Res.string.arena_confirm_title),
        message = stringResource(Res.string.arena_confirm_detail, picked.size, turns),
        actions = {
            Button(stringResource(Res.string.arena_cancel), onClick = { confirming = false }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.arena_start), onClick = { confirming = false; start() }, size = ButtonSize.Small)
        },
    )
    Column(Modifier.fillMaxSize().imePadding()) {
        SubpageHeader(title = stringResource(Res.string.arena_title), onBack = onBack, subtitle = stringResource(Res.string.arena_detail))
        Column(Modifier.weight(1f).fillMaxWidth().scrollbar(scroll).verticalScroll(scroll).padding(bottom = 24.dp)) {
            if (asking) ArenaSetup(topic, bots, picked, faces, mode, onMode = { mode = it })
            arena?.let { ArenaTold(it, answers, live, running, bots, faces, Modifier.padding(top = if (asking) 36.dp else 4.dp)) }
        }
        Column(Modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(bottom = 12.dp + LocalPageEnd.current)) {
            when {
                running -> {
                    WorkingLine(stringResource(Res.string.moon_people_arena_done, answers.size, arena?.turns ?: 0))
                    FootKey(stringResource(Res.string.arena_stop), ButtonVariant.Secondary, onClick = { stop() })
                }
                asking -> {
                    if (picked.size >= ARENA_MIN_BOTS) AsideLine(stringResource(Res.string.arena_turns, turns))
                    FootKey(
                        stringResource(Res.string.arena_start),
                        ButtonVariant.Primary,
                        enabled = runner != null && arenaReady(topic.text.toString(), picked.size),
                    ) { confirming = true }
                }
                else -> FootKey(stringResource(Res.string.moon_people_arena_again), ButtonVariant.Secondary) {
                    asking = true
                    toTop()
                }
            }
        }
    }
}

/** What a run needs: the topic in the serif, which will head its answers, the bots to ask and how they go about it. */
@Composable
private fun ArenaSetup(topic: TextFieldState, bots: List<Bot>, picked: SnapshotStateList<String>, faces: BotFaces, mode: ArenaMode, onMode: (ArenaMode) -> Unit) {
    val part = Modifier.padding(start = PageGutter, end = PageGutter, top = 24.dp, bottom = 8.dp)
    Column(Modifier.widthIn(max = READING_WIDTH).fillMaxWidth()) {
        PlainField(
            topic,
            stringResource(Res.string.arena_topic),
            Modifier.padding(horizontal = PageGutter),
            placeholder = stringResource(Res.string.arena_topic_hint),
            serif = true,
            maxLines = 4,
        )
        SectionLabel(stringResource(Res.string.moon_people_pick_bots, ARENA_MIN_BOTS, ARENA_MAX_BOTS), part)
        BotPicks(bots, picked, faces, most = ARENA_MAX_BOTS)
        SectionLabel(stringResource(Res.string.moon_people_arena_how), part)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ArenaMode.entries.forEach { one -> ChoiceRow(stringResource(one.word), stringResource(one.detail), selected = one == mode) { onMode(one) } }
        }
    }
}

/** What came of [arena] so far: its question, who was asked, then what they said, round by round. */
@Composable
private fun ArenaTold(
    arena: ArenaRun,
    answers: List<ArenaAnswer>,
    live: Map<Pair<String, Int>, String>,
    running: Boolean,
    bots: List<Bot>,
    faces: BotFaces,
    modifier: Modifier,
) {
    fun named(name: String): Bot = bots.firstOrNull { it.name == name } ?: Bot(name)
    Column(modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(horizontal = PageGutter)) {
        UserLine(remember(arena) { RoomLine.Message(seq = 0, fromUser = true, speaker = null, text = arena.topic, eventId = "topic") })
        Text(
            arena.bots.joinToString(", ") { named(it).label },
            modifier = Modifier.padding(top = 8.dp),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
        )
        arenaRounds(answers, live).forEach { (round, told) ->
            SectionLabel(stringResource(roundWord(arena.mode, round)), Modifier.padding(top = 28.dp, bottom = 14.dp))
            told.forEachIndexed { i, words ->
                key(round, words.bot) {
                    // What a stopped bot had said by then stands as it is.
                    ArenaReply(words, named(words.bot), faces, writing = running && !words.whole, Modifier.padding(top = if (i == 0) 0.dp else 18.dp))
                }
            }
        }
    }
}

/** One bot's answer under its world and its name, as in a room, or why it has none; [writing] while more of it is to come. */
@Composable
private fun ArenaReply(words: ArenaWords, bot: Bot, faces: BotFaces, writing: Boolean, modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        SpeakerRow(bot, bot.label, faces)
        if (words.error != null) {
            Text(words.error, style = Theme[typography][bodySmall], color = Theme[colors][danger])
        } else {
            SelectionContainer { MarkdownText(words.text, streaming = writing) }
            if (!writing) CopyWords(words.text, bot.label)
        }
    }
}

/** The one key at the page's foot, as wide as the page's words; on a desktop as wide as its own. */
@Composable
private fun FootKey(words: String, variant: ButtonVariant, enabled: Boolean = true, onClick: () -> Unit) {
    val width = if (LocalDesktopLayout.current) Modifier else Modifier.fillMaxWidth()
    Button(words, onClick = onClick, modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 6.dp).then(width), variant = variant, size = ButtonSize.Large, enabled = enabled)
}

/** What one bot said in a round, or why it has nothing to say ([error]); [whole] once its turn is over. */
internal data class ArenaWords(val bot: String, val text: String, val error: String? = null, val whole: Boolean = true)

/**
 * What was said so far, by round. In each the bots that are done come first, in the order they were, so that what one reads
 * stays where it is; those still at it follow.
 */
internal fun arenaRounds(answers: List<ArenaAnswer>, live: Map<Pair<String, Int>, String>): List<Pair<Int, List<ArenaWords>>> {
    val done = answers.mapTo(HashSet()) { it.bot to it.round }
    val told = answers.map { it.round to ArenaWords(it.bot, it.text, it.error) }
    val coming = live.filterKeys { it !in done }.map { (turn, text) -> turn.second to ArenaWords(turn.first, text, whole = false) }
    return (told + coming).groupBy({ it.first }, { it.second }).toList().sortedBy { it.first }
}

/** What a round of [mode] is made of. */
private fun roundWord(mode: ArenaMode, round: Int): StringResource = when {
    mode == ArenaMode.Brainstorm -> if (round == 1) Res.string.arena_round_ideas else Res.string.arena_round_synthesis
    round == 1 -> Res.string.arena_round_answers
    else -> Res.string.arena_round_revised
}

private val ArenaMode.word: StringResource
    get() = when (this) {
        ArenaMode.Single -> Res.string.arena_mode_single
        ArenaMode.Battle -> Res.string.arena_mode_battle
        ArenaMode.Brainstorm -> Res.string.arena_mode_brainstorm
    }

private val ArenaMode.detail: StringResource
    get() = when (this) {
        ArenaMode.Single -> Res.string.arena_mode_single_detail
        ArenaMode.Battle -> Res.string.arena_mode_battle_detail
        ArenaMode.Brainstorm -> Res.string.arena_mode_brainstorm_detail
    }

/**
 * The bot of this profile, in the look it was given where that is known. Found by its exact name and nothing like it: whoever
 * is picked has a paid turn.
 */
private fun Profile.asBot(faces: BotFaces): Bot =
    faces.bots.firstOrNull { it.name == name } ?: Bot(name = name, isDefault = isDefault, displayName = displayName, description = description)

/** The fewest that make an arena ([arenaReady]). */
private const val ARENA_MIN_BOTS = 2
