package dev.hermeskotlin.android.notify

import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.newFinishedReply
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.chat.TurnOutcome
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.phone.ringsForAnswers
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.reflect.KClass

/**
 * Turns the open chat's state into Android notifications: the foreground [ChatService] (with its one quiet
 * line) while a turn runs, a heads-up for every question the agent asks, and the reply when a turn ends. Requests and
 * replies are posted while the app is out of sight. Showing a conversation acknowledges just its replies.
 *
 * Runs on the main thread, so its own starts and stops of the service and its notification can't race. Android's start of
 * the service can: [ChatServiceKeeper] never stops one that isn't in the foreground yet, which would be a crash.
 */
class ChatNotifier(
    private val keeper: ChatServiceKeeper,
    private val host: ChatHost,
    private val settings: SettingsStore,
    private val visibility: AppVisibility,
    private val notifications: ChatNotifications,
    private val connection: GatewayConnection,
    private val bots: BotNotifier,
    private val liveUpdates: LiveUpdateNotifier,
    private val saver: BatterySaver,
    /** Muted chats and the suggested reply, for a finished reply's notification. */
    private val replies: ReplyNotices,
    /** Something outside the open chat needs the connection now: the watch's turn ([WatchRelay.busy]). */
    private val outsideWork: StateFlow<Boolean> = MutableStateFlow(false),
    private val gateways: dev.hermeskotlin.core.gateway.GatewayRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val service get() = keeper.hold
    private val windows = MutableStateFlow(setOf(host))

    /** Called in the bubble view model's scope: collapse and rotation keep it, closing or changing owner retires it. */
    internal suspend fun trackBubble(bubble: ChatHost, owner: Long) {
        windows.update { it + bubble }
        try {
            host.ownerVersion.first { it != owner }
        } finally {
            windows.update { it - bubble }
        }
    }

    fun start() {
        liveUpdates.start(scope)
        scope.launch {
            gateways.list.map { it.currentUrl }.distinctUntilChanged().collect { url ->
                if (url != null) notifications.gatewayChanged(url)
            }
        }
        scope.launch { followWork() }
        // BotNotifier already covers replies outside the main chat. Keep the main turn history across bubble changes.
        scope.launch { followReplies() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun ChatHost.work(): Flow<Work?> = session.flatMapLatest { chat ->
        chat?.state?.map { state ->
            Work(state.running, state.storedSessionId, state.title, chat.profile, state.inputRequests)
        } ?: flowOf(null)
    }.distinctUntilChanged()

    /** One service and one set of posted requests, even when two windows have the same chat open. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun followWork() {
        val work = windows.flatMapLatest { hosts -> combine(hosts.map { it.work() }) { it.filterNotNull() } }
        val notified = mutableSetOf<String>()
        var wasVisible = false
        var shown: Shown? = null
        try {
            combine(work, visibility.visible, settings.settings, line, outsideWork) { chats, visible, stored, link, outside ->
                Snapshot(chats, visible, stored ?: AppSettings(), link, outside)
            }.collect { (chats, visible, prefs, link, outside) ->

                // Each change is a chance to start it: Android refuses while the app is in the background.
                val wanted = chats.any { it.running } || prefs.keepsProcessUp || outside
                // Stop and Steer on the ongoing line still control only the main chat.
                val mainRunning = host.session.value?.state?.value?.running == true
                val now = Shown(link.state::class, prefs.pushAnywhere, link.paused, mainRunning)
                if (wanted && !service.wanted) {
                    service.hold()
                    // The service shows the notification as it is when it starts.
                    shown = now
                }
                if (!wanted) service.release()
                if (service.wanted && now != shown) {
                    notifications.postOngoing(link.state, prefs.pushAnywhere, link.paused)
                    shown = now
                }

                // Only what was actually posted counts: a question that came in while Luna was in sight
                // still needs its notification once Luna isn't. A posted decision stays until resolved.
                if (wasVisible && !visible) notifications.retainPosted(notified)
                wasVisible = visible
                if (!visible && prefs.notifyRequests) {
                    for (chat in chats) for (request in chat.requests) {
                        if (request.id !in notified && notifications.postRequest(chat.storedId, chat.title, request, prefs.ringsForAnswers, prefs.phoneRingsTalk, profile = chat.profile)) {
                            notified.add(request.id)
                        }
                    }
                }
                val open = chats.flatMapTo(HashSet()) { chat -> chat.requests.map { it.id } }
                notified.filter { it !in open }.forEach {
                    notified.remove(it)
                    notifications.cancelRequest(it)
                }
            }
        } finally {
            notified.forEach(notifications::cancelRequest)
        }
    }

    private suspend fun followReplies() {
        host.session.collectLatest { session ->
            if (session == null) return@collectLatest
            var previous: ChatState? = null
            // The chat when the turn now running began: what a finished reply is new against.
            var turnStart: ChatState? = null
            session.state.collect { state ->
                if (state.running && previous?.running != true) turnStart = state
                val storedId = state.storedSessionId
                if (storedId != null) {
                    if (state.running && previous?.running == false) {
                        replies.cancel(storedId)
                        notifications.cancelReply(storedId)
                    }
                    if (previous?.running == true && !state.running && !visibility.visible.value && settings.settings.value?.notifyReplies != false) {
                        val reply = state.newFinishedReply(turnStart, previous)
                        if (reply != null && reply.outcome != TurnOutcome.Interrupted) {
                            val failed = reply.outcome == TurnOutcome.Error
                            val text = if (failed) reply.error ?: reply.text else reply.text
                            // A bot's chat is the bot talking: its face and name, not "Bot Chat".
                            val bot = bots.botWithChat(storedId)
                            if (bot != null && !failed) {
                                scope.launch { if (!replies.muted(storedId, session.profile)) notifications.postBotMessage(bot, bots.picture(bot), storedId, text) }
                            } else {
                                replies.post(storedId, bot?.label ?: state.title, text, failed, profile = session.profile)
                            }
                        }
                    }
                }
                previous = state
            }
        }
    }

    /**
     * Starts the service now, from a caller Android lets start one (the watch's message as it's delivered);
     * the usual rules stop it again once nothing needs it. Main thread only.
     */
    fun startServiceNow() {
        service.hold()
    }

    /** Notifications anywhere holds the ntfy stream, which needs the process alive between turns too. */
    private val AppSettings.keepsProcessUp: Boolean get() = pushAnywhere

    /** The gateway link, and whether Battery Saver has paused Notifications anywhere: what the ongoing line is made of. */
    private val line: Flow<Line> = combine(connection.state, saver.paused) { state, paused -> Line(state, paused) }

    private data class Line(val state: ConnectionState, val paused: Boolean)

    private data class Work(val running: Boolean, val storedId: String?, val title: String?, val profile: String?, val requests: List<InputRequest>)

    private data class Snapshot(val chats: List<Work>, val visible: Boolean, val settings: AppSettings, val link: Line, val outside: Boolean)

    /**
     * What the ongoing notification says: it's posted again only when this changes. [running]: it has Stop and Steer
     * while the open chat's turn runs (Notify3TurnActions.kt).
     */
    private data class Shown(val link: KClass<*>, val push: Boolean, val paused: Boolean, val running: Boolean = false)
}
