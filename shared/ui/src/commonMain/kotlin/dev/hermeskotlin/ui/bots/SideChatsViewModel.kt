package dev.hermeskotlin.ui.bots

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.core.bots.BotSession
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.core.sessions.MACHINE_SOURCES
import dev.hermeskotlin.core.sessions.SessionListFilter
import dev.hermeskotlin.core.sessions.SessionPage
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.SessionsApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A bot's other chats: the user's own conversations in one bot's profile, newest first, apart from its Bot Chat.
 * [bot] is the profile shown, null until a bot's chat is opened or its chats are asked for. [total] counts them all,
 * including rows hidden locally. [nextOffset] counts the server window, not visible or appended pinned rows.
 */
data class SideChatsState(
    val bot: String? = null,
    val sessions: List<SessionSummary> = emptyList(),
    val total: Int = 0,
    val nextOffset: Int = 0,
    val retryOffset: Int = 0,
    val loading: Boolean = false,
    /** Why the list couldn't be read. */
    val error: String? = null,
    /** Why a rename, pin, archive or delete didn't go through. */
    val notice: String? = null,
    /** A changed title or archive flag also invalidates the on-demand Runs / All snapshot. */
    val revision: Long = 0,
) {
    val canLoadMore: Boolean get() = nextOffset < total

    internal fun page(page: SessionPage, offset: Int, requested: Int, keep: (SessionSummary) -> Boolean): SideChatsState {
        val next = if (page.sessions.isEmpty()) page.total else offset + (page.limit.takeIf { it > 0 } ?: requested)
        val previous = if (offset == 0) emptyList() else sessions
        return copy(
            sessions = (previous + page.sessions.filter(keep)).distinctBy { it.id },
            total = page.total, nextOffset = next, loading = false, error = null,
        )
    }
}

internal val SessionSummary.botOrigin: String
    get() = (createdSource?.takeIf { it.isNotBlank() } ?: source).orEmpty().trim().lowercase()

/** Keep the permanent chat behind its own card even if it moved after compression. */
internal fun List<SessionSummary>.botHistoryRows(permanent: BotSession?, runsOnly: Boolean) = filter { row ->
    (permanent == null || (!permanent.isChat(row.id) && !permanent.isChat(row.lineageRootId) &&
        row.lineageIds.orEmpty().none(permanent::isChat))) && (!runsOnly || row.botOrigin in MACHINE_SOURCES)
}

/**
 * Sources a bot's profile holds that aren't conversations with the user, beyond the machine's own the Recent list
 * already leaves out: the Runs API's (a client's or a check's probes) and room turns.
 */
internal val SIDE_CHAT_HIDDEN_SOURCES = listOf("api_server", "bot_room")

/** The Bot Chat's stored title: it has its own door on the bot's card, so it is never one of "the bot's other chats". */
internal const val BOT_CHAT_TITLE = "Bot Chat"

/** Whether [session] is one to list as a bot's other chat. */
internal fun isSideChat(session: SessionSummary): Boolean =
    session.source !in SIDE_CHAT_HIDDEN_SOURCES && session.title?.trim() != BOT_CHAT_TITLE

/**
 * The bot whose side chats show: the open chat's, when it's in one of [bots]' profiles (its Bot Chat or any other
 * chat with it); otherwise the one [shown] stays, so opening a room or a chat in no bot's profile changes nothing.
 * A bot that's gone (deleted) shows nothing.
 */
internal fun sideChatsBot(shown: String?, openProfile: String?, bots: Collection<String>): String? = when {
    openProfile != null && openProfile in bots -> openProfile
    shown != null && shown in bots -> shown
    else -> null
}

