package dev.hermeskotlin.wear

import android.content.Context
import android.os.SystemClock
import androidx.wear.tiles.TileService
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import dev.hermeskotlin.wearlink.CALL_EVENT_TYPES
import dev.hermeskotlin.wearlink.InOrder
import dev.hermeskotlin.wearlink.CallEnd
import dev.hermeskotlin.wearlink.CallEvents
import dev.hermeskotlin.wearlink.CallPhase
import dev.hermeskotlin.wearlink.CallPicture
import dev.hermeskotlin.wearlink.CallStart
import dev.hermeskotlin.wearlink.CallUpdate
import dev.hermeskotlin.wearlink.ChatList
import dev.hermeskotlin.wearlink.ChatListRequest
import dev.hermeskotlin.wearlink.HistoryRequest
import dev.hermeskotlin.wearlink.HistoryPage
import dev.hermeskotlin.wearlink.HistoryPager
import dev.hermeskotlin.wearlink.shouldLoadHistory
import dev.hermeskotlin.wearlink.PhoneStatus
import dev.hermeskotlin.wearlink.PhoneStatusRequest
import dev.hermeskotlin.wearlink.GatewaySwitch
import dev.hermeskotlin.wearlink.WatchGateway
import dev.hermeskotlin.wearlink.RecordedAsk
import dev.hermeskotlin.wearlink.writeRecordedAsk
import dev.hermeskotlin.wearlink.ReplyPhase
import dev.hermeskotlin.wearlink.ReplySpeech
import dev.hermeskotlin.wearlink.ReplyUpdate
import dev.hermeskotlin.wearlink.RingEnd
import dev.hermeskotlin.wearlink.RingOn
import dev.hermeskotlin.wearlink.WatchRing
import dev.hermeskotlin.wearlink.WatchAsk
import dev.hermeskotlin.wearlink.WatchScope
import dev.hermeskotlin.wearlink.WatchChat
import dev.hermeskotlin.wearlink.WatchBot
import dev.hermeskotlin.wearlink.WatchStop
import dev.hermeskotlin.wearlink.WearJson
import dev.hermeskotlin.wearlink.WearPaths
import dev.hermeskotlin.wearlink.DefaultCallTarget
import dev.hermeskotlin.wearlink.PhoneReplyStart
import dev.hermeskotlin.wearlink.PhoneReplyStop
import dev.hermeskotlin.wearlink.TalkWatch4Paths
import dev.hermeskotlin.wearlink.WakeGrant
import dev.hermeskotlin.wearlink.WatchWakePaths
import dev.hermeskotlin.wearlink.TurnCheck
import dev.hermeskotlin.wearlink.WatchTalk5Paths
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.util.UUID

/** One ask and where its turn stands: [asked] is what was typed or recognized here (null until the phone transcribes). */
data class WatchTurn(val askId: String, val asked: String?, val update: ReplyUpdate) {
    val running: Boolean get() = update.phase != ReplyPhase.Done && update.phase != ReplyPhase.Failed
    val said: String? get() = asked ?: update.heard
}

enum class CallStage {
    /** Opening the microphone and making the offer. */
    Starting,

    /** The phone is getting the voice model's answer, then the call connects. */
    Connecting,
    Live,
    Ended,
}

/**
 * A live voice call and where it stands: [caption] the latest words (the voice's when [captionIsVoice]), [thinking]
 * while Hermes works on a request ([working]: the tool), [speaking] while the voice talks, [level] your voice.
 */
data class WatchCallState(
    val id: String,
    val stage: CallStage,
    val caption: String? = null,
    val captionIsVoice: Boolean = false,
    val thinking: Boolean = false,
    val working: String? = null,
    val error: String? = null,
    val muted: Boolean = false,
    val speaking: Boolean = false,
    val level: Float = 0f,
    /** When it went live, on [android.os.SystemClock.elapsedRealtime], for the time on the call. */
    val liveSince: Long? = null,
    val scope: WatchScope? = null,
    val picture: CallPicture? = null,
    /** The chat called, as the watch knows it when the call starts (its Ongoing Activity names it). */
    val title: String? = null,
    /** The phone's Watch live call silence for this call, in seconds; null never ends it on silence. */
    val silenceSeconds: Int? = null,
    /** Hermes's turn waits on the person's answer, though [thinking]: the silence runs. */
    val waiting: Boolean = false,
) {
    val active: Boolean get() = stage != CallStage.Ended
}

/** How the phone stands, for what the watch can offer. */
enum class PhoneState {
    Unknown,

    /** No phone is connected to the watch. */
    NotConnected,

    /** A phone is connected, but without Luna (or with one too old to answer). */
    NoLuna,

    /** Luna is there, signed in to no gateway. */
    SignedOut,

    /** Luna is signed in, but not connected to its gateway right now; an ask waits for it a little. */
    Reconnecting,

    /** Luna gave up on its gateway (a setting or the server is wrong); asking won't help until that's fixed. */
    Unreachable,

    Ready,
}

/**
 * The watch's side of the companion: it sends what's asked to Luna on the phone, and turns what comes back into
 * [turn], [chats] and [phone]. It lives as long as the app, so updates that arrive with the screen off (through
 * [WatchListenerService]) are there when it's looked at again.
 *
 * In a debug build on a watch with no phone at all (an emulator not paired), [FakePhone] answers instead.
 */
