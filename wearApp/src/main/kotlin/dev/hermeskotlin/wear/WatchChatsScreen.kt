package dev.hermeskotlin.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import dev.hermeskotlin.wearlink.ChatList
import dev.hermeskotlin.wearlink.ReplyPhase
import dev.hermeskotlin.wearlink.WatchBot
import dev.hermeskotlin.wearlink.WatchChat
import dev.hermeskotlin.wearlink.WatchRing
import kotlin.math.sqrt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A chat's line in the list: what it is called, the quiet [line] under it, and the small [moon] at its end. */
internal data class ChatLine(val title: String, val line: String?, val moon: MoonState)

/** What goes on in the chat the watch talks in, for its line in the list; null at rest. */
internal fun hereNow(call: WatchCallState?, turn: WatchTurn?, speaking: Boolean): Pair<WatchLine, MoonState>? = when {
    call != null && call.active -> callCaption(call) to MoonState.Working
    turn != null && turn.running -> {
        val waits = turn.update.phase == ReplyPhase.WaitingOnPhone
        activityLine(turn.update.phase, turn.update.activity) to (if (waits) MoonState.NeedsYou else MoonState.Working)
    }
    speaking -> WatchLine.Res(R.string.wear_now_speaking) to MoonState.Working
    else -> null
}

/**
 * The other chats the home names under the one the watch talks in ([current]): the newest, a few of them. One that waits
 * for the user ([waiting]) already stands at the head of the page.
 */
internal fun homeChats(chats: List<WatchChat>, current: String?, waiting: Collection<WatchRing>): List<WatchChat> =
    chats.filter { chat -> chat.id != current && waiting.none { it.chatId == chat.id } }.take(HOME_CHATS)

private const val HOME_CHATS = 3

/**
 * The last words Hermes said in [chat], for its line at rest: its [turn]'s, else the reply the watch has [kept]. That one
 * can be from another chat, so it counts only while this one still has the figures a turn leaves behind, which picking
 * another chat forgets.
 */
internal fun lastSaid(chat: WatchChatChoice, turn: WatchTurn?, kept: String?): String? {
    val words = turn?.update?.text?.takeIf { it.isNotBlank() } ?: kept.takeIf { chat.model != null || chat.contextPercent != null }
    return words?.let(::spokenText)?.takeIf { it.isNotBlank() }
}

/** The app's first page ([LunaHomeView]), from what the watch knows of the phone, its chats and what goes on in them. */
@Composable
internal fun WatchHomeScreen(
    link: WatchLink,
    store: WatchStore,
    speech: SpeechOut,
    ringing: StateFlow<Map<String, WatchRing>>,
    onRing: (WatchRing) -> Unit,
    /** Talks, on the talk page. */
    onTalk: () -> Unit,
    /** The talk page as it is: what goes on there, or a new chat's beginning. */
    onTalkPage: () -> Unit,
    /** The page of the chat just picked. */
    onChatPage: () -> Unit,
    onAllChats: () -> Unit,
    onPrompts: () -> Unit,
    onGateways: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val list by link.chats.collectAsState()
    val phone by link.phone.collectAsState()
    val chat by store.chat.collectAsState()
    val turn by link.turn.collectAsState()
    // A call's level changes many times a second, its line in the list doesn't.
    val call by remember(link) { link.call.map { it?.copy(level = 0f, speaking = false) }.distinctUntilChanged() }.collectAsState(null)
    val speaking by speech.speaking.collectAsState()
    val rings by ringing.collectAsState()
    val live by store.live.collectAsState()
    val liveVoice by link.liveVoice.collectAsState()
    val quick by remember(context) { WatchTalk5Prefs.of(context) }.settings.collectAsState()

    val chats = list
    val current = turn
    val waiting = rings.values.toList()
    val now = hereNow(call, current, speaking)
    val startsNew = chat.id == null && chat.botProfile == null
    val said = remember(chat, current) { lastSaid(chat, current, store.lastReply) }
    val age = chats?.chats?.firstOrNull { it.id == chat.id }?.let { ago(it.activityAt) }?.text()
    // One that rings already stands at the head of the page, in copper.
    val here = if (startsNew && now == null || waiting.any { it.chatId == chat.id }) null else ChatLine(
        title = chat.title ?: stringResource(if (startsNew) R.string.wear_new_chat else R.string.wear_chat),
        line = now?.first?.text() ?: said ?: age,
        moon = now?.second ?: MoonState.Lit,
    )
    val problem = chats?.error ?: phoneProblem(phone)?.let { stringResource(it) }
    val listState = rememberTransformingLazyColumnState()
    // Both come in at the head of the page, and a list keeps what it shows where it is: the page goes there itself.
    LaunchedEffect(waiting.lastOrNull()?.requestId, problem) {
        if (waiting.isNotEmpty() || problem != null) listState.scrollToItem(0)
    }
    LunaHomeView(
        waiting = waiting,
        here = here,
        startsNew = startsNew,
        others = when {
            chats != null -> homeChats(chats.chats, chat.id.takeIf { chat.botProfile == null }, waiting)
            problem != null -> emptyList()
            else -> null
        },
        problem = problem,
        // While something goes on the key leads to it: its Stop is there, and a call is there already.
        key = talkKey(live && liveVoice, onClick = if (now == null) onTalk else onTalkPage),
        onRing = onRing,
        onHere = { if (now != null || current != null || startsNew) onTalkPage() else onChatPage() },
        onNewChat = {
            link.newChat()
            onTalkPage()
        },
        onChat = {
            link.pickChat(it)
            onChatPage()
        },
        onAllChats = onAllChats,
        onSettings = onSettings,
        onRetry = link::refreshChats,
        onPrompts = onPrompts.takeIf { quick.prompts.isNotEmpty() },
        phoneMic = if (wear3PhoneMicOn()) { { Wear3PhoneMic(link) } } else null,
        gatewayRow = { WatchGatewayRow(link, onGateways) },
        listState = listState,
    )
}

