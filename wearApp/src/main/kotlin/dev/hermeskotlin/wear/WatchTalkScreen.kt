package dev.hermeskotlin.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import dev.hermeskotlin.wearlink.ReplyPhase
import kotlinx.coroutines.flow.StateFlow

/** What stands in the middle of the talk page, chosen from what goes on ([talkMiddle]). */
internal sealed interface TalkMiddle {
    /**
     * Nothing goes on: the chat's own name, or for one that isn't begun ([title] null) the question it opens with. [line]
     * is what there is to know, in [ink].
     */
    data class Cover(val title: String?, val line: WatchLine? = null, val ink: Color = InkQuiet) : TalkMiddle

    /**
     * Something is said or under way: [words] in the serif, and one quiet [line] under them. They are the user's own when
     * [asked]; a [notice] is put away by a tap on it.
     */
    data class Words(val words: WatchLine, val line: WatchLine? = null, val asked: Boolean = false, val notice: Boolean = false) : TalkMiddle

    /** An answer, as far as it has come: what was [asked] over the [reply], with [line] between them while it is still at work. */
    data class Answer(val asked: String?, val reply: String, val line: WatchLine? = null) : TalkMiddle
}

/** What the light shows for what goes on. A call that runs has its own page; one that is over says here how it ended. */
internal fun talkMood(mic: Listening, call: WatchCallState?, turn: WatchTurn?, speaking: Boolean): WatchMood = when {
    mic.recording -> WatchMood.Listening
    mic.waiting -> WatchMood.Working
    mic.error != null -> WatchMood.Failed
    call != null -> callMood(call)
    turn != null && turn.running -> if (turn.update.phase == ReplyPhase.WaitingOnPhone) WatchMood.Waiting else WatchMood.Working
    speaking -> WatchMood.Speaking
    turn != null && turn.update.phase == ReplyPhase.Failed -> WatchMood.Failed
    else -> WatchMood.Idle
}

/** What the page says for what goes on, the newest first: the microphone, a call that ended, the turn. At rest, its [cover]. */
internal fun talkMiddle(mic: Listening, call: WatchCallState?, turn: WatchTurn?, speaking: Boolean, cover: TalkMiddle.Cover): TalkMiddle {
    val chat = cover.title?.let(WatchLine::Raw) ?: WatchLine.Res(R.string.wear_history_assistant)
    return when {
        mic.recording -> TalkMiddle.Words(WatchLine.Res(R.string.wear_listening), chat)
        mic.waiting -> TalkMiddle.Words(WatchLine.Res(R.string.wear_checking_phone), chat)
        mic.error != null -> TalkMiddle.Words(mic.error, notice = true)
        call != null -> TalkMiddle.Words(callCaption(call), chat)
        turn != null -> turnMiddle(turn, speaking, chat)
        speaking -> TalkMiddle.Words(WatchLine.Res(R.string.wear_now_speaking), WatchLine.Res(R.string.wear_tap_to_stop))
        else -> cover
    }
}

private fun turnMiddle(turn: WatchTurn, speaking: Boolean, chat: WatchLine): TalkMiddle {
    val update = turn.update
    val said = turn.said?.takeIf { it.isNotBlank() }
    val doing = when {
        turn.running -> activityLine(update.phase, update.activity)
        speaking -> WatchLine.Res(R.string.wear_now_speaking)
        else -> null
    }
    val error = update.error?.let(WatchLine::Raw) ?: WatchLine.Res(R.string.wear_something_wrong)
    return when {
        update.text.isNotBlank() -> TalkMiddle.Answer(said, update.text, if (update.phase == ReplyPhase.Failed) error else doing)
        update.phase == ReplyPhase.Failed -> TalkMiddle.Words(error, said?.let { WatchLine.Res(R.string.wear_said, listOf(it)) } ?: chat)
        said != null -> TalkMiddle.Words(WatchLine.Raw(said), doing, asked = true)
        doing != null -> TalkMiddle.Words(doing, chat)
        // Stopped before anything was written down.
        else -> TalkMiddle.Words(chat)
    }
}

/**
 * What the app shows the talk page for, wherever it is open: a name for what is being said or done, another one for each
 * new thing (a turn's is its ask's id), and null while nothing goes on.
 */
internal fun talkNow(call: WatchCallState?, turn: WatchTurn?, mic: Listening): String? = when {
    call != null && call.active -> "call " + call.id
    mic.recording || mic.waiting -> "recording"
    mic.error != null -> "not recording"
    turn != null && turn.running -> turn.askId
    else -> null
}