class WatchLink internal constructor(
    private val context: Context,
    private val store: WatchStore,
    private val speech: SpeechOut,
    private val scope: CoroutineScope,
    private val rings: WatchRings,
    private val transport: WatchPhoneTransport = WearPhoneTransport(context),
) {
    private val channels by lazy { Wearable.getChannelClient(context) }
    /** One of the watch's own lines, in its language, for what the link tells the screen. */
    private fun say(id: Int): String = context.getString(id)
    private val notConnected get() = say(R.string.wear_phone_not_connected_detail)

    private val fake = if (BuildConfig.DEBUG) FakePhone(scope) { path, data -> onMessage(path, data, SAMPLE_PHONE) } else null

    private val _turn = MutableStateFlow<WatchTurn?>(null)
    val turn: StateFlow<WatchTurn?> = _turn.asStateFlow()

    private val _chats = MutableStateFlow<ChatList?>(null)
    val chats: StateFlow<ChatList?> = _chats.asStateFlow()

    private val historyPager = HistoryPager()
    private val _history = MutableStateFlow<HistoryPage?>(null)
    val history: StateFlow<HistoryPage?> = _history.asStateFlow()
    private val _historyLoading = MutableStateFlow(false)
    val historyLoading: StateFlow<Boolean> = _historyLoading.asStateFlow()
    private var historyJob: Job? = null
    private var historySupported = false
    private var historyOperation: String? = null

    private fun clearHistory() {
        historyOperation = null
        historyJob?.cancel()
        historyPager.reset()
        _history.value = null
        _historyLoading.value = false
    }

    private fun matchHistorySelection() {
        val choice = store.chat.value
        if (historyPager.select(choice.scope, choice.id, choice.botProfile)) clearHistory()
    }

    fun loadHistory(onEntry: Boolean) {
        matchHistorySelection()
        if (_history.value.shouldLoadHistory(onEntry)) readHistory(replacePending = onEntry)
    }

    /** Reloads the saved transcript; no ask, call or speech request is sent. */
    fun readHistory(older: Boolean = false, replacePending: Boolean = false) {
        matchHistorySelection()
        if (_historyLoading.value && !replacePending) return
        historyPager.cancelPending()
        historyJob?.cancel()
        val operation = UUID.randomUUID().toString()
        historyOperation = operation
        historyJob = scope.launch(main) {
            _historyLoading.value = true
            try {
                if (!profileChecked && !synchronizeProfile()) {
                    // Say why even before a first page: the screen would otherwise only offer Refresh.
                    val choice = store.chat.value
                    val here = choice.scope ?: store.phoneScope ?: WatchScope("")
                    _history.value = _history.value?.copy(error = notConnected, failureCode = null)
                        ?: HistoryPage(HistoryRequest("", here, store.phoneScope ?: here, choice.id, choice.botProfile), error = notConnected)
                    return@launch
                }
                val choice = store.chat.value
                val owner = choice.scope ?: return@launch
                val browsing = store.phoneScope ?: return@launch
                val offset = if (older) _history.value?.nextOffset ?: return@launch else 0
                val request = HistoryRequest(UUID.randomUUID().toString(), owner, browsing, choice.id, choice.botProfile, offset)
                historyPager.begin(request)
                _history.value = historyPager.page
                if (!historySupported) {
                    receiveHistory(HistoryPage(request, error = say(R.string.wear_history_update)))
                    return@launch
                }
                val problem = send(WearPaths.HISTORY, WearJson.encode(request)) { historyPager.loading && store.chat.value == choice }
                if (problem != null) receiveHistory(HistoryPage(request, error = problem))
                else {
                    delay(30_000)
                    receiveHistory(HistoryPage(request, error = say(R.string.wear_history_timeout)))
                }
            } finally {
                if (historyOperation == operation) _historyLoading.value = false
            }
        }
    }

    private fun receiveHistory(page: HistoryPage) {
        val choice = store.chat.value
        if (!profileChecked || page.request.scope != choice.scope || page.request.browserScope != store.phoneScope ||
            page.request.botProfile != choice.botProfile || page.request.chatId != choice.id) return
        if (historyPager.accept(page)) {
            _history.value = historyPager.page
            _historyLoading.value = false
        }
    }

    private val _phone = MutableStateFlow(PhoneState.Unknown)
    val phone: StateFlow<PhoneState> = _phone.asStateFlow()

    private val _liveVoice = MutableStateFlow(false)
    @Volatile private var botChats = false

    /** The phone's gateway talks live, so the watch can hold a voice call instead of sending what it heard. */
    val liveVoice: StateFlow<Boolean> = _liveVoice.asStateFlow()

    private val _gateways = MutableStateFlow<List<WatchGateway>>(emptyList())

    /** The phone's saved gateways, to switch between ([switchGateway]); none from an older phone. */
    val gateways: StateFlow<List<WatchGateway>> = _gateways.asStateFlow()

    private val _call = MutableStateFlow<WatchCallState?>(null)
    val call: StateFlow<WatchCallState?> = _call.asStateFlow()

    // The call's state is the main thread's alone: the screen, the phone's messages and the call itself meet there.
    private val main = Dispatchers.Main.immediate
    private var watchCall: WatchCall? = null
    private var callJob: Job? = null
    private var callUpdateSeq = 0
    /** The call on screen speaks the frameless dialect ([CallUpdate.frameless]): its mute is named differently. */
    private var callFrameless = false
    private var callEventsSeq = 0
    private var callSends = InOrder<CallEvents> {}
    private var callSendGap: Job? = null

    private var watchdog: Job? = null
    private var askJob: Job? = null
    private val _profileReset = MutableStateFlow(0L)
    val profileReset: StateFlow<Long> = _profileReset.asStateFlow()
    @Volatile private var phoneNode: String? = store.phoneNode
    private class StatusCheck {
        val id = UUID.randomUUID().toString()
        val waiting = CompletableDeferred<Boolean>()
        var node: String? = null
    }
    private var statusRequest: StatusCheck? = null
    private var latestStatus: String? = null
    private var listRequest: String? = null
    private var profileChecked = false
    private var profileSync = false

    // Discovery selects a candidate before its status reply verifies the pairing.
    private val verifiedPhone: String?
        get() = phoneNode?.takeIf { profileChecked && it == store.phoneNode }

    /**
     * Checks the phone's browsing profile before the watch uses its remembered selection. With [switchTo], the phone
     * moves to that saved gateway first, and the answer is how it stands there.
     */
    suspend fun synchronizeProfile(switchTo: String? = null): Boolean = withContext(main) {
        val selectedPhone = verifiedPhone
        // A tap can outlive the list it came from, including while it waits for another status check.
        fun stillOffered() = switchTo == null || (selectedPhone != null && selectedPhone == verifiedPhone &&
            _gateways.value.any { it.url == switchTo && it.signedIn && !it.inUse })
        if (!stillOffered()) return@withContext false
        statusRequest?.let { pending ->
            val checked = pending.waiting.await()
            if (switchTo == null) return@withContext checked
            if (!stillOffered()) return@withContext false
        }
        val check = StatusCheck()
        statusRequest = check
        latestStatus = check.id
        // Keep profileChecked through a routine refresh: a page already requested may still land.
        scope.launch(main) {
            var sent = false
            try {
                // Discovery and sending can stall too. All callers sharing this check must be released.
                withTimeoutOrNull(20_000) {
                    val path = if (switchTo == null) WearPaths.STATUS else WearPaths.GATEWAY
                    val current = { statusRequest === check && stillOffered() }
                    val problem = reach(path, { statusPacket(check, SAMPLE_PHONE, switchTo) }, current) { node ->
                        transport.send(node, path, statusPacket(check, node, switchTo))
                    }
                    if (problem == null) {
                        sent = true
                        check.waiting.await()
                    }
                }
            } finally {
                if (statusRequest === check) {
                    statusRequest = null
                    if (!check.waiting.isCompleted) unverified(if (sent) PhoneState.NoLuna else PhoneState.NotConnected)
                }
                check.waiting.complete(false)
            }
        }
        check.waiting.await()
    }

    /** Build the request after discovery: never tell a replacement phone the previous phone's gateway or bot. */
    private fun statusPacket(request: StatusCheck, node: String, switchTo: String?): ByteArray {
        // Binding can change the pairing after discovery. Fail the send rather than encode a stale switch.
        if (switchTo != null) check(node == verifiedPhone)
        request.node = node
        val accent = store.accent.value?.revision
        if (switchTo != null) return WearJson.encode(GatewaySwitch(switchTo, request.id, accent))
        if (node != store.phoneNode) {
            unverified(PhoneState.Unknown)
            clearHistory()
            return WearJson.encode(PhoneStatusRequest(requestId = request.id))
        }
        val chat = store.chat.value
        return WearJson.encode(PhoneStatusRequest(chat.botProfile, request.id, chat.scope, accent))
    }

    /** Invalidate outstanding lists, not the stored conversation: the same phone can come back. */
    private fun unverified(state: PhoneState) {
        profileChecked = false
        listRequest = null
        _chats.value = null
        _gateways.value = emptyList()
        _phone.value = state
    }

    private fun resetProfile(next: WatchScope?) {
        clearHistory()
        stop()
        endCall()
        dismissCall()
        watchdog?.cancel()
        _turn.value = null
        _liveVoice.value = false
        _chats.value = null
        listRequest = null
        store.setChat(null, null, scope = next)
        if (store.lastReply != null) {
            store.lastReply = null
            requestLunaTile(context)
        }
        store.phoneScope = next
        store.phoneNode = phoneNode
        _profileReset.value++
    }

    /** The watch's wake phrase claims to the phone, one start per utterance (talkwatch4, WatchWake.kt). */
    private val wakeClaims = WatchWakeClaims { path, data -> send(path, data) }

    /** The keyword model for the wake phrase, asked of the phone while it's picked (watchwake5, WatchKeywordModel.kt). */
    private val keywordModel by lazy { WatchKeywordModelRequests(WatchKeywordModels.of(context).store, { path, data -> send(path, data) }) }

    /** Heard the wake phrase: whether the phone grants this watch the start ([background]: Luna out of view). */
    suspend fun claimWake(background: Boolean): Boolean = withContext(main) { wakeClaims.claim(background) }

    /** The phone node the watch last told what it can play through (talkwatch4). */
    private var reportedOutputTo: String? = null

    /** The ask whose voice was stopped here: its clips still arriving are dropped. */
    @Volatile private var silenced: String? = null

    /** Earbuds gone mid-reply silence it, here and on the phone making its clips; never on the watch's speaker. */
    private val earphones = WatchEarphonesGuard(context, speech.speaking, scope) { quiet() }

    /** The Bot Chat reply thread the history screen shows (PR #678); null for the whole chat. */
    fun showReplyThread(root: Long?) {
        historyPager.openThread = root
    }

    /** Sends [text] into the reply thread under [root] in the bot's chat; the ask's id, or null when it can't go. */
    fun replyInThread(root: Long, text: String): String? {
        if (_turn.value?.running == true) return null
        val page = history.value ?: return null
        val chat = store.chat.value
        if (page.request.scope != chat.scope || page.request.botProfile != chat.botProfile || chat.botProfile == null) return null
        if (page.messages.none { it.threadActionRow == root }) return null
        ask(text, replyThreadRoot = root, threadChatId = page.chatId ?: return null)
        return _turn.value?.askId
    }

    /** The watch's own microphone is in use (its recording, a wake listen): no phone reply is taken meanwhile. */
    @Volatile var micInUse = false

    /** Replies the phone hands the watch to read (talkwatch4, WatchReplyHandoff.kt). */
    private val handoff = WatchReplyHandoff(
        context, speech, scope, send = { path, data -> send(path, data) },
        state = { WatchFree(_turn.value?.running == true, speech.speaking.value, micInUse, _call.value?.active == true) },
        gateway = { store.phoneScope?.gateway }, readAloud = store.speak,
    )

    /**
     * Sends what was said or typed; with [audio] (a recording's file), the phone has the gateway transcribe it first.
     * The file is streamed to the phone and deleted once sent, or once the ask goes no further.
     */
    fun ask(
        text: String?, audio: File? = null, audioType: String? = null,
        replyThreadRoot: Long? = null, threadChatId: String? = null,
    ) {
        // A turn held through a gap before this one isn't sent now (B3-1).
        _turn.value?.askId?.let(turnHold::cancel)
        handoff.stop()
        speech.stop()
        dismissCall()
        val id = UUID.randomUUID().toString()
        val chat = store.chat.value
        val ask = WatchAsk(
            id, text.orEmpty().trim(), threadChatId ?: chat.id, speak = store.speak.value && speech.canPlay(),
            audioType = audioType, botProfile = chat.botProfile, scope = chat.scope, replyThreadRoot = replyThreadRoot,
            earphones = watchEarphonesConnected(context),
        )
        _turn.value = WatchTurn(id, text?.trim(), ReplyUpdate(id, if (audio != null) ReplyPhase.Transcribing else ReplyPhase.Sending, chatId = chat.id, title = chat.title))
        if (chat.botProfile != null && !botChats) {
            audio?.delete()
            return fail(id, say(R.string.wear_update_for_bots))
        }
        val generation = _profileReset.value
        askJob?.cancel()
        if (WatchTalk5Prefs.of(context).settings.value.holdTurns) {
            holdAsk(id, chat, ask, audio, generation)
            return
        }
        askJob = scope.launch(main) {
            if (!synchronizeProfile()) return@launch fail(id, notConnected)
            if (generation != _profileReset.value || _turn.value?.askId != id) return@launch
            if (chat.scope != null && !profileSync) return@launch fail(id, say(R.string.wear_update_for_profiles))
            val bot = chat.botProfile != null
            val sent = if (audio != null) stream(WearPaths.recordingPath(id, bot), ask, audio) { generation == _profileReset.value && profileChecked && _turn.value?.askId == id }
                else send(if (bot) WearPaths.BOT_ASK else WearPaths.ASK, WearJson.encode(ask)) { generation == _profileReset.value && profileChecked && _turn.value?.askId == id }
            if (sent != null) fail(id, sent)
        }.also { job -> if (audio != null) job.invokeOnCompletion { audio.delete() } }
        watchAnswer(id)
    }

    /** No word from the phone within [ANSWER_WITHIN_MS] of sending [id]: Luna isn't there to answer. */
    private fun watchAnswer(id: String) {
        watchdog?.cancel()
        watchdog = scope.launch {
            delay(ANSWER_WITHIN_MS)
            val now = _turn.value
            if (now != null && now.askId == id && now.update.seq == 0 && now.running) {
                _phone.value = PhoneState.NoLuna
                fail(id, NO_LUNA.text(context))
            }
        }
        if (WatchTalk5Prefs.of(context).settings.value.holdTurns) keepChecking(id)
    }

    /** Turns held through a short gap in the link (B3-1, WatchTurnHold.kt). */
    private val turnHold = WatchTurnHold(scope, SystemClock::elapsedRealtime, main)

    /** The ask ids held now, for the screen: "Reconnecting, will send" and Cancel. */
    val heldTurns: StateFlow<Set<String>> get() = turnHold.ids

    private var checkJob: Job? = null

    /**
     * B3-1: [ask] tried now and again through a short gap (no link to the phone, or Luna there reconnecting to its
     * gateway), sent once the phone answers, dropped after a minute. Its recording is deleted once it's done with.
     */
    private fun holdAsk(id: String, chat: WatchChatChoice, ask: WatchAsk, audio: File?, generation: Long) {
        val bot = chat.botProfile != null
        var waited = false
        val chatKey = listOf(chat.scope?.gateway, chat.scope?.profile, chat.botProfile, chat.id).joinToString("|")
        turnHold.hold(id, chatKey, attempt = attempt@{
            val current = { generation == _profileReset.value && _turn.value?.askId == id }
            if (!current()) return@attempt HoldAttempt.Refused(null)
            val reached = synchronizeProfile()
            if (!current()) return@attempt HoldAttempt.Refused(null)
            val result = when {
                !reached && _phone.value == PhoneState.SignedOut -> HoldAttempt.Refused(say(R.string.wear_phone_signed_out))
                !reached || _phone.value == PhoneState.Reconnecting -> HoldAttempt.OutOfReach
                chat.scope != null && !profileSync -> HoldAttempt.Refused(say(R.string.wear_update_for_profiles))
                else -> {
                    val keep = { current() && profileChecked }
                    val problem = if (audio != null) stream(WearPaths.recordingPath(id, bot), ask, audio, keep)
                        else send(if (bot) WearPaths.BOT_ASK else WearPaths.ASK, WearJson.encode(ask), keep)
                    when (problem) {
                        null -> HoldAttempt.Sent
                        notConnected -> HoldAttempt.OutOfReach
                        else -> HoldAttempt.Refused(problem)
                    }
                }
            }
            if (result == HoldAttempt.OutOfReach && !waited) {
                waited = true
                showHeld(id, true)
            }
            result
        }, end = { how, message -> heldEnded(id, how, message, waited) }, release = { audio?.delete() })
    }

    private fun heldEnded(id: String, how: HoldEnd, message: String?, waited: Boolean) {
        when (how) {
            HoldEnd.Sent -> {
                if (waited) {
                    showHeld(id, false)
                    // It went after all: one buzz (as the watch's haptics setting allows).
                    Wear3Haptics.of(context).signal(WatchSignal.Sent)
                }
                watchAnswer(id)
            }
            // A minute without the phone: dropped, with a message (and the failed buzz), so it never runs late.
            HoldEnd.Expired -> {
                fail(id, say(R.string.port5_t5_dropped))
                scope.launch { send(WearPaths.STOP, WearJson.encode(WatchStop(id))) }
            }
            HoldEnd.Refused -> message?.let { fail(id, it) }
            HoldEnd.Cancelled, HoldEnd.Replaced -> Unit
        }
    }

    /** The turn on screen says it waits for the phone ("Reconnecting, will send"), or no longer. */
    private fun showHeld(id: String, on: Boolean) {
        val line = if (on) say(R.string.port5_t5_held) else null
        _turn.update { now -> if (now != null && now.askId == id && now.running) now.copy(update = now.update.copy(activity = line)) else now }
    }

    /**
     * B3-1: a short gap doesn't end a running turn. Heard nothing of for [WatchTurnHold.CHECK_MS], it asks the phone
     * after itself, which tells its last update again: one lost across the gap still lands (matched by ask id).
     */
    private fun keepChecking(id: String) {
        checkJob?.cancel()
        checkJob = scope.launch(main) {
            var seen: Int? = _turn.value?.takeIf { it.askId == id }?.update?.seq
            while (true) {
                delay(WatchTurnHold.CHECK_MS)
                val now = _turn.value?.takeIf { it.askId == id && it.running } ?: break
                if (watchTurnCheckDue(seen, now.update.seq)) send(WatchTalk5Paths.TURN_CHECK, WearJson.encode(TurnCheck(id)))
                seen = now.update.seq
            }
        }
    }

    /** Stops the running turn, and the voice reading a reply. */
    fun stop() {
        askJob?.cancel()
        quiet()
        val now = _turn.value ?: return
        // Cancel on a turn held through a gap (B3-1): it's dropped unsent, and the screen goes back to rest.
        if (turnHold.cancel(now.askId)) {
            _turn.value = null
            return
        }
        if (!now.running) return
        // The phone stops telling once it stops the turn: what came so far stays as the reply.
        _turn.update { it?.takeIf { t -> t.askId == now.askId }?.copy(update = now.update.copy(phase = ReplyPhase.Done, activity = null)) ?: it }
    }

    /**
     * Silences the reply: what plays stops, and clips still on their way are dropped. The phone is told while it
     * may still be making them, so it stops (and lets its connection go).
     */
    fun quiet() {
        // A phone reply read here stops too, and the phone is told.
        handoff.stop()
        speech.stop()
        val now = _turn.value ?: return
        silenced = now.askId
        if (now.running || now.update.speech == ReplySpeech.Coming) {
            scope.launch { send(WearPaths.STOP, WearJson.encode(WatchStop(now.askId))) }
        }
    }

    /**
     * Starts a live voice call in the chat: the watch makes the WebRTC call, the phone gets the voice model's
     * answer and runs the conversation. Needs the microphone permission.
     */
    private var defaultRequest: Pair<String, CompletableDeferred<DefaultCallTarget>>? = null
    private var resolvedDefault: String? = null

    suspend fun resolveDefaultCall(): DefaultCallTarget {
        if (!synchronizeProfile()) return DefaultCallTarget("", error = notConnected)
        if (!profileSync) return DefaultCallTarget("", error = say(R.string.wear_update_for_profiles))
        endCall()
        dismissCall()
        val id = UUID.randomUUID().toString()
        val waiting = CompletableDeferred<DefaultCallTarget>()
        defaultRequest = id to waiting
        return try {
            send(WearPaths.DEFAULT_CALL, WearJson.encode(id))?.let { return DefaultCallTarget(id, error = it) }
            val result = withTimeout(20_000) { waiting.await() }
            val owner = result.scope
            if (result.error == null && (owner == null || owner.gateway != store.phoneScope?.gateway || result.botProfile != null && owner.profile != result.botProfile)) {
                return DefaultCallTarget(id, error = say(R.string.wear_call_target_changed))
            }
            if (result.error == null) {
                store.setChat(result.chatId, result.title, result.botProfile, result.scope)
                matchHistorySelection()
                resolvedDefault = id
            }
            result
        } finally {
            if (defaultRequest?.first == id) defaultRequest = null
        }
    }

    private fun cancelDefault() {
        defaultRequest?.second?.cancel()
        defaultRequest = null
        resolvedDefault = null
    }

    private var pendingScopedRing: String? = null
    private var pendingScopedCall: String? = null

    fun startCall(defaultRequestId: String? = null, ring: WatchRing? = null) {
        if (ring != null && pendingScopedRing != ring.requestId) return
        if (_call.value?.active == true) {
            ring?.let { cancelScopedPickup(it.requestId) }
            return
        }
        quiet()
        val id = UUID.randomUUID().toString()
        callUpdateSeq = 0
        callEventsSeq = 0
        callSends = InOrder { batch -> watchCall?.let { call -> batch.events.forEach(call::send) } }
        _turn.value = null
        val chat = if (ring == null) store.chat.value else WatchChatChoice(ring.chatId, ring.title, scope = ring.scope)
        _call.value = WatchCallState(id, CallStage.Starting, title = chat.title)
        if (ring != null) pendingScopedCall = id
        if (defaultRequestId != null && resolvedDefault != defaultRequestId) return finishCall(id, say(R.string.wear_default_call_target_changed))
        if (defaultRequestId == null && chat.botProfile != null && !botChats) return finishCall(id, say(R.string.wear_update_for_bot_calls))
        // Now, from the tap, while the app is in front: the call goes on out of sight. It stops itself as the call ends.
        CallService.start(context)
        val generation = _profileReset.value
        callJob = scope.launch(main) {
            if (!synchronizeProfile()) return@launch finishCall(id, notConnected)
            if (generation != _profileReset.value || _call.value?.id != id) return@launch
            if (chat.scope != null && !profileSync) return@launch finishCall(id, say(R.string.wear_update_for_profiles))
            if (ring != null) {
                if (chat.scope?.gateway != store.phoneScope?.gateway) return@launch finishCall(id, say(R.string.wear_call_start_failed))
                store.setChat(chat.id, chat.title, scope = chat.scope)
                matchHistorySelection()
            }
            val ringing = launch { ringCall(defaultRequestId) { playCallRingback(context) } }
            val call = WatchCall(context)
            watchCall = call
            callFrameless = false
            // This call's silence, measured here where its audio is.
            val silence = WatchSilence(SystemClock::elapsedRealtime)
            try {
                val offer = call.offer()
                if (generation != _profileReset.value || _call.value?.id != id) return@launch
                val path = when {
                    ring != null -> WearPaths.SCOPED_CALL_START
                    defaultRequestId != null -> WearPaths.DEFAULT_CALL_START
                    chat.botProfile != null -> WearPaths.BOT_CALL_START
                    else -> WearPaths.CALL_START
                }
                val start = CallStart(id, chat.id, offer, chat.botProfile, defaultRequestId, chat.scope, ring?.requestId)
                send(path, WearJson.encode(start)) { generation == _profileReset.value && profileChecked && _call.value?.id == id }?.let { return@launch finishCall(id, it) }
                if (pendingScopedCall == id) {
                    pendingScopedRing = null
                    pendingScopedCall = null
                }
                _call.update { if (it?.id == id && it.stage == CallStage.Starting) it.copy(stage = CallStage.Connecting) else it }
                launch {
                    delay(ANSWER_WITHIN_MS)
                    if (_call.value?.id == id && callUpdateSeq == 0) {
                        _phone.value = PhoneState.NoLuna
                        finishCall(id, NO_LUNA.text(context))
                    }
                }
                launch {
                    while (true) {
                        val speaking = call.speaking()
                        if (speaking) ringing.cancel()
                        _call.update { if (it?.id == id) it.copy(speaking = speaking, level = if (it.muted || speaking) 0f else call.micLevel()) else it }
                        // Silent for the setting: hung up as Hang up does, the reason on the call screen. Once.
                        val now = _call.value?.takeIf { it.id == id }
                        if (silence.sample(now, speaking, call.micLevel(), call.linked())) {
                            val seconds = silence.seconds(now)
                            endCall(context.resources.getQuantityString(R.plurals.live_calls_wear_ended_silence, seconds, seconds))
                        }
                        delay(CALL_POLL_MS)
                    }
                }
                // The phone ends a call it no longer hears from: it's told the watch is still there.
                launch {
                    while (true) {
                        delay(HEARTBEAT_MS)
                        send(WearPaths.CALL_EVENTS, WearJson.encode(CallEvents(id, ++callEventsSeq, emptyList())))
                    }
                }
                forwardEvents(id, call, ringing, silence)
                ringing.cancel()
                // The channel closed. When the phone ended it ("stop" said), its word is on the way; else it dropped.
                delay(DROP_GRACE_MS)
                if (_call.value?.let { it.id == id && it.active } == true) {
                    send(WearPaths.CALL_END, WearJson.encode(CallEnd(id)))
                    finishCall(id, say(R.string.wear_call_dropped))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                finishCall(id, e.message ?: say(R.string.wear_call_start_failed))
            } finally {
                ringing.cancel()
            }
        }
    }

    /**
     * Picks up the ring for [requestId]: the phone stops ringing, and the watch talks in its chat from now on. The
     * call itself is started by the screen that holds it ([startCall]). Null once it's no longer ringing.
     */
    fun answerRing(requestId: String): WatchRing? {
        val ring = rings.stop(requestId) ?: return null
        if (ring.scope != null) {
            pendingScopedRing?.let(::cancelScopedPickup)
            pendingScopedRing = requestId
            reportRingEnd(RingEnd(requestId, answered = true, claiming = true)) { pendingScopedRing == requestId }
        } else {
            store.setChat(ring.chatId, ring.title, scope = store.phoneScope?.let { WatchScope(it.gateway) })
            matchHistorySelection()
            reportRingEnd(RingEnd(requestId, answered = true))
        }
        return ring
    }

    /** Setup stopped before an offer went out: release the reservation even though the watch is silent. */
    fun cancelScopedPickup(requestId: String) {
        if (pendingScopedRing != requestId) return
        pendingScopedRing = null
        pendingScopedCall = null
        reportRingEnd(RingEnd(requestId))
    }

    private fun reportRingEnd(end: RingEnd, current: () -> Boolean = { true }) {
        val message = WearJson.encode(end)
        scope.launch(main) {
            // Retry a failed delivery while the same pickup is current.
            repeat(ANSWER_TRIES) {
                if (!current() || send(WearPaths.RING_END, message, current) == null) return@launch
                delay(ANSWER_AGAIN_MS)
            }
        }
    }

    /** Declines the ring for [requestId]: it stops here and on the phone, where the question waits as a notification. */
    fun declineRing(requestId: String) {
        rings.stop(requestId)
        if (pendingScopedRing == requestId) cancelScopedPickup(requestId)
        else scope.launch { send(WearPaths.RING_END, WearJson.encode(RingEnd(requestId))) }
    }

    /** Hangs up. */
    fun endCall() = endCall(null)

    /** Hangs up; [reason], when it wasn't the person (the call's silence), is what the call screen says. */
    fun endCall(reason: String?) {
        cancelDefault()
        val now = _call.value?.takeIf { it.active } ?: return
        scope.launch { send(WearPaths.CALL_END, WearJson.encode(CallEnd(now.id))) }
        finishCall(now.id, reason)
    }

    /** Turns the microphone off or on in the call, and tells the voice model so it doesn't wait on you. */
    fun toggleMute() {
        val now = _call.value?.takeIf { it.stage == CallStage.Live } ?: return
        val muted = !now.muted
        watchCall?.setMuted(muted)
        watchCall?.send(muteEvent(UUID.randomUUID().toString(), muted, callFrameless))
        _call.update { if (it?.id == now.id) it.copy(muted = muted, level = 0f) else it }
    }

    /** Puts away an ended call, and what went wrong in it. */
    fun dismissCall() {
        _call.update { if (it?.active == false) null else it }
    }

    /** What the voice model sends on the event channel goes to the phone, gathered a moment, the kinds it acts on. */
    private suspend fun forwardEvents(id: String, call: WatchCall, ringing: Job, silence: WatchSilence) {
        while (true) {
            val first = call.events.receiveCatching().getOrNull() ?: return
            silence.event(eventType(first))
            if (endsRingback(eventType(first))) ringing.cancel()
            delay(EVENT_GATHER_MS)
            val batch = mutableListOf(first)
            while (true) batch += call.events.tryReceive().getOrNull()?.also { silence.event(eventType(it)) } ?: break
            if (batch.any { endsRingback(eventType(it)) }) ringing.cancel()
            val wanted = batch.filter { eventType(it) in CALL_EVENT_TYPES }
            if (wanted.isNotEmpty()) send(WearPaths.CALL_EVENTS, WearJson.encode(CallEvents(id, ++callEventsSeq, wanted)))
        }
    }

    private fun finishCall(id: String, error: String?) {
        // Once: a call already over keeps how it ended, not what failed in it after.
        if (_call.value?.let { it.id == id && it.active } != true) return
        if (pendingScopedCall == id) pendingScopedRing?.let(::cancelScopedPickup)
        watchCall?.close()
        watchCall = null
        _call.update { if (it?.id == id) it.copy(stage = CallStage.Ended, picture = null, error = error, speaking = false, level = 0f, thinking = false, working = null) else it }
        // Something went wrong: what the phone can do may have changed (live voice gone, signed out).
        if (error != null) refreshPhone()
        callSendGap?.cancel()
        callJob?.cancel()
        callJob = null
    }

    private fun onCallUpdate(update: CallUpdate) {
        val now = _call.value ?: return
        // Only the call on screen, and never an older update over a newer one.
        if (update.callId != now.id || !now.active || update.seq <= callUpdateSeq) return
        callUpdateSeq = update.seq
        _phone.value = PhoneState.Ready
        update.chatId?.let { store.adoptChat(it, update.title ?: store.chat.value.title, update.scope) }
        matchHistorySelection()
        store.setStats(update.model, update.contextPercent)
        if (update.frameless) callFrameless = true
        if (update.phase == CallPhase.Ended) {
            finishCall(now.id, update.error)
            return
        }
        // The phone repeats it until it hears from the call; the call takes the first.
        update.answerSdp?.let { sdp ->
            scope.launch(main) {
                try {
                    watchCall?.answer(sdp)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Hung up meanwhile: the failure is only the call closing under it.
                    if (_call.value?.let { it.id == now.id && it.active } != true) return@launch
                    send(WearPaths.CALL_END, WearJson.encode(CallEnd(now.id)))
                    finishCall(now.id, e.message ?: say(R.string.wear_call_no_connect))
                }
            }
        }
        _call.update {
            if (it?.id != now.id || !it.active) it
            else it.copy(
                scope = update.scope ?: it.scope,
                stage = if (update.phase == CallPhase.Live) CallStage.Live else it.stage,
                liveSince = it.liveSince ?: SystemClock.elapsedRealtime().takeIf { update.phase == CallPhase.Live },
                caption = update.caption ?: it.caption,
                captionIsVoice = if (update.caption != null) update.captionIsVoice else it.captionIsVoice,
                thinking = update.thinking,
                working = update.working,
                error = update.error,
                silenceSeconds = update.silenceSeconds ?: it.silenceSeconds,
                waiting = update.waiting,
            )
        }
    }

    /** What Luna says to the voice model, in the order it was said, though messages may overtake each other. */
    private fun onCallSend(events: CallEvents) {
        val now = _call.value ?: return
        if (events.callId != now.id || !now.active) return
        val order = callSends
        order.add(events.seq, events)
        if (order.waiting && callSendGap?.isActive != true) callSendGap = scope.launch(main) { order.skipGaps() }
    }

    fun newChat() {
        clearHistory()
        cancelDefault()
        speech.stop()
        // A call talks in its chat: another one hangs it up.
        endCall()
        dismissCall()
        store.setChat(null, null, scope = store.phoneScope.takeIf { profileSync && profileChecked })
        _liveVoice.value = false
        refreshPhone()
        _turn.value = null
    }

    fun pickChat(chat: WatchChat) {
        clearHistory()
        cancelDefault()
        speech.stop()
        if (chat.id != store.chat.value.id || store.chat.value.botProfile != null || _chats.value?.scope != store.chat.value.scope) endCall()
        dismissCall()
        store.setChat(chat.id, chat.title, scope = _chats.value?.scope)
        _liveVoice.value = false
        refreshPhone()
        _turn.value = null
    }

    fun pickBot(bot: WatchBot) {
        clearHistory()
        cancelDefault()
        speech.stop()
        if (bot.profile != store.chat.value.botProfile || _chats.value?.scope?.copy(profile = bot.profile) != store.chat.value.scope) endCall()
        dismissCall()
        store.setChat(null, bot.title, bot.profile, _chats.value?.scope?.copy(profile = bot.profile))
        _liveVoice.value = false
        refreshPhone()
        _turn.value = null
    }

    fun refreshChats() {
        scope.launch(main) {
            if (!profileChecked && !synchronizeProfile()) {
                _chats.value = ChatList(error = notConnected, botError = notConnected)
                return@launch
            }
            val id = UUID.randomUUID().toString()
            listRequest = id
            send(WearPaths.CHATS, WearJson.encode(ChatListRequest(id))) { profileChecked && listRequest == id }?.let {
                if (listRequest == id) {
                    unverified(PhoneState.NotConnected)
                    _chats.value = ChatList(error = it, botError = it)
                }
            }
        }
    }

    fun refreshPhone() {
        scope.launch(main) { synchronizeProfile() }
    }

    /** Moves the phone to its saved gateway [url]; the watch follows once the phone says it has, as when it's moved there. */
    fun switchGateway(url: String) {
        scope.launch(main) { synchronizeProfile(switchTo = url) }
    }

    /** A message from the selected phone, or the debug fake phone. */
    fun onMessage(path: String, data: ByteArray, sourceNode: String? = null) {
        scope.launch(main) {
            if (sourceNode != null && sourceNode != phoneNode) {
                // A response to an old request cannot select its source again, even if it is reachable now.
                if (sourceNode == SAMPLE_PHONE) return@launch
                when (path) {
                    WearPaths.STATUS, WearPaths.CHATS, WearPaths.HISTORY, WearPaths.REPLY -> return@launch
                }
                // None known yet (just updated) or another phone paired since: the reachable phone is taken, and its
                // profile is checked again before the watch's remembered chat is used. A ring then still rings.
                if (sourceNode != phoneNow()) return@launch
                if (phoneNode != sourceNode) {
                    phoneNode = sourceNode
                    unverified(PhoneState.Unknown)
                    clearHistory()
                    transport.bind(sourceNode)
                }
            }
            when (path) {
                WearPaths.PROFILE_CHANGED -> {
                    clearHistory()
                    unverified(PhoneState.Unknown)
                    statusRequest?.waiting?.complete(false)
                    statusRequest = null
                    synchronizeProfile()
                }
                WearPaths.DEFAULT_CALL -> WearJson.decode<DefaultCallTarget>(data)?.let { target ->
                    defaultRequest?.takeIf { it.first == target.requestId }?.second?.complete(target)
                }
                WearPaths.HISTORY -> WearJson.decode<HistoryPage>(data)?.let(::receiveHistory)
                WearPaths.REPLY -> WearJson.decode<ReplyUpdate>(data)?.let(::onReply)
                WearPaths.CHATS -> WearJson.decode<ChatList>(data)?.let {
                    if (!profileChecked) return@let
                    if (profileSync) {
                        if (it.requestId != listRequest) return@let
                        if (it.scope != store.phoneScope) {
                            if (it.scope == null && (it.error != null || it.botError != null)) {
                                _chats.value = it.copy(chats = emptyList(), bots = emptyList())
                            }
                            refreshPhone()
                        } else _chats.value = it
                    } else if (it.requestId == null || it.requestId == listRequest) _chats.value = it
                }
                WearPaths.CALL_UPDATE -> WearJson.decode<CallUpdate>(data)?.let(::onCallUpdate)
                WearPaths.CALL_PICTURE -> if (data.size <= CallPicture.MAX_IMAGE_BYTES * 4 / 3 + 2_048) {
                    WearJson.decode<CallPicture>(data)?.let { picture ->
                        _call.update {
                            if (it?.active == true && picture.canReceiveFor(it.id, it.scope, store.phoneScope?.gateway)
                            ) it.copy(picture = picture) else it
                        }
                    }
                }
                WearPaths.CALL_SEND -> WearJson.decode<CallEvents>(data)?.let(::onCallSend)
                // Not over a call already on: the question is asked there anyway, and it waits on the phone.
                // On a call it doesn't ring over it: the phone, told nothing, rings on and shows its own call here.
                WearPaths.RING, WearPaths.SCOPED_RING -> WearJson.decode<WatchRing>(data)?.let {
                    if ((path == WearPaths.SCOPED_RING) != (it.scope != null)) return@let
                    if (_call.value?.active != true && rings.ring(it)) {
                        scope.launch { send(WearPaths.RING_ON, WearJson.encode(RingOn(it.requestId))) }
                    }
                }
                WearPaths.RING_END -> WearJson.decode<RingEnd>(data)?.let { rings.stop(it.requestId) }
                // A reply the phone would read, offered to the watch, or stopped (talkwatch4).
                TalkWatch4Paths.PHONE_REPLY -> WearJson.decode<PhoneReplyStart>(data)?.let(handoff::onStart)
                TalkWatch4Paths.PHONE_REPLY_STOP -> WearJson.decode<PhoneReplyStop>(data)?.let(handoff::onStop)
                WatchWakePaths.GRANT -> WearJson.decode<WakeGrant>(data)?.let(wakeClaims::answer)
                // Round 3's own messages (the phone mic remote's answers), for their screens.
                dev.hermeskotlin.wearlink.Wear3PttPaths.STATE -> wear3Messages.tryEmit(path to data)
                WearPaths.STATUS -> WearJson.decode<PhoneStatus>(data)?.let { status ->
                    val pending = statusRequest
                    if (pending != null && (pending.node == null || pending.node != phoneNode)) return@let
                    // The phone can push an accent without a request, but only for the paired node.
                    if (status.requestId == null && status.profileSync) {
                        if (store.phoneNode == phoneNode && status.accent?.let(store::setAccent) == true) requestLunaTile(context)
                        return@let
                    }
                    if (status.requestId != null && status.requestId != latestStatus) return@let
                    if (pending == null && (!profileChecked || status.activeScope != store.phoneScope)) return@let
                    // A malformed scoped answer isn't a sign-out. Keep the selection for a later check.
                    if (status.signedIn && status.profileSync && status.activeScope?.gateway.isNullOrBlank()) {
                        unverified(PhoneState.NoLuna)
                        pending?.waiting?.complete(false)
                        return@let
                    }
                    if (status.accent?.let(store::setAccent) == true) requestLunaTile(context)
                    profileSync = status.profileSync
                    val valid = status.signedIn
                    // Let the normal refresh replace a transport error once, not on every status tick.
                    if (valid && !profileChecked && _chats.value?.error != null) _chats.value = null
                    if (valid && (store.phoneNode != phoneNode || store.phoneScope != status.activeScope)) resetProfile(status.activeScope)
                    else if (!valid && (store.phoneScope != null || store.chat.value.id != null || store.chat.value.botProfile != null || store.chat.value.scope != null || store.lastReply != null || _chats.value != null)) resetProfile(null)
                    profileChecked = valid
                    botChats = status.botChats
                    historySupported = status.history
                    _gateways.value = status.gateways.orEmpty()
                    // The wake phrase as the phone sets it; an older phone says nothing, and answers no claim either.
                    // The talk settings; new quick prompts redraw the tile (B1-8).
                    status.talk5?.let { if (WatchTalk5Prefs.of(context).fromPhone(it)) requestLunaTile(context) }
                    status.wake?.let {
                        WatchWakePrefs.of(context).fromPhone(it)
                        // The keyword model asked for, or deleted, as the phone's choice says (watchwake5).
                        scope.launch { runCatching { keywordModel.follow(it) } }
                    }
                    if (status.botProfile == store.chat.value.botProfile && (store.chat.value.scope == null || status.scope == store.chat.value.scope)) status.liveVoice?.let { _liveVoice.value = it }
                    _phone.value = when {
                        !status.signedIn -> PhoneState.SignedOut
                        status.connected -> PhoneState.Ready
                        status.failed -> PhoneState.Unreachable
                        else -> PhoneState.Reconnecting
                    }
                    pending?.waiting?.complete(valid)
                    // What the watch can play a reply through, told to this phone once (then as it changes).
                    if (valid && reportedOutputTo != phoneNode) {
                        reportedOutputTo = phoneNode
                        handoff.report(force = true)
                    }
                    if (valid && _chats.value == null) refreshChats()
                    if (valid && profileSync && store.chat.value.scope != null && status.scope != store.chat.value.scope) {
                        // The reset replaced the conversation whose voice capability was checked.
                        if (statusRequest?.id == status.requestId) statusRequest = null
                        refreshPhone()
                    }
                }
            }
        }
    }

    /** A clip of the reply's voice. */
    fun onSpeech(path: String, bytes: ByteArray, sourceNode: String? = null) {
        if (sourceNode != null && sourceNode != phoneNode) return
        val clip = WearPaths.parseSpeech(path) ?: return
        // A reply the phone handed over (talkwatch4): its own id, never an ask's.
        if (TalkWatch4Paths.isPhoneReply(clip.askId)) {
            scope.launch(main) { if (sourceNode == null || sourceNode == phoneNode) handoff.onClip(clip, bytes) }
            return
        }
        val now = _turn.value ?: return
        // Its voice came here for the watch's earphones, which have gone since: not on the speaker.
        if (now.update.earphonesOnly && !watchEarphonesConnected(context)) return
        if (clip.askId != now.askId || clip.askId == silenced || !store.speak.value) return
        scope.launch(main) {
            if ((sourceNode == null || sourceNode == phoneNode) && _turn.value?.askId == clip.askId && clip.askId != silenced) speech.clip(clip.askId, clip.index, clip.count, clip.mimeType, bytes)
        }
    }

    private fun onReply(update: ReplyUpdate) {
        var taken = false
        _turn.update { now ->
            taken = false
            // Only the ask on screen, and never an older update over a newer one.
            if (now == null || update.askId != now.askId || update.seq <= now.update.seq) return@update now
            if (!now.running && update.phase != ReplyPhase.Done) return@update now
            taken = true
            now.copy(update = update)
        }
        if (!taken) return
        _phone.value = PhoneState.Ready
        update.chatId?.let { store.adoptChat(it, update.title ?: store.chat.value.title, update.scope) }
        matchHistorySelection()
        store.setStats(update.model, update.contextPercent)
        if (update.phase == ReplyPhase.Done) {
            if (update.text.isNotBlank()) {
                store.lastReply = update.text
                TileService.getUpdater(context).requestUpdate(AskTileService::class.java)
            }
            if (update.speech == ReplySpeech.Unavailable && update.askId != silenced && store.speak.value && update.text.isNotBlank() &&
                (!update.earphonesOnly || watchEarphonesConnected(context))) {
                if (_turn.value?.askId == update.askId) speech.say(update.askId, spokenText(update.text))
            }
            // The gateway's voice is still being made: it's waited for as part of the reply (WatchOngoing).
            if (update.speech == ReplySpeech.Coming && update.askId != silenced && store.speak.value && _turn.value?.askId == update.askId) {
                speech.expect(update.askId)
            }
        }
    }

    private fun fail(askId: String, message: String) {
        _turn.update { now ->
            if (now == null || now.askId != askId || !now.running) now else now.copy(update = now.update.copy(phase = ReplyPhase.Failed, error = message, activity = null))
        }
    }

    /** Round 3's messages from the phone ([dev.hermeskotlin.wearlink.Wear3PttPaths.STATE]), path and data. */
    val wear3Messages = kotlinx.coroutines.flow.MutableSharedFlow<Pair<String, ByteArray>>(extraBufferCapacity = 16)

    /** Sends one of round 3's messages to Luna on the phone; null when it went, else what to tell the person. */
    suspend fun sendWear3(path: String, data: ByteArray): String? = send(path, data)

    /** Sends a message to Luna on the phone; null when it went, else what to tell the person. */
    private suspend fun send(path: String, data: ByteArray, current: () -> Boolean = { true }): String? = reach(path, { data }, current) { node ->
        transport.send(node, path, data)
    }

    /** A recorded ask down a channel: its header, then the recording's file a piece at a time (never all in memory). */
    private suspend fun stream(path: String, ask: WatchAsk, audio: File, current: () -> Boolean = { true }): String? = reach(path, { RecordedAsk.write(ask, audio.readBytes()) }, current) { node ->
        val channel = channels.openChannel(node, path).await()
        try {
            val output = channels.getOutputStream(channel).await()
            if (!current()) return@reach
            withContext(Dispatchers.IO) { output.use { writeRecordedAsk(it, ask, audio) } }
        } finally {
            channels.close(channel)
        }
    }

    /** Runs [block] with Luna's phone node; [path] and [data] go to the fake phone when it stands in. */
    private suspend fun reach(path: String, data: () -> ByteArray, current: () -> Boolean = { true }, block: suspend (String) -> Unit): String? {
        return try {
            val node = reachablePhone()
            if (!current()) return say(R.string.wear_profile_changed_short)
            if (node == null) {
                // The debug stand-in is for an unpaired emulator, never a temporary disconnect.
                if (fake != null && (phoneNode == null || phoneNode == SAMPLE_PHONE)) {
                    phoneNode = SAMPLE_PHONE
                    _phone.value = PhoneState.Ready
                    fake.receive(path, data())
                    return null
                }
                _phone.value = PhoneState.NotConnected
                return notConnected
            }
            if (path != WearPaths.STATUS && phoneNode != null && phoneNode != node.id) { profileChecked = false; return say(R.string.wear_phone_changed) }
            phoneNode = node.id
            transport.bind(node.id)
            block(node.id)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            say(R.string.wear_phone_unreachable_short)
        }
    }

    /** The phone Luna talks to now. */
    private suspend fun reachablePhone(): Node? {
        val phone = transport.reachablePhones()
        // A phone's capabilities can reach the watch minutes after Luna is installed or updated there: until
        // then the connected phone is tried anyway, and one without Luna never answers (ANSWER_WITHIN_MS).
        val connected = if (phone.isEmpty()) transport.connectedNodes() else emptyList()
        return phone.firstOrNull { it.isNearby } ?: phone.firstOrNull() ?: connected.firstOrNull { it.isNearby } ?: connected.firstOrNull()
    }

    private suspend fun phoneNow(): String? = try {
        reachablePhone()?.id
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        /** Luna on the phone didn't answer, for a screen to say. */
        val NO_LUNA = WatchLine.Res(R.string.wear_phone_no_app)
        private const val SAMPLE_PHONE = "debug-fake"
        private const val ANSWER_WITHIN_MS = 30_000L
        private const val CALL_POLL_MS = 100L
        private const val EVENT_GATHER_MS = 120L

        /** The phone gives up on a call after 30 s without a word from the watch. */
        private const val HEARTBEAT_MS = 10_000L
        private const val DROP_GRACE_MS = 2_000L
        private const val ANSWER_TRIES = 3
        private const val ANSWER_AGAIN_MS = 1_000L
    }
}

/** The `type` of an event-channel message; null for garbage. */
internal fun eventType(raw: String): String? = runCatching {
    (WearJson.json.parseToJsonElement(raw) as? JsonObject)?.get("type")?.jsonPrimitive?.contentOrNull
}.getOrNull()

/**
 * Tells the voice model the microphone is off or on again: `session.input_audio.mute` on the Live API, and
 * `input_audio.pause`/`resume` on a [frameless] call, which refuses the other names (upstream #740).
 */
internal fun muteEvent(id: String, muted: Boolean, frameless: Boolean = false): String = buildJsonObject {
    put("event_id", id)
    put(
        "type",
        when {
            frameless -> if (muted) "input_audio.pause" else "input_audio.resume"
            muted -> "session.input_audio.mute"
            else -> "session.input_audio.unmute"
        },
    )
}.toString()

/** A reply as it should sound in the watch's own voice: the words, without the markdown around them. */
internal fun spokenText(markdown: String): String = markdown
    .replace(Regex("```[\\s\\S]*?(?:```|$)"), "")
    .replace(Regex("""\[([^\]]+)\]\(([^)]+)\)"""), "$1")
    .replace(Regex("`([^`]+)`"), "$1")
    .replace(Regex("""\bhttps?://\S+""", RegexOption.IGNORE_CASE), "")
    .replace(Regex("[*_~>#|]"), "")
    .replace(Regex("""\s+"""), " ")
    .trim()