/**
 * The watch's home: what waits for the user first and in copper, then the chat the key talks in, lit ([here]), then New chat
 * and a few earlier ones, and at the end the ways to everything else. The key stands on the Moon's edge at the foot,
 * always in reach. Where it [starts a new chat][startsNew], that row is the lit one. [others] is null while the chats are
 * on their way; with none of them yet the page opens as a chat just begun does.
 */
@Composable
internal fun LunaHomeView(
    waiting: List<WatchRing>,
    here: ChatLine?,
    startsNew: Boolean,
    others: List<WatchChat>?,
    key: FootKey,
    onRing: (WatchRing) -> Unit,
    onHere: () -> Unit,
    onNewChat: () -> Unit,
    onChat: (WatchChat) -> Unit,
    onAllChats: () -> Unit,
    onSettings: () -> Unit,
    onRetry: () -> Unit,
    problem: String? = null,
    onPrompts: (() -> Unit)? = null,
    phoneMic: (@Composable () -> Unit)? = null,
    gatewayRow: (@Composable () -> Unit)? = null,
    listState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
    nowMillis: Long = System.currentTimeMillis(),
) {
    val nothingYet = startsNew && here == null && waiting.isEmpty() && problem == null && others?.isEmpty() == true
    LunaWatchList(
        listState,
        foot = WatchFoot(key),
        spacing = 0.dp,
        behind = if (nothingYet && moonRises()) { { MoonRise(listState) } } else null,
    ) {
        if (nothingYet) item(key = "first") { NewChatWords() }
        if (problem != null) item(key = "problem") { WatchNotice(problem, onRetry) }
        waiting.forEach { ring ->
            item(key = "ring:${ring.requestId}") {
                WatchRow(
                    ring.title, { onRing(ring) }, line = stringResource(ringReason(ring.approval, ring.agent)), lineInk = Eclipse,
                    end = { StateMoon(MoonState.NeedsYou) },
                )
            }
        }
        if (here != null) item(key = "here") {
            WatchRow(
                here.title, onHere, line = here.line, picked = true,
                lineInk = if (here.moon == MoonState.NeedsYou) Eclipse else InkQuiet,
                // Its last words are there to know it by; they stand whole on its page.
                lineMost = if (here.moon == MoonState.Lit) 1 else 2,
                end = { StateMoon(here.moon) },
            )
        }
        if (!nothingYet) item(key = "new") {
            val picked = startsNew && here == null
            WatchRow(
                stringResource(R.string.wear_new_chat), onNewChat, picked = picked,
                end = { if (picked) StateMoon(MoonState.Lit) else RowSign(R.drawable.ic_plus) },
            )
        }
        if (others == null) {
            item(key = "on its way") { WatchRowOnItsWay(stringResource(R.string.wear_history_loading)) }
            item(key = "on its way too") { WatchRowOnItsWay() }
        } else if (others.isNotEmpty()) {
            item(key = "earlier") { WatchPart(stringResource(R.string.moon_watch_earlier)) }
            others.forEach { chat ->
                item(key = "chat:${chat.id}") { WatchRow(chat.title, { onChat(chat) }, line = ago(chat.activityAt, nowMillis)?.text()) }
            }
        }
        item(key = "all") { WatchRow(stringResource(R.string.moon_watch_chats_and_bots), onAllChats, end = { RowSign(R.drawable.ic_chats) }) }
        if (onPrompts != null) item(key = "prompts") {
            WatchRow(stringResource(R.string.port5_qp_open), onPrompts, end = { RowSign(R.drawable.ic_quotes) })
        }
        if (phoneMic != null) item(key = "phone-mic") { phoneMic() }
        if (gatewayRow != null) item(key = "gateway") { gatewayRow() }
        item(key = "settings") { WatchRow(stringResource(R.string.wear_settings), onSettings, end = { RowSign(R.drawable.ic_settings) }) }
    }
}