/** The key that starts talking: a call where the gateway talks live and the watch wants it, else one spoken request. [after] is read out after it. */
@Composable
internal fun talkKey(live: Boolean, after: String = "", onClick: () -> Unit): FootKey =
    FootKey(R.drawable.ic_wave, stringResource(if (live) R.string.wear_talk_live else R.string.wear_talk_to_hermes) + after, lit = true, onClick)

/** What there is to know of [chat]: its model, and how full its context is. Null until a turn there has told. */
@Composable
internal fun chatFacts(chat: WatchChatChoice): String? {
    val model = chat.model?.takeIf { it.isNotBlank() }
    // Worded to follow something; alone, it opens the line.
    val full = chat.contextPercent?.let { stringResource(R.string.wear_context_full, it) }
    return when {
        full == null -> model
        model == null -> full.trimStart(',', '，', ' ').replaceFirstChar { it.titlecase() }
        else -> model + full
    }
}

/**
 * The page one talks on, in the chat the watch talks in: at rest its name, then what is said and what comes back, over the
 * light on the Moon's edge that tells the state. A call that runs takes the page whole ([CallScreen]).
 */
@Composable
internal fun WatchTalkScreen(
    link: WatchLink,
    store: WatchStore,
    speech: SpeechOut,
    listening: StateFlow<Listening>,
    onMic: () -> Unit,
    onFinishRecording: () -> Unit,
    onDropRecording: () -> Unit,
    onDismissListeningError: () -> Unit,
    onChats: () -> Unit,
    onHistory: () -> Unit,
    onPrompts: () -> Unit,
) {
    val context = LocalContext.current
    val turn by link.turn.collectAsState()
    val phone by link.phone.collectAsState()
    val chat by store.chat.collectAsState()
    val callState by link.call.collectAsState()
    val speaking by speech.speaking.collectAsState()
    val replyPlaying by speech.sounding.collectAsState()
    val mic by listening.collectAsState()
    val live by store.live.collectAsState()
    val liveVoice by link.liveVoice.collectAsState()
    val quick by remember(context) { WatchTalk5Prefs.of(context) }.settings.collectAsState()
    // Held through a gap in the link (B3-1): its Stop is Cancel.
    val heldTurns by link.heldTurns.collectAsState()
    val listState = rememberTransformingLazyColumnState()
    val current = turn
    val call = callState
    val moving = lightMoves(talkMedia(mic, replyPlaying) + callMedia(call), pageShown())

    // Swiped away, a recording is dropped, as it is when the app goes out of sight: it would go on hearing the room.
    DisposableEffect(Unit) { onDispose { onDropRecording() } }
    // Hardware and gesture starts can arrive while reading the end of a long reply.
    LaunchedEffect(current?.askId) { if (current != null) listState.scrollToItem(0) }
    LaunchedEffect(mic.recording, mic.error) {
        if (mic.recording || mic.error != null) listState.scrollToItem(0)
    }

    val startsNew = chat.id == null && chat.botProfile == null
    val title = chat.title ?: if (startsNew) null else stringResource(R.string.wear_chat)
    if (call != null && call.active) {
        ScreenScaffold(modifier = Modifier.background(WatchNight)) {
            CallScreen(call, callMood(call), moving, title ?: stringResource(R.string.wear_new_chat), onMute = link::toggleMute, onEnd = link::endCall)
        }
        return
    }

    val running = current?.running == true
    val held = current != null && current.askId in heldTurns
    val mood = talkMood(mic, call, current, speaking)
    val facts = chatFacts(chat)
    val problem = if (phone == PhoneState.NotConnected) R.string.wear_reconnect_phone else phoneProblem(phone)
    val cover = when {
        problem != null -> TalkMiddle.Cover(title, WatchLine.Res(problem))
        facts != null -> TalkMiddle.Cover(title, WatchLine.Raw(facts), contextInk((chat.contextPercent ?: 0) / 100f))
        startsNew -> TalkMiddle.Cover(title)
        else -> TalkMiddle.Cover(title, WatchLine.Res(R.string.wear_tap_to_talk))
    }
    val afterKey = chat.contextPercent?.let { stringResource(R.string.wear_context_full, it) }.orEmpty()
    LunaTalkView(
        mood = mood,
        middle = talkMiddle(mic, call, current, speaking, cover),
        key = when {
            mic.recording -> FootKey(R.drawable.ic_check, stringResource(R.string.wear_done_talking) + afterKey, lit = true, onFinishRecording)
            held -> FootKey(R.drawable.ic_close, stringResource(R.string.port5_t5_cancel) + afterKey, lit = false, link::stop)
            running || speaking -> FootKey(R.drawable.ic_stop, stringResource(R.string.wear_stop) + afterKey, lit = false, link::stop)
            else -> talkKey(live && liveVoice, afterKey, onMic)
        },
        onChats = onChats,
        onNotice = onDismissListeningError,
        level = mic.level,
        moving = moving,
        // Not while it records: leaving the page would drop the recording.
        onHistory = onHistory.takeIf { !startsNew && !mic.recording && !mic.waiting },
        // At rest, with prompts picked on the phone: the way to them (B1-8).
        onPrompts = onPrompts.takeIf { quick.prompts.isNotEmpty() && call == null && current == null && !mic.recording },
        phoneMic = if (wear3PhoneMicOn() && !mic.recording) { { Wear3PhoneMic(link) } } else null,
        listState = listState,
    )
}

