package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.Playground
import dev.hermeskotlin.core.magpie.PlaygroundChatModel
import dev.hermeskotlin.core.magpie.PlaygroundChatReply
import dev.hermeskotlin.core.magpie.PlaygroundReply
import dev.hermeskotlin.core.magpie.PlaygroundResult
import dev.hermeskotlin.core.magpie.PlaygroundSpeechModel
import dev.hermeskotlin.core.magpie.PlaygroundSpeechReply
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.magpieErrors
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.core.voice.SpokenAudio
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Volume2
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.ReportSkeleton
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** One run of the playground: the prompt, when, its output limit and each model's result. */
internal class MagpiePlaygroundRun(
    val id: Long,
    val atMs: Long,
    val prompt: String,
    val maxTokens: Int,
    val results: List<PlaygroundResult>,
)

/** The last voice preview: its audio and what it was. */
internal class MagpiePlaygroundClip(val model: String, val audio: ByteArray, val mime: String, val size: Long, val ms: Double?, val atMs: Long)

/**
 * What the playground holds while the app runs: the models picked, the prompt, the last runs and voice clip. Kept in
 * memory only, never saved, as the desktop page does.
 */
internal class MagpiePlaygroundState {
    var models by mutableStateOf<List<String>?>(null)
    val prompt = TextFieldState()
    val system = TextFieldState()
    var systemOpen by mutableStateOf(false)
    var maxTokens by mutableStateOf(400)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    val runs = mutableStateListOf<MagpiePlaygroundRun>()
    var earlierOpen by mutableStateOf(false)

    var speechModel by mutableStateOf<String?>(null)
    val voice = TextFieldState(Playground.VOICES.first())
    val speechText = TextFieldState()
    var speaking by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var speechError by mutableStateOf<String?>(null)
    var clip by mutableStateOf<MagpiePlaygroundClip?>(null)
}

/** What the playground does outside itself: its two paid POSTs and playing audio. */
internal interface MagpiePlaygroundActions {
    suspend fun chat(body: JsonObject): ApiResult<JsonObject>
    suspend fun speech(body: JsonObject): ApiResult<JsonObject>
    suspend fun play(clip: MagpiePlaygroundClip)
}

// For this app session only, like the desktop page's atoms.
private val playgroundSession = MagpiePlaygroundState()

private const val PLAYGROUND_RUNS_KEPT = 6

/** How many models the sheet that picks one opens with, and how many a search in it shows. */
private const val PICK_FIRST = 30
private const val PICK_FOUND = 40

/** How much of a long question stands over its answers. */
private const val ASKED_LENGTH = 400

/** The Playground tab: one prompt to up to three models side by side, and a voice preview. Nothing runs without a tap. */
@Composable
internal fun MagpiePlaygroundTab() {
    val load = rememberMagpie(Playground.ROUTE) { it.decodeMagpie<PlaygroundReply>() }
    val magpie = LocalMagpie.current
    val player = koinInject<SpeechPlayer>()
    val unavailable = stringResource(Res.string.magpie_load_failed)
    val actions = remember(magpie, player) {
        object : MagpiePlaygroundActions {
            override suspend fun chat(body: JsonObject) = magpie?.post(Playground.CHAT_ROUTE, body) ?: ApiResult.Unavailable(unavailable)
            override suspend fun speech(body: JsonObject) = magpie?.post(Playground.SPEECH_ROUTE, body) ?: ApiResult.Unavailable(unavailable)
            override suspend fun play(clip: MagpiePlaygroundClip) = player.play(SpokenAudio(clip.audio, clip.mime))
        }
    }
    MagpieLoaded(load, skeleton = { ReportSkeleton() }) { reply -> MagpiePlaygroundView(reply, playgroundSession, actions, notes = load.notes) }
}