/** Every chat the phone sent, and its bots. One picked is what the watch talks in from then on, and its page opens. */
@Composable
internal fun WatchChatsScreen(link: WatchLink, store: WatchStore, onNewChat: () -> Unit, onPicked: () -> Unit) {
    val list by link.chats.collectAsState()
    val chat by store.chat.collectAsState()
    var showBots by rememberSaveable { mutableStateOf(store.chat.value.botProfile != null) }
    val chatsState = rememberTransformingLazyColumnState()
    val botsState = rememberTransformingLazyColumnState()
    LaunchedEffect(Unit) { link.refreshChats() }
    LunaChatsView(
        list = list,
        showBots = showBots,
        onShowBots = { showBots = it },
        pickedChat = chat.id.takeIf { chat.botProfile == null },
        pickedBot = chat.botProfile,
        listState = if (showBots) botsState else chatsState,
        onNewChat = {
            link.newChat()
            onNewChat()
        },
        onRetry = link::refreshChats,
        onPickChat = {
            link.pickChat(it)
            onPicked()
        },
        onPickBot = {
            link.pickBot(it)
            onPicked()
        },
    )
}

/**
 * The chats and the bots, one or the other: their two names stand at the head of the page as its title, the one shown in
 * full ink. A bot has its world, a chat only its name; the one the watch talks in is lit. A null [list] is on its way.
 */
@Composable
internal fun LunaChatsView(
    list: ChatList?,
    showBots: Boolean,
    onShowBots: (Boolean) -> Unit,
    pickedChat: String?,
    pickedBot: String?,
    onNewChat: () -> Unit,
    onRetry: () -> Unit,
    onPickChat: (WatchChat) -> Unit,
    onPickBot: (WatchBot) -> Unit,
    listState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
    nowMillis: Long = System.currentTimeMillis(),
) {
    LunaWatchList(listState, spacing = 0.dp) {
        item(key = "picker") { ChatTabs(showBots, onShowBots) }
        if (!showBots) item(key = "new") {
            WatchRow(stringResource(R.string.wear_new_chat), onNewChat, end = { RowSign(R.drawable.ic_plus) })
        }
        val error = if (showBots) list?.botError else list?.error
        when {
            list == null -> {
                item(key = "on its way") { WatchRowOnItsWay(stringResource(R.string.wear_history_loading)) }
                item(key = "on its way too") { WatchRowOnItsWay() }
            }
            error != null -> item(key = "error") { WatchNotice(error, onRetry) }
            showBots && list.bots.isEmpty() -> item(key = "nothing") { WatchNothing(stringResource(R.string.wear_no_bots)) }
            !showBots && list.chats.isEmpty() -> item(key = "nothing") { WatchNothing(stringResource(R.string.wear_no_chats)) }
            showBots -> list.bots.forEach { row ->
                item(key = "bot:${row.profile}") {
                    val picked = row.profile == pickedBot
                    WatchRow(
                        row.title, { onPickBot(row) }, line = ago(row.activityAt, nowMillis)?.text(), picked = picked,
                        lead = { World(row.profile) }, end = if (picked) { { StateMoon(MoonState.Lit) } } else null,
                    )
                }
            }
            else -> list.chats.forEach { row ->
                item(key = "chat:${row.id}") {
                    val picked = row.id == pickedChat
                    WatchRow(
                        row.title, { onPickChat(row) }, line = ago(row.activityAt, nowMillis)?.text(), picked = picked,
                        end = if (picked) { { StateMoon(MoonState.Lit) } } else null,
                    )
                }
            }
        }
    }
}

/** At the narrowest (top) edge of the picker, stay inside the round screen's chord. */
internal fun chatTabInset(width: Float): Float {
    val top = WatchClockInset.value
    return width / 2 - sqrt(top * (width - top).coerceAtLeast(0f))
}

/** The page's two names, side by side in the serif, with a small light under the one that shows. */
@Composable
private fun ChatTabs(showBots: Boolean, onShowBots: (Boolean) -> Unit) {
    val lit = MaterialTheme.colorScheme.primaryContainer
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = chatTabInset(maxWidth.value).dp)
                .height(IntrinsicSize.Min).selectableGroup(),
        ) {
            listOf(R.string.wear_chats, R.string.wear_bots).forEachIndexed { index, id ->
                val picked = showBots == (index == 1)
                Column(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = WatchTarget.onDial).clip(WatchRowShape)
                        .selectable(selected = picked, role = Role.Tab, onClick = { onShowBots(index == 1) })
                        .padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                ) {
                    Text(stringResource(id), style = serif(18, if (picked) Ink else InkQuiet, line = 22), textAlign = TextAlign.Center)
                    // Always there, so that the two names stay on one line.
                    Box(Modifier.size(4.dp.onDial).background(if (picked) lit else Color.Transparent, CircleShape))
                }
            }
        }
    }
}