/**
 * The talk page from plain values: its [middle] between the clock and the Moon's edge, lit for [mood], with the page's one
 * [key] on it. What else can be done here lies below, a turn of the crown away. While an answer is read the edge sets, and
 * is back at its end; a key that stops something stays.
 */
@Composable
internal fun LunaTalkView(
    mood: WatchMood,
    middle: TalkMiddle,
    key: FootKey,
    onChats: () -> Unit,
    onNotice: () -> Unit,
    level: Float = 0f,
    moving: Boolean = false,
    onHistory: (() -> Unit)? = null,
    onPrompts: (() -> Unit)? = null,
    phoneMic: (@Composable () -> Unit)? = null,
    listState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
) {
    LunaWatchList(
        listState,
        foot = talkFoot(middle, key, mood, level, moving),
        // What stands in the middle has the whole page to itself, to the last pixel.
        spacing = 0.dp,
        behind = if (talkMoonRises(middle)) { { MoonRise(listState) } } else null,
    ) {
        item(key = "middle") { TalkMiddleWords(middle, mood, onChats, onNotice) }
        if (onHistory != null) item(key = "history") { TalkLink(stringResource(R.string.wear_history_view), onHistory) }
        if (onPrompts != null) item(key = "prompts") { TalkLink(stringResource(R.string.port5_qp_open), onPrompts) }
        if (phoneMic != null) item(key = "phone-mic") { phoneMic() }
    }
}

private fun talkFoot(middle: TalkMiddle, key: FootKey, mood: WatchMood, level: Float, moving: Boolean) = WatchFoot(
    key, mood, level, moving,
    near = if (mood == WatchMood.Idle || mood == WatchMood.Failed) 0f else 1f,
    stays = middle !is TalkMiddle.Answer || !key.lit,
)

/** Whether the Moon has the room to rise under a chat not begun: larger type needs all of it for the words. */
@Composable
private fun talkMoonRises(middle: TalkMiddle): Boolean =
    middle is TalkMiddle.Cover && middle.title == null && middle.line == null && moonRises()

@Composable
internal fun moonRises(): Boolean = LocalDensity.current.fontScale <= 1.15f

@Composable
private fun TalkLink(words: String, onClick: () -> Unit) {
    WatchKey(words, onClick, Modifier.fillMaxWidth().padding(horizontal = WatchGutter.onDial, vertical = 2.dp))
}

@Composable
private fun TalkMiddleWords(middle: TalkMiddle, mood: WatchMood, onChats: (() -> Unit)?, onNotice: () -> Unit) {
    when (middle) {
        is TalkMiddle.Cover -> TalkCover(middle, onChats)
        is TalkMiddle.Words -> TalkWords(middle, mood, onNotice)
        is TalkMiddle.Answer -> TalkAnswer(middle, mood)
    }
}

/** How a chat begins, wherever it does: the question alone, with the Moon rising under it ([MoonRise]). */
@Composable
internal fun NewChatWords() = TalkCover(TalkMiddle.Cover(title = null), onChats = null)

/** The chat's name as a page of its own; a tap on it leads to the others. */
@Composable
private fun TalkCover(cover: TalkMiddle.Cover, onChats: (() -> Unit)?) {
    val open = stringResource(R.string.wear_open_chats)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = WatchGutter.onDial - RowReach)
            .then(
                if (onChats == null) Modifier
                else Modifier.clip(WatchRowShape).clickable(role = Role.Button, onClickLabel = open, onClick = onChats),
            )
            .heightIn(min = LocalPageRoom.current)
            .padding(horizontal = 7.dp.onDial, vertical = 5.dp.onDial),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, if (talkMoonRises(cover)) Alignment.Top else Alignment.CenterVertically),
    ) {
        Text(
            cover.title ?: stringResource(R.string.moon_watch_new_question),
            Modifier.semantics { heading() },
            style = serif(20, line = 24), textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis,
        )
        cover.line?.let { Text(it.text(), style = sans(13, color = cover.ink, line = 17), textAlign = TextAlign.Center) }
    }
}