/** The Playground drawn from a decoded [reply] and [state]; [actions] null draws it inert (previews, snapshots). */
@Composable
internal fun MagpiePlaygroundView(
    reply: PlaygroundReply,
    state: MagpiePlaygroundState,
    actions: MagpiePlaygroundActions? = null,
    notes: List<String> = emptyList(),
) {
    if (state.models == null && reply.chat.isNotEmpty()) state.models = Playground.defaultModels(reply)
    if (state.speechModel == null) state.speechModel = reply.speech.firstOrNull()?.id
    if (reply.chat.isEmpty() && reply.speech.isEmpty()) {
        HandbookNothing(MagpieTab.Playground, stringResource(Res.string.magpie_playground_no_chat), over = { MagpieNotes(notes) })
        return
    }
    var picking by remember { mutableStateOf<Int?>(null) }
    MagpieTabScroll {
        MagpieNotes(notes)
        HandbookWords(stringResource(Res.string.magpie_playground_intro))
        if (reply.chat.isEmpty()) {
            HandbookWords(stringResource(Res.string.magpie_playground_no_chat))
        } else {
            PlaygroundAsk(reply, state, actions) { picking = it }
            PlaygroundAnswers(reply, state)
        }
        PlaygroundVoice(reply.speech, state, actions)
    }
    HandbookOver(
        picking,
        onDismiss = {
            // A place that was added and left empty goes again.
            val models = state.models.orEmpty()
            val slot = picking
            if (slot != null && models.size > 1 && models.getOrNull(slot)?.isBlank() == true) state.models = models.filterIndexed { i, _ -> i != slot }
            picking = null
        },
    ) { slot ->
        MagpiePlaygroundPick(reply, state.models.orEmpty().getOrNull(slot)) { id ->
            state.models = state.models.orEmpty().mapIndexed { i, m -> if (i == slot) id else m }
            picking = null
        }
    }
}

/** A run's cost, small ones to the cent's fraction ("$0.00099") so two cheap answers still compare. */
private fun playgroundCost(v: Double): String = when {
    v > 0 && v < 0.01 -> "$" + magpieFixed(v, 5).trimEnd('0')
    else -> magpieUsd(v)
}

/** The price of a million tokens as listed: "$3", "$0.15", "$0.075". */
private fun playgroundPrice(v: Double?): String = when {
    v == null -> "0"
    v >= 1 && v == kotlin.math.floor(v) -> "$" + v.toLong()
    v >= 0.1 -> "$" + magpieFixed(v, 2).trimEnd('0').trimEnd('.')
    else -> "$" + magpieFixed(v, 4).trimEnd('0').trimEnd('.')
}

/** Both prices of [m], in and out: "$3 / $15"; null where Magpie lists none. */
private fun playgroundPrices(m: PlaygroundChatModel?): String? =
    if (m == null || !m.priced) null else "${playgroundPrice(m.priceIn)} / ${playgroundPrice(m.priceOut)}"

/** When something ran, as short as the other tabs' ledgers say it: the clock for today. */
@Composable
private fun playgroundWhen(ms: Long): String = handbookStamp(localMoment(ms), localMoment(playgroundNow()), uses24HourClock())

// The question, who is asked, and how they answer.