/** Lists and changes one bot's other chats, in that bot's profile. */
class SideChatsViewModel(
    private val api: SessionsApi,
    private val lastChats: LastChatStore,
) : ViewModel() {

    private val _state = MutableStateFlow(SideChatsState())
    val state: StateFlow<SideChatsState> = _state.asStateFlow()

    private var gateway: GatewayUrl? = null
    private var loading: Job? = null

    fun bind(url: GatewayUrl) {
        if (gateway == url) return
        gateway = url
        loading?.cancel()
        _state.value = SideChatsState()
    }

    /** Follows the open chat (see [sideChatsBot]); a new bot's list is read at once. */
    fun follow(openProfile: String?, bots: Collection<String>) {
        val next = sideChatsBot(_state.value.bot, openProfile, bots)
        if (next == _state.value.bot) return
        show(next)
    }

    /** Shows [bot]'s chats (a long press's "Chats"), read at once. */
    fun show(bot: String?) {
        loading?.cancel()
        _state.value = SideChatsState(bot = bot)
        load(reset = true)
    }

    /** Reads the newest page again, as the sidebar opens: a chat may have started or moved on meanwhile. */
    fun refresh() = load(reset = true)

    fun retry() = load(reset = _state.value.retryOffset == 0)

    internal suspend fun history(url: GatewayUrl, bot: String, offset: Int): ApiResult<SessionPage> {
        if (url != gateway || bot != _state.value.bot) return ApiResult.Unavailable("No longer selected")
        return api.botHistory(url, bot, offset)
    }

    fun loadMore() {
        if (_state.value.canLoadMore && !_state.value.loading) load(reset = false)
    }

    fun dismissNotice() = _state.update { it.copy(notice = null) }

    fun rename(session: SessionSummary, title: String) = change(
        apply = { list -> list.map { if (it.id == session.id) it.copy(title = title.trim().ifBlank { null }) else it } },
        call = { url, bot -> api.rename(url, session.id, title.trim(), bot) },
    )

    fun togglePinned(session: SessionSummary) = change(
        apply = { list -> list.map { if (it.id == session.id) it.copy(pinned = !session.pinned) else it } },
        call = { url, bot -> api.setPinned(url, session.id, !session.pinned, bot) },
    )

    /** Archived chats leave the list; they're in the Chats list's Archived, in the bot's profile. */
    fun archive(session: SessionSummary) = change(
        apply = { list -> list.filterNot { it.id == session.id } },
        call = { url, bot -> api.setArchived(url, session.id, true, bot) },
        removes = true,
    )

    /** Deletes it for good; [rememberedIn] is where the Chats list is, where a chat left open is remembered. */
    fun delete(session: SessionSummary, rememberedIn: String?) = change(
        apply = { list -> list.filterNot { it.id == session.id } },
        call = { url, bot ->
            api.delete(url, session.id, bot).also { if (it is ApiResult.Success) lastChats.forget(url, session.id, rememberedIn) }
        },
        removes = true,
    )

    private fun load(reset: Boolean) {
        val url = gateway ?: return
        val bot = _state.value.bot ?: return
        val offset = if (reset) 0 else _state.value.nextOffset
        loading?.cancel()
        _state.update { it.copy(loading = true, error = null, retryOffset = offset) }
        loading = viewModelScope.launch {
            val result = api.list(url, limit = PAGE, offset = offset, filter = SessionListFilter.Recent, profile = bot)
            ensureActive()
            _state.update { state ->
                if (state.bot != bot || gateway != url) return@update state
                when (result) {
                    is ApiResult.Success -> state.page(result.value, offset, PAGE, ::isSideChat)
                    else -> state.copy(loading = false, error = result.errorMessage ?: "")
                }
            }
        }
    }

    private fun change(
        apply: (List<SessionSummary>) -> List<SessionSummary>,
        call: suspend (GatewayUrl, String) -> ApiResult<Unit>,
        removes: Boolean = false,
    ) {
        val url = gateway ?: return
        val bot = _state.value.bot ?: return
        val before = _state.value
        loading?.cancel() // A pending page used the pre-mutation offset.
        val removed = if (removes) 1 else 0
        _state.update {
            it.copy(sessions = apply(it.sessions), total = (it.total - removed).coerceAtLeast(0),
                nextOffset = (it.nextOffset - removed).coerceAtLeast(0), loading = false, notice = null)
        }
        viewModelScope.launch {
            val result = call(url, bot)
            if (_state.value.bot != bot || gateway != url) return@launch
            if (result is ApiResult.Success) {
                _state.update { it.copy(revision = it.revision + 1) }
            } else {
                _state.update { it.copy(sessions = before.sessions, total = before.total, nextOffset = before.nextOffset, notice = result.errorMessage ?: "") }
            }
            if (before.loading || _state.value.loading) load(reset = true)
        }
    }

    private companion object {
        /** Side chats shown before "Show more"; each tap reads as many again. */
        const val PAGE = 8
    }
}
