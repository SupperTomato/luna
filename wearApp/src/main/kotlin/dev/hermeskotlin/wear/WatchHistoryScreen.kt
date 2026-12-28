package dev.hermeskotlin.wear

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import dev.hermeskotlin.wearlink.HistoryFailure
import dev.hermeskotlin.wearlink.HistoryMessage

// A reply can be visible inline while its root is on an older page.
internal val HistoryMessage.threadActionRow: Long? get() = replyThreadRow.takeIf { replyThreadRoot == null }

/**
 * Gateway-backed reading with the watch's existing local voice for optional read-aloud. [onTalk] talks in this chat, and
 * [onTalkPage] shows what goes on in it. [onThreadAsk] is given the ask that a reply into a thread became.
 */
@Composable
internal fun WatchHistoryScreen(
    link: WatchLink,
    store: WatchStore,
    speech: SpeechOut,
    onTalk: () -> Unit,
    onTalkPage: () -> Unit,
    onThreadAsk: (String) -> Unit,
) {
    val page by link.history.collectAsState()
    val loading by link.historyLoading.collectAsState()
    val chat by store.chat.collectAsState()
    val phone by link.phone.collectAsState()
    val speaking by speech.speaking.collectAsState()
    val replyPlaying by speech.sounding.collectAsState()
    val live by store.live.collectAsState()
    val liveVoice by link.liveVoice.collectAsState()
    val state = rememberTransformingLazyColumnState()
    var refreshOnEntry by rememberSaveable { mutableStateOf(true) }
    var positioned by rememberSaveable(chat.id, chat.botProfile, chat.scope) { mutableStateOf(false) }
    val selectedChat = chat.id.takeIf { chat.botProfile == null }
    var thread by rememberSaveable(selectedChat, chat.botProfile, chat.scope) { mutableStateOf<Long?>(null) }
    var draft by rememberSaveable(thread) { mutableStateOf("") }
    var pendingAsk by rememberSaveable(selectedChat, chat.botProfile, chat.scope) { mutableStateOf<String?>(null) }
    var pendingRoot by rememberSaveable(selectedChat, chat.botProfile, chat.scope) { mutableStateOf<Long?>(null) }
    var replyError by rememberSaveable(thread) { mutableStateOf<String?>(null) }
    val threadChanged = stringResource(R.string.wear_history_transcript_changed)
    val turn by link.turn.collectAsState()
    BackHandler(enabled = thread != null) { thread = null }
    DisposableEffect(link, thread) {
        link.showReplyThread(thread)
        onDispose { link.showReplyThread(null) }
    }
    LaunchedEffect(turn?.running, turn?.askId) {
        // The saved draft and pending ID can outlive the in-memory turn after process death.
        if (pendingAsk != null && pendingAsk != link.turn.value?.askId) {
            pendingAsk = null
            pendingRoot = null
            return@LaunchedEffect
        }
        val completed = turn?.takeIf { !it.running && it.askId == pendingAsk } ?: return@LaunchedEffect
        val done = completed.update.phase == dev.hermeskotlin.wearlink.ReplyPhase.Done
        if (thread == pendingRoot) {
            replyError = completed.update.error
            if (done && draft.trim() == completed.asked) draft = ""
        }
        pendingAsk = null
        pendingRoot = null
        if (done) link.readHistory(replacePending = true)
    }
    // Short pieces stay scrollable within the narrow middle of a round display, even for a very long answer.
    val pieces = remember(page?.messages, thread) {
        val messages = page?.messages.orEmpty()
        val shown = thread?.let { root -> messages.filter { it.replyThreadRow == root || it.replyThreadRoot == root } }
            ?: messages.filter { row -> row.replyThreadRoot == null || messages.none { it.replyThreadRow == row.replyThreadRoot } }
        shown.flatMap { message ->
            val parts = historyTextParts(message.text)
            parts.mapIndexed { index, text ->
                HistoryPiece("${message.id}:$index", message.role, text,
                    message.text.takeIf { message.role == "assistant" && index == parts.lastIndex },
                    message.threadActionRow.takeIf { index == parts.lastIndex }, message.replyThreadCount)
            }
        }
    }
    LaunchedEffect(chat.id, chat.botProfile, chat.scope, phone == PhoneState.Ready) {
        if (phone == PhoneState.Ready) {
            link.loadHistory(onEntry = refreshOnEntry)
            refreshOnEntry = false
        }
    }
    LaunchedEffect(page?.request?.requestId, pieces.size, loading, refreshOnEntry) {
        if (!refreshOnEntry && !positioned && !link.historyLoading.value && pieces.isNotEmpty()) {
            // The end of the page: before it come its top, the title, the way to older messages and the pieces.
            state.scrollToItem(pieces.size + 3)
            positioned = true
        }
    }
    LaunchedEffect(state, positioned) {
        snapshotFlow {
            if (positioned && state.isScrollInProgress && state.lastScrolledBackward && state.anchorItemIndex <= 2 &&
                !loading && page?.error == null) page?.nextOffset else null
        }.collect { if (it != null) link.readHistory(older = true) }
    }
    // A bot answers under its own name (the title its pick saved); an ordinary chat is Hermes.
    val replier = chat.botProfile?.let { chat.title ?: it } ?: stringResource(R.string.wear_history_assistant)
    val error = page?.failure?.let { stringResource(it.messageRes()) } ?: page?.error
    val empty = if (page == null) {
        if (phone == PhoneState.Ready) stringResource(R.string.wear_history_prompt) else stringResource(R.string.wear_phone_not_connected_detail)
    } else if (page?.nextOffset != null) stringResource(R.string.wear_history_empty_page) else stringResource(R.string.wear_history_empty)
    val busy = turn?.running == true
    // Read aloud starts here, so it stops here; a turn at work is stopped where it shows.
    val key = if (speaking) FootKey(R.drawable.ic_stop, stringResource(R.string.wear_stop), lit = false, link::stop)
        else talkKey(live && liveVoice, onClick = if (busy) onTalkPage else onTalk)
    LunaHistoryView(
        title = chat.title ?: stringResource(R.string.wear_history_title),
        replier = replier,
        facts = chatFacts(chat),
        pieces = pieces,
        loading = loading,
        error = error,
        empty = empty,
        canLoadOlder = page?.nextOffset != null,
        state = state,
        onOlder = { link.readHistory(older = true) },
        onRefresh = { positioned = false; link.readHistory() },
        onRead = { id, text -> speech.say("history:$id", spokenText(text)) },
        // A thread is written in; its page needs the room of the key that talks to the whole chat.
        foot = if (thread != null) null else WatchFoot(
            key,
            mood = if (speaking) WatchMood.Speaking else if (busy) WatchMood.Working else WatchMood.Idle,
            moving = lightMoves(WatchMedia(playing = replyPlaying), pageShown()),
            stays = speaking,
        ),
        inThread = thread != null,
        onOpenThread = if (chat.botProfile != null) { root: Long -> thread = root } else null,
        threadComposer = if (thread == null) null else {
            {
                ThreadComposer(
                    draft = draft,
                    onDraft = { draft = it },
                    error = replyError,
                    canSend = draft.isNotBlank() && pendingAsk == null && phone == PhoneState.Ready && turn?.running != true,
                    onSend = send@{
                        val root = thread ?: return@send
                        if (draft.isBlank() || pendingAsk != null || phone != PhoneState.Ready || turn?.running == true) return@send
                        pendingAsk = link.replyInThread(root, draft)?.also(onThreadAsk)
                        pendingRoot = root.takeIf { pendingAsk != null }
                        replyError = threadChanged.takeIf { pendingAsk == null }
                    },
                    onBack = { thread = null },
                )
            }
        },
    )
}