/** The question, the models it goes to and how they answer; then what that may come to and the page's one lit key, which asks. */
@Composable
private fun PlaygroundAsk(reply: PlaygroundReply, state: MagpiePlaygroundState, actions: MagpiePlaygroundActions?, onPick: (Int) -> Unit) {
    // Out here because the columns are put in anew as a window grows wide enough for two, which must not end a run.
    val scope = rememberCoroutineScope()
    val picked = state.models.orEmpty().filter { it.isNotBlank() }
    val promptText = state.prompt.text.toString()
    val systemText = state.system.text.toString()
    val estimate = Playground.estimate(picked.map { reply.model(it) }, promptText, systemText, state.maxTokens)
    val ready = picked.isNotEmpty() && promptText.isNotBlank() && !state.busy && actions != null
    val failed = stringResource(Res.string.magpie_playground_run_failed_fallback)
    val run: () -> Unit = run@{
        if (!ready || actions == null) return@run
        val body = Playground.chatBody(picked, promptText, systemText, state.maxTokens)
        state.busy = true
        state.error = null
        scope.launch {
            try {
                when (val result = actions.chat(body)) {
                    is ApiResult.Success -> {
                        val chat = result.value.decodeMagpie<PlaygroundChatReply>()
                        val errors = result.value.magpieErrors
                        if (errors.isNotEmpty() && chat.results.isEmpty()) state.error = errors.joinToString("\n")
                        else playgroundKeep(state, promptText, chat)
                    }
                    else -> state.error = result.errorMessage ?: failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.error = e.message ?: failed
            } finally {
                state.busy = false
            }
        }
    }
    TextField(
        state.prompt,
        Modifier.fillMaxWidth().padding(top = 4.dp),
        label = stringResource(Res.string.magpie_playground_prompt),
        placeholder = stringResource(Res.string.magpie_playground_prompt_placeholder),
        singleLine = false,
        maxLines = 10,
    )
    MagpieColumns(
        left = { PlaygroundModels(reply, state, onPick) },
        right = {
            PlaygroundHow(state)
            if (picked.isNotEmpty()) {
                HandbookWords(
                    listOfNotNull(
                        stringResource(Res.string.magpie_playground_estimate, magpieCount(estimate.tokensIn), magpieCount(state.maxTokens)),
                        if (estimate.unknown > 0) pluralStringResource(Res.plurals.magpie_playground_unpriced, estimate.unknown, estimate.unknown) else null,
                    ).joinToString(", "),
                    ink = Theme[colors][textTertiary],
                )
            }
            val upTo = when {
                estimate.cost >= 0.01 -> magpieUsd(estimate.cost)
                estimate.cost > 0 -> "$0.01"
                else -> "$0"
            }
            Button(
                when {
                    state.busy -> stringResource(Res.string.magpie_playground_running)
                    picked.isEmpty() -> stringResource(Res.string.magpie_playground_pick_one)
                    // With no price listed for any of them there is nothing to say of the cost.
                    estimate.unknown == picked.size -> pluralStringResource(Res.plurals.moon_magpieb_play_ask, picked.size, picked.size)
                    else -> pluralStringResource(Res.plurals.moon_magpieb_play_run, picked.size, picked.size, upTo)
                },
                onClick = run,
                modifier = Modifier.fillMaxWidth().padding(horizontal = HandbookInset),
                size = ButtonSize.Large,
                enabled = ready,
                loading = state.busy,
            )
            state.error?.let { MagpieNotice(stringResource(Res.string.magpie_playground_run_failed, it), MagpieTone.Bad) }
        },
    )
}

private fun playgroundKeep(state: MagpiePlaygroundState, prompt: String, chat: PlaygroundChatReply) {
    val now = playgroundNow()
    state.runs.add(0, MagpiePlaygroundRun(now, now, prompt, chat.maxTokens.takeIf { it > 0 } ?: state.maxTokens, chat.results))
    while (state.runs.size > PLAYGROUND_RUNS_KEPT) state.runs.removeAt(state.runs.lastIndex)
}

/** The models the question goes to: a tap on one picks another in its place, and there can be three. */
@Composable
private fun PlaygroundModels(reply: PlaygroundReply, state: MagpiePlaygroundState, onPick: (Int) -> Unit) {
    val models = state.models.orEmpty()
    val change = stringResource(Res.string.magpie_playground_change)
    HandbookPart(stringResource(Res.string.magpie_playground_compare_title), line = stringResource(Res.string.magpie_playground_compare_hint)) {
        models.forEachIndexed { i, id ->
            val model = reply.model(id)
            val name = (model?.label ?: id).ifBlank { stringResource(Res.string.magpie_playground_choose) }
            HandbookRow(
                name,
                Modifier.semantics { onClick(label = change, action = null) },
                code = id.takeIf { it.isNotBlank() && it != name },
                stamp = playgroundPrices(model),
                under = model?.context?.let { stringResource(Res.string.magpie_playground_context, magpieCount(it)) },
                line = if (id.isNotBlank() && playgroundPrices(model) == null) stringResource(Res.string.magpie_playground_no_price) else null,
                dim = id.isBlank(),
                onClick = { onPick(i) },
                end = if (models.size < 2) {
                    null
                } else {
                    { IconButton(Glyphs.X, stringResource(Res.string.vault_remove, name), { state.models = models.filterIndexed { j, _ -> j != i } }, iconSize = 18.dp) }
                },
            )
        }
        if (models.size < Playground.MAX_MODELS) {
            MagpieLink(
                stringResource(Res.string.magpie_playground_add),
                {
                    state.models = models + ""
                    onPick(models.size)
                },
                Modifier.padding(horizontal = HandbookInset),
                icon = Glyphs.Plus,
            )
        }
    }
}

/** How they answer: what they are told first, folded until it's wanted, and how long an answer may get. */
@Composable
private fun PlaygroundHow(state: MagpiePlaygroundState) {
    val system = state.system.text
    HandbookPart(stringResource(Res.string.moon_magpieb_play_how)) {
        HandbookFold(
            stringResource(Res.string.magpie_playground_system),
            state.systemOpen,
            { state.systemOpen = !state.systemOpen },
            line = (if (system.isNotBlank()) stringResource(Res.string.magpie_playground_characters, magpieCount(system.length)) else stringResource(Res.string.magpie_playground_system_hint))
                .replaceFirstChar { it.uppercase() },
        ) {
            TextField(
                state.system,
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                placeholder = stringResource(Res.string.magpie_playground_system_placeholder),
                singleLine = false,
                maxLines = 5,
            )
        }
        HandbookWords(stringResource(Res.string.moon_magpieb_play_length))
        MagpieChoices(Playground.OUTPUT_LIMITS, state.maxTokens, { state.maxTokens = it }, { magpieCount(it) })
    }
}

/** The sheet's page that puts a model in a place of the list: what there is to choose from, the search for it at the foot. */
@Composable
internal fun ColumnScope.MagpiePlaygroundPick(reply: PlaygroundReply, current: String?, onPick: (String) -> Unit) {
    val search = rememberTextFieldState()
    val needle = search.text.toString()
    val hits = remember(reply, needle) { if (needle.isBlank()) reply.chat.take(PICK_FIRST) else Playground.search(reply.chat, needle, limit = PICK_FOUND) }
    LunaSheetTitle(stringResource(Res.string.magpie_playground_pick_title), stringResource(Res.string.magpie_playground_pick_subtitle, magpieCount(reply.chat.size)))
    Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar()) {
        HandbookLeaf {
            if (hits.isEmpty()) {
                HandbookWords(stringResource(Res.string.magpie_playground_no_match))
            } else {
                HandbookWords(stringResource(Res.string.moon_magpieb_catalogue_columns), Modifier.padding(bottom = 4.dp), ink = Theme[colors][textTertiary])
            }
            hits.forEach { m ->
                HandbookRow(
                    m.label,
                    Modifier.semantics { selected = m.id == current },
                    code = m.id.takeIf { it != m.label },
                    stamp = playgroundPrices(m) ?: "—",
                    under = m.context?.let { magpieCount(it) },
                    onClick = { onPick(m.id) },
                    end = { PhaseMark(if (m.id == current) 1f else 0f, size = 18.dp) },
                )
            }
        }
    }
    TextField(
        search,
        Modifier.fillMaxWidth().padding(horizontal = SheetGutter).padding(top = 10.dp, bottom = 4.dp),
        placeholder = stringResource(Res.string.magpie_playground_search),
        leadingIcon = Glyphs.Search,
        clearable = true,
        autofocus = true,
    )
}

