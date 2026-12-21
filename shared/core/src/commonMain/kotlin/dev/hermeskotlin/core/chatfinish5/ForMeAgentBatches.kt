package dev.hermeskotlin.core.chatfinish5

import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.ToolReceipt
import dev.hermeskotlin.core.chatextras4.ForMeFiledCalls
import dev.hermeskotlin.core.chatextras4.ForMeTask
import dev.hermeskotlin.core.chatextras4.ForMeTasks
import dev.hermeskotlin.core.chatextras4.forMeChatKey
import dev.hermeskotlin.core.chatextras4.openCount
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One notification's worth of steps Hermes filed on a chat's For me list: everything it filed there until
 * [ForMeAgentBatches.DEBOUNCE_MS] went by without more, as Gibbous's task notifier waits 3 s (mfiumara/gibbous
 * server/humanTasks.ts; MIT). [openCount] is every list's open tasks when the batch closed, for the app badge.
 */
data class ForMeBatch(
    val chatKey: String,
    val sessionId: String,
    val profile: String?,
    val title: String?,
    val items: List<String>,
    val openCount: Int,
)

/**
 * Gathers the steps Hermes files into one [ForMeBatch] per chat, sent [debounceMs] after the last one. Only what
 * the agent filed comes here: a task the user adds never notifies.
 */
class ForMeAgentBatches(
    private val scope: CoroutineScope,
    private val tasks: ForMeTasks,
    private val debounceMs: Long = DEBOUNCE_MS,
) {
    private class Pending(val sessionId: String, val profile: String?, var title: String?, val items: MutableList<String>, var timer: Job?)

    private val mutex = Mutex()
    private val pending = mutableMapOf<String, Pending>()
    private val _batches = MutableSharedFlow<ForMeBatch>(extraBufferCapacity = 16)

    /** Each closed batch, for the platform to tell. */
    val batches: SharedFlow<ForMeBatch> = _batches.asSharedFlow()

    /** Hermes filed [added] on the list of [chatKey] (the chat [sessionId] in [profile], titled [title]). */
    suspend fun filed(chatKey: String, sessionId: String, profile: String?, title: String?, added: List<ForMeTask>) {
        val items = added.filter { it.by == ForMeTask.BY_AGENT }.map { it.text }
        if (items.isEmpty()) return
        mutex.withLock {
            val batch = pending.getOrPut(chatKey) { Pending(sessionId, profile, title, mutableListOf(), null) }
            batch.items += items
            if (title != null) batch.title = title
            batch.timer?.cancel()
            batch.timer = scope.launch {
                delay(debounceMs)
                close(chatKey)
            }
        }
    }

    private suspend fun close(chatKey: String) {
        val batch = mutex.withLock { pending.remove(chatKey) } ?: return
        val items = batch.items.distinct().take(ForMeTasks.MAX_BATCH * 3)
        _batches.emit(ForMeBatch(chatKey, batch.sessionId, batch.profile, batch.title, items, tasks.tasks.value.openCount()))
    }

    companion object {
        /** Steps filed within this long of each other are one notification. */
        const val DEBOUNCE_MS = 3_000L
    }
}

/**
 * Files Hermes's `request_human_task` steps on the open chat's For me list as the call finishes, while Settings ›
 * Chats › Replies › "Hermes can add to For me" is on, whether the chat is in sight or not (the reply's card does
 * the same when it's drawn; [ForMeFiledCalls] keeps either from filing a call twice). Only calls seen running here
 * count: a reply read back from history files nothing new and tells nothing.
 */
class ForMeAgentFiler(
    private val host: ChatHost,
    private val settings: SettingsStore,
    private val tasks: ForMeTasks,
    private val filedCalls: ForMeFiledCalls,
    private val batches: ForMeAgentBatches,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null

    fun start() {
        if (job != null) return
        job = scope.launch {
            tasks.load()
            host.session.collectLatest { session -> if (session != null) follow(session) }
        }
    }

    private suspend fun follow(session: ChatSession) {
        val seen = ForMeAgentSeen()
        session.state.collect { state ->
            for ((id, items) in forMeAgentFinished(state, seen)) {
                if (settings.settings.value?.forMeFromHermes != true) continue
                val sid = state.storedSessionId ?: continue
                if (!filedCalls.claim(id)) continue
                val key = forMeChatKey(session.gateway.value, session.profile, sid)
                val added = tasks.addAll(key, items, ForMeTask.BY_AGENT)
                batches.filed(key, sid, session.profile, state.title, added)
            }
        }
    }
}

/** The calls [forMeAgentFinished] has seen in one chat: running ones, and finished ones it has dealt with. */
class ForMeAgentSeen {
    internal val running = mutableSetOf<String>()
    internal val handled = mutableSetOf<String>()
}

/**
 * The `request_human_task` calls of [state] that finished live, with the steps each filed: seen running here, or
 * finished while a turn runs (a quick call can start and end between two looks). One finished while no turn runs and
 * never seen running came from history and is only marked seen. Each call once; looks at the newest replies only,
 * where a turn's calls are.
 */
fun forMeAgentFinished(state: ChatState, seen: ForMeAgentSeen): List<Pair<String, List<String>>> {
    val done = mutableListOf<Pair<String, List<String>>>()
    val recent = state.messages.asReversed().asSequence().filterIsInstance<ChatMessage.Assistant>().take(RECENT_REPLIES)
    for (message in recent) for (tool in message.tools) {
        if (tool.id in seen.handled) continue
        if (tool.running) {
            seen.running += tool.id
            continue
        }
        val wasRunning = seen.running.remove(tool.id)
        seen.handled += tool.id
        val receipt = tool.receipt as? ToolReceipt.ForMe ?: continue
        if (wasRunning || state.running) done += tool.id to receipt.items
    }
    return done
}

/** Replies looked through for a turn's finished calls: a turn's tools sit in its newest few. */
private const val RECENT_REPLIES = 4

/**
 * The count of open For me tasks for the app badge: every list's open tasks while Settings › Chats › Replies ›
 * "Count For me on the app icon" is on, else 0.
 */
fun forMeBadgeCount(settings: SettingsStore, tasks: ForMeTasks?): Flow<Int> {
    val on = settings.settings.map { it?.forMeBadge == true }.distinctUntilChanged()
    val open = tasks?.tasks?.map { it.openCount() } ?: flowOf(0)
    return combine(on, open) { badge, count -> if (badge) count else 0 }.distinctUntilChanged()
}