/** Where a reply to a thread is written: a recessed line, the key that sends it, and the way back to the chat. */
@Composable
private fun ThreadComposer(draft: String, onDraft: (String) -> Unit, error: String?, canSend: Boolean, onSend: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = WatchGutter.onDial - RowReach).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (error != null) WatchQuiet(error, Danger)
        val label = stringResource(R.string.wear_reply_in_thread)
        BasicTextField(
            draft, onDraft,
            textStyle = sans(14, line = 19),
            modifier = Modifier.fillMaxWidth().heightIn(min = WatchTarget.onDial).clip(WatchKeyShape).background(Pane)
                .semantics { contentDescription = label }.padding(horizontal = RowReach, vertical = 8.dp),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (draft.isEmpty()) Text(label, style = sans(14, color = InkQuiet))
                    field()
                }
            },
        )
        WatchKey(stringResource(R.string.wear_reply_send), onSend, Modifier.fillMaxWidth(), look = KeyLook.Lit, enabled = canSend)
        WatchKey(stringResource(R.string.wear_thread_back), onBack, Modifier.fillMaxWidth(), look = KeyLook.Bare)
    }
}

/**
 * A chat read on the watch, set as on the phone: its name in the serif and who answers in it under that, then each thing
 * you asked as a headline in the serif with the reply under it, all on one margin and none of it in a bubble. It opens at
 * its end, where the Moon's edge stands with the key that talks on ([foot]); while one reads back the edge sets. [empty] is
 * what shows when there's nothing to read.
 */