// What they answered.

/** The last question and what each model said to it, beside each other where there is room; the runs before it folded under them. */
@Composable
private fun PlaygroundAnswers(reply: PlaygroundReply, state: MagpiePlaygroundState) {
    val last = state.runs.firstOrNull() ?: return
    val older = state.runs.drop(1)
    val best = Playground.best(last.results)
    val name: (String) -> String = { id -> reply.model(id)?.label ?: id }
    HandbookPart(
        stringResource(Res.string.magpie_playground_answers),
        line = listOfNotNull(
            playgroundWhen(last.atMs),
            pluralStringResource(Res.plurals.magpie_playground_models_n, last.results.size, last.results.size),
            if (last.results.any { it.cost != null }) stringResource(Res.string.magpie_playground_in_all, playgroundCost(last.results.sumOf { it.cost ?: 0.0 })) else null,
        ).joinToString(", "),
        end = { MagpieLink(stringResource(Res.string.magpie_playground_clear), { state.runs.clear() }) },
    ) {
        HandbookAsked(
            if (last.prompt.length > ASKED_LENGTH) last.prompt.take(ASKED_LENGTH).trimEnd() + "…" else last.prompt,
            Modifier.padding(horizontal = HandbookInset, vertical = 6.dp),
        )
        TrafficGrid(last.results, minWidth = 280.dp, maxPerRow = 3, spacing = 20.dp, rowSpacing = 18.dp) { r, each ->
            PlaygroundAnswer(r, name(r.model), best.fastest == r.model, best.cheapest == r.model, last.maxTokens, each)
        }
        if (older.isNotEmpty()) {
            val failed = stringResource(Res.string.magpie_playground_failed)
            HandbookFold(
                stringResource(Res.string.moon_magpieb_play_earlier),
                state.earlierOpen,
                { state.earlierOpen = !state.earlierOpen },
                Modifier.padding(top = 10.dp),
                count = older.size,
                line = stringResource(Res.string.magpie_playground_earlier_hint).replaceFirstChar { it.uppercase() },
            ) {
                older.forEach { run ->
                    LedgerRow(
                        playgroundWhen(run.atMs),
                        run.prompt.replace('\n', ' '),
                        Modifier.semantics(mergeDescendants = true) {},
                        detail = run.results.joinToString(", ") { r -> name(r.model) + " " + if (r.ok) magpieDuration(r.ms) else failed },
                        detailLines = 4,
                        gutter = HandbookInset,
                    )
                }
            }
        }
    }
}