/** One thing said, in the middle of the page, and under it what goes on or where it goes to. */
@Composable
private fun TalkWords(middle: TalkMiddle.Words, mood: WatchMood, onNotice: () -> Unit) {
    val line = middle.line?.text()?.takeIf { it.isNotBlank() }
    // What the watch says is read out as it changes, not the user's own words back to them.
    val told = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = WatchGutter.onDial - RowReach)
            .then(if (middle.notice) Modifier.clip(WatchRowShape).clickable(role = Role.Button, onClick = onNotice) else Modifier)
            .heightIn(min = LocalPageRoom.current)
            .padding(horizontal = 6.dp.onDial, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Text(
            middle.words.text(), if (middle.asked) Modifier else told,
            style = serif(18, line = 22), textAlign = TextAlign.Center,
            // A long request stands whole in the chat; a long explanation stands nowhere else.
            maxLines = if (middle.asked) 5 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis,
        )
        if (line != null) {
            // Under the user's words stands what Hermes does about them, in the state's colour; else only the chat's name.
            val ink = if (middle.asked) moodInk(mood) else InkQuiet
            Text(line, if (middle.asked) told else Modifier, style = sans(13, color = ink, line = 17), textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** An answer to read: what was asked as its headline, in the serif, and the reply under it, on one margin. */
@Composable
private fun TalkAnswer(answer: TalkMiddle.Answer, mood: WatchMood) {
    val reply = remember(answer.reply) { readText(answer.reply) }
    val you = stringResource(R.string.wear_history_you)
    val line = answer.line?.text()?.takeIf { it.isNotBlank() }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WatchGutter.onDial).padding(top = 4.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (answer.asked != null) {
            Text(
                answer.asked, Modifier.semantics { contentDescription = "$you: ${answer.asked}" },
                style = serif(17, line = 21), maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
        }
        if (line != null) Text(line, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = sans(13, FontWeight.Medium, moodInk(mood), line = 17))
        Text(reply, style = sans(15, line = 21))
    }
}

/**
 * The assistant's page, when Android calls Luna through the assistant role: the talk page, and nothing else. The app keeps
 * the chats and the settings; this one is a glance over the watch face, so it closes when the user swipes it away. Without
 * [showsLast] (a locked watch) it shows no turn it didn't ask itself, and never a chat's name: the session window is shown
 * over the lock screen.
 */
@Composable
fun AssistPanel(
    link: WatchLink,
    store: WatchStore,
    speech: SpeechOut,
    listening: Listening,
    showsLast: Boolean,
    onKey: () -> Unit,
    onNotice: () -> Unit,
) {
    val accent by store.accent.collectAsState()
    val lastTurn by link.turn.collectAsState()
    val turn = lastTurn.takeIf { showsLast }
    val phone by link.phone.collectAsState()
    val chat by store.chat.collectAsState()
    val speaking by speech.speaking.collectAsState()
    val replyPlaying by speech.sounding.collectAsState()
    LunaWatchTheme(accent) {
        val problem = if (phone == PhoneState.NotConnected) R.string.wear_reconnect_phone else phoneProblem(phone)
        val mood = talkMood(listening, call = null, turn, speaking)
        val middle = talkMiddle(listening, call = null, turn, speaking, TalkMiddle.Cover(title = null, line = problem?.let { WatchLine.Res(it) }))
        val afterKey = chat.contextPercent?.takeIf { showsLast }?.let { stringResource(R.string.wear_context_full, it) }.orEmpty()
        val key = when {
            listening.recording -> FootKey(R.drawable.ic_check, stringResource(R.string.wear_done_talking) + afterKey, lit = true, onKey)
            listening.waiting -> FootKey(R.drawable.ic_close, stringResource(R.string.wear_cancel) + afterKey, lit = false, onKey)
            else -> talkKey(live = false, afterKey, onKey)
        }
        val foot = talkFoot(middle, key, mood, listening.level, lightMoves(talkMedia(listening, replyPlaying), pageShown()))
        val scroll = rememberScrollState()
        val rises = talkMoonRises(middle)
        WatchPage {
            val top = pageTop()
            val bottom = footRoom(maxHeight, foot.near)
            if (rises) MoonRise(scroll)
            CompositionLocalProvider(LocalPageRoom provides (maxHeight - top - bottom).coerceAtLeast(0.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = top, bottom = bottom)) {
                    TalkMiddleWords(middle, mood, onChats = null, onNotice)
                }
            }
            MoonFoot(foot, scroll, veil = !rises || scroll.canScrollBackward)
        }
    }
}