@Composable
internal fun LunaHistoryView(
    title: String,
    replier: String,
    pieces: List<HistoryPiece>,
    loading: Boolean,
    error: String?,
    empty: String,
    canLoadOlder: Boolean,
    onOlder: () -> Unit,
    onRefresh: () -> Unit,
    onRead: (id: String, text: String) -> Unit,
    state: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
    facts: String? = null,
    foot: WatchFoot? = null,
    inThread: Boolean = false,
    onOpenThread: ((Long) -> Unit)? = null,
    threadComposer: (@Composable () -> Unit)? = null,
) {
    LunaWatchList(state, foot = foot) {
        item(key = "title") {
            WatchHeading(
                if (inThread) stringResource(R.string.wear_reply_thread) else title,
                if (facts == null) replier else stringResource(R.string.moon_watch_facts, replier, facts),
            )
        }
        item(key = "older") {
            // Centred, as the round screen narrows towards its top; what happened reads before Refresh.
            Column(Modifier.fillMaxWidth().padding(horizontal = WatchGutter.onDial), verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (canLoadOlder) WatchKey(stringResource(R.string.wear_history_earlier), onOlder, Modifier.fillMaxWidth(), enabled = !loading)
                if (loading) WatchQuiet(stringResource(R.string.wear_history_loading))
                if (error != null) WatchQuiet(error, Danger)
                if (!loading && pieces.isEmpty() && error == null) WatchQuiet(empty)
                if (!loading) WatchKey(stringResource(R.string.wear_history_refresh), onRefresh, look = KeyLook.Bare)
            }
        }
        pieces.forEach { (id, role, text, readAloud, threadRow, count) ->
            item(key = id) {
                Column(Modifier.fillMaxWidth()) {
                    if (role == "user") {
                        HistoryYou(stringResource(R.string.wear_history_you), text)
                    } else {
                        HistoryReply(replier, text, readAloud?.let { { onRead(id, it) } })
                    }
                    // A Bot Chat reply opens its reply thread (PR #678): Reply in thread, or View (n) once it has one.
                    if (!inThread && threadRow != null && onOpenThread != null) {
                        WatchRow(
                            if (count == 0) stringResource(R.string.wear_reply_in_thread)
                            else stringResource(R.string.wear_view_reply_thread, count),
                            { onOpenThread(threadRow) },
                            end = { RowSign(R.drawable.ic_chats) },
                        )
                    }
                }
            }
        }
        if (threadComposer != null) item(key = "thread-composer") { threadComposer() }
    }
}

/** What you asked: a headline in the serif, with air over it where the last reply ends. */
@Composable
private fun HistoryYou(label: String, text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = WatchGutter.onDial).padding(top = 12.dp, bottom = 2.dp)
            .semantics { contentDescription = "$label: $text" },
        style = serif(17, line = 21),
    )
}

/**
 * Hermes's (or a bot's) reply: plain words, with read-aloud under its last part. Who answers is said to a screen reader
 * each time; on the page its head says so once.
 */
@Composable
private fun HistoryReply(name: String, text: String, onRead: (() -> Unit)?) {
    val words = remember(text) { readText(text) }
    Text(
        words,
        Modifier.fillMaxWidth().padding(horizontal = WatchGutter.onDial, vertical = 2.dp).semantics { contentDescription = "$name: $words" },
        style = sans(15, line = 21),
    )
    if (onRead != null) {
        MoonKey(
            R.drawable.ic_volume, stringResource(R.string.wear_history_read), onRead,
            // The sign's own edge stands on the margin, not the edge of what a finger hits.
            Modifier.padding(start = WatchGutter.onDial - 13.dp.onDial),
            look = KeyLook.Bare,
        )
    }
}

private fun HistoryFailure.messageRes(): Int = when (this) {
    HistoryFailure.SignIn -> R.string.wear_history_sign_in
    HistoryFailure.SelectionChanged -> R.string.wear_history_selection_changed
    HistoryFailure.GatewayUnavailable -> R.string.wear_history_gateway_unavailable
    HistoryFailure.BotUnavailable -> R.string.wear_history_bot_unavailable
    HistoryFailure.NoBotHistory -> R.string.wear_history_no_bot_history
    HistoryFailure.ChooseChat -> R.string.wear_history_choose_chat
    HistoryFailure.ReadFailed -> R.string.wear_history_read_failed
    HistoryFailure.GatewayTimeout -> R.string.wear_history_gateway_timeout
    HistoryFailure.RateLimited -> R.string.wear_history_rate_limited
    HistoryFailure.PageTooLarge -> R.string.wear_history_page_too_large
    HistoryFailure.TranscriptChanged -> R.string.wear_history_transcript_changed
}

internal data class HistoryPiece(
    val id: String, val role: String, val text: String, val readAloud: String?,
    val threadRow: Long? = null, val replyThreadCount: Int = 0,
)

internal fun historyTextParts(text: String): List<String> = buildList {
    var start = 0
    while (start < text.length) {
        var end = minOf(start + 600, text.length)
        // Each part is rendered alone: keep both halves of an emoji or other supplementary character together.
        if (end < text.length && text[end - 1].isHighSurrogate() && text[end].isLowSurrogate()) end--
        add(text.substring(start, end))
        start = end
    }
}