/** One model's answer: its name, in a quiet line what it took, then what it said, set to be read; or why there is nothing. */
@Composable
private fun PlaygroundAnswer(r: PlaygroundResult, name: String, fastest: Boolean, cheapest: Boolean, maxTokens: Int, modifier: Modifier) {
    val took = if (r.ok) {
        listOfNotNull(
            r.ms?.let { magpieDuration(it) },
            r.cost?.let { playgroundCost(it) } ?: stringResource(Res.string.magpie_playground_no_price),
            r.tps?.let(::trafficTps),
            if (fastest) stringResource(Res.string.magpie_playground_fastest) else null,
            if (cheapest) stringResource(Res.string.magpie_playground_cheapest) else null,
            if (r.text.isBlank()) stringResource(Res.string.magpie_playground_no_text) else null,
        )
    } else {
        listOfNotNull(
            stringResource(Res.string.magpie_playground_failed).replaceFirstChar { it.uppercase() },
            r.ms?.let { stringResource(Res.string.magpie_playground_gave_up, magpieDuration(it)) },
        )
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HandbookRow(name, code = r.model.takeIf { it != name }, line = took.joinToString(", "), lines = 3)
        when {
            r.answered -> {
                SelectionContainer { MarkdownText(r.text, Modifier.fillMaxWidth().padding(horizontal = HandbookInset)) }
                if (r.cutOff) HandbookWords(stringResource(Res.string.magpie_playground_cut_off))
            }
            r.ok -> HandbookWords(
                when {
                    r.cutOff && r.reasoning -> stringResource(Res.string.magpie_playground_spent_thinking, magpieCount(maxTokens))
                    r.cutOff -> stringResource(Res.string.magpie_playground_spent, magpieCount(maxTokens))
                    else -> stringResource(Res.string.magpie_playground_no_text_detail)
                },
            )
            else -> CopyableOnDesktop { HandbookWords(r.error.ifBlank { stringResource(Res.string.magpie_playground_no_reason) }, ink = Theme[colors][danger]) }
        }
        if (r.ok) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = HandbookInset),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    listOfNotNull(
                        stringResource(Res.string.moon_magpieb_play_tokens, magpieCount(r.tokensIn), magpieCount(r.tokensOut)),
                        if (r.cached > 0) stringResource(Res.string.magpie_playground_cached, magpieCount(r.cached)) else null,
                        if (r.served.isNotBlank() && r.served != r.model) stringResource(Res.string.magpie_playground_served_by, r.served) else null,
                    ).joinToString(", "),
                    style = Theme[typography][bodySmall].magpieFigures(),
                    color = Theme[colors][textTertiary],
                    modifier = Modifier.weight(1f),
                )
                if (r.answered) CopyButton(r.text, label = stringResource(Res.string.chat_copy_image_named, name))
            }
        }
    }
}

// A voice to hear.

@Composable
private fun playgroundVoiceName(m: PlaygroundSpeechModel?): String = when {
    m == null -> stringResource(Res.string.magpie_playground_choose)
    m.free -> m.id + ", " + stringResource(Res.string.magpie_playground_free)
    else -> m.id
}

/** The voice preview: a speech model, a voice, a sentence for it, and the key that speaks it; what was spoken can be heard again. */
@Composable
private fun PlaygroundVoice(speech: List<PlaygroundSpeechModel>, state: MagpiePlaygroundState, actions: MagpiePlaygroundActions?) {
    HandbookPart(stringResource(Res.string.magpie_playground_voice_title), Modifier.widthIn(max = 560.dp), line = stringResource(Res.string.magpie_playground_voice_hint)) {
        if (speech.isEmpty()) HandbookWords(stringResource(Res.string.magpie_playground_no_speech)) else PlaygroundSpeak(speech, state, actions)
    }
}

@Composable
private fun PlaygroundSpeak(speech: List<PlaygroundSpeechModel>, state: MagpiePlaygroundState, actions: MagpiePlaygroundActions?) {
    val scope = rememberCoroutineScope()
    val model = speech.firstOrNull { it.id == state.speechModel }
    val words = state.speechText.text.toString()
    val noAudio = stringResource(Res.string.magpie_playground_no_audio_fallback)
    val ready = model != null && words.isNotBlank() && words.length <= Playground.SPEECH_MAX && !state.speaking && actions != null
    val speak: () -> Unit = speak@{
        if (!ready || model == null || actions == null) return@speak
        val body = Playground.speechBody(model.id, state.voice.text.toString(), words)
        state.speaking = true
        state.speechError = null
        scope.launch {
            try {
                when (val result = actions.speech(body)) {
                    is ApiResult.Success -> {
                        val spoken = result.value.decodeMagpie<PlaygroundSpeechReply>()
                        val audio = spoken.audioBytes()
                        if (audio == null) {
                            state.speechError = result.value.magpieErrors.joinToString("\n").ifBlank { noAudio }
                        } else {
                            val clip = MagpiePlaygroundClip(model.id, audio, spoken.mime, spoken.bytes.takeIf { it > 0 } ?: audio.size.toLong(), spoken.ms, playgroundNow())
                            state.clip = clip
                            playgroundPlay(state, actions, clip)
                        }
                    }
                    else -> state.speechError = result.errorMessage ?: noAudio
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.speechError = e.message ?: noAudio
            } finally {
                state.speaking = false
            }
        }
    }
    val speechModel = stringResource(Res.string.magpie_playground_speech_model)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(horizontal = HandbookInset)) {
            Text(speechModel, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            HandbookPick<PlaygroundSpeechModel?>(
                speech, model, { state.speechModel = it?.id }, { playgroundVoiceName(it) },
                spoken = stringResource(Res.string.magpie_models_day_requests, speechModel, playgroundVoiceName(model)),
                icon = Glyphs.AudioLines,
                end = Glyphs.ChevronDown,
                atStart = true,
            )
        }
        TextField(state.voice, Modifier.fillMaxWidth(), label = stringResource(Res.string.magpie_playground_voice), placeholder = Playground.VOICES.first())
        MagpieChoices(Playground.VOICES, state.voice.text.toString(), { state.voice.setTextAndPlaceCursorAtEnd(it) }, { it })
        TextField(
            state.speechText,
            Modifier.fillMaxWidth(),
            label = stringResource(Res.string.magpie_playground_speak_text),
            placeholder = stringResource(Res.string.magpie_playground_speak_placeholder),
            supportingText = listOf(
                stringResource(Res.string.magpie_playground_speech_count, words.length, Playground.SPEECH_MAX),
                stringResource(if (model?.free == true) Res.string.magpie_playground_free_provider else Res.string.magpie_playground_billed),
            ).joinToString(", "),
            error = if (words.length > Playground.SPEECH_MAX) stringResource(Res.string.magpie_playground_too_long, Playground.SPEECH_MAX) else null,
            singleLine = false,
            maxLines = 4,
        )
        Button(
            when {
                state.speaking -> stringResource(Res.string.magpie_playground_speaking)
                model?.free == true -> stringResource(Res.string.moon_magpieb_play_speak_free)
                else -> stringResource(Res.string.magpie_playground_speak)
            },
            onClick = speak,
            modifier = Modifier.fillMaxWidth().padding(horizontal = HandbookInset),
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Large,
            enabled = ready,
            loading = state.speaking,
            leadingIcon = Glyphs.Volume2,
        )
        state.speechError?.let { MagpieNotice(stringResource(Res.string.magpie_playground_no_audio, it), MagpieTone.Bad) }
        state.clip?.let { clip ->
            HandbookRow(
                stringResource(if (state.playing) Res.string.magpie_playground_playing else Res.string.magpie_playground_play_again),
                line = listOfNotNull(clip.model, clip.ms?.let { magpieDuration(it) }, magpieBytes(clip.size)).joinToString(", "),
                onClick = if (actions == null) null else ({ if (!state.playing) scope.launch { playgroundPlay(state, actions, clip) } }),
                mark = { HandbookMark(if (state.playing) Glyphs.Volume2 else Glyphs.Play) },
            )
        }
    }
}

private fun playgroundNow(): Long = Clock.System.now().toEpochMilliseconds()

private suspend fun playgroundPlay(state: MagpiePlaygroundState, actions: MagpiePlaygroundActions, clip: MagpiePlaygroundClip) {
    state.playing = true
    try {
        actions.play(clip)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        state.speechError = e.message ?: e::class.simpleName.orEmpty()
    } finally {
        state.playing = false
    }
}
