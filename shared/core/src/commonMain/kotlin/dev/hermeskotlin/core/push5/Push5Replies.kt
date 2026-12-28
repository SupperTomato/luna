package dev.hermeskotlin.core.push5

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/**
 * A chat answered from its push notification while the gateway can't be reached ([178], push5): the typed text goes
 * to herald-push as a `reply` (docs/push-protocol.md, phone → gateway), sealed to the gateway's pinned key for this
 * phone's reply topic and signed with this phone's key, exactly as an off-network approval answer is
 * (push4's `Push4OfflineAnswer`). herald-push (server-patches/port5-push5) checks it and queues it in that bot's chat;
 * it says so back with a `reply_status` push, and the bot's answer comes as an ordinary push.
 */
object Push5Reply {
    /** Phone → gateway: [dev.hermeskotlin.core.push.PushMessage] `bot`, `session`, `text`. */
    const val TYPE = "reply"

    /**
     * Gateway → phone: what became of reply `request_id` ([dev.hermeskotlin.core.push.PushMessage.requestId]):
     * `status` [STATUS_QUEUED] or [STATUS_FAILED], and for a failure a `reason` ([Push5ReplyFailure.wire]).
     */
    const val STATUS_TYPE = "reply_status"
    const val STATUS_QUEUED = "queued"
    const val STATUS_FAILED = "failed"

    /** The most a reply from a notification may say: it travels in one ntfy message, sealed (4096 bytes at most). */
    const val MAX_CHARS = 1000
    const val MAX_BYTES = 2000

    /** The herald-push feature (`info`'s `features`) that reads replies off the reply topic. */
    const val FEATURE = "offline_replies"

    /** How long a reply waits for the gateway's word before it counts as lost: its freshness window, and a margin. */
    const val ANSWER_WAIT_SECONDS = 15 * 60L

    /** How long a delivered or failed reply stays listed for its chat. */
    const val KEEP_SECONDS = 24 * 3600L

    /** [text] as it would be sent: trimmed; null when empty or over the caps (the notification says it is too long). */
    fun clean(text: String?): String? {
        val trimmed = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return trimmed.takeIf { fits(it) }
    }

    fun fits(text: String): Boolean = text.length <= MAX_CHARS && text.encodeToByteArray().size <= MAX_BYTES
}

/** How a reply typed into a chat's notification goes. */
enum class Push5Route {
    /** Over the gateway connection, as every reply did before push5. */
    Direct,

    /** Sealed through the push channel back (push5). */
    Sealed,

    /** Neither: the connection is down and off-network replies are off, or this phone has no pinned gateway. */
    Unavailable,
}

/**
 * The route for a reply: the connection whenever it is up (or comes up within the receiver's wait), else sealed
 * through push only when the user turned that on and this phone holds the gateway's pinned keys.
 */
fun push5Route(connected: Boolean, offlineReplies: Boolean, pinned: Boolean): Push5Route = when {
    connected -> Push5Route.Direct
    offlineReplies && pinned -> Push5Route.Sealed
    else -> Push5Route.Unavailable
}

/** Why a reply from a notification didn't reach its chat. */
enum class Push5ReplyFailure(val wire: String) {
    /** The push server (ntfy) didn't take it: no network, or the server refused. */
    Post("post"),

    /** The gateway never said anything back within [Push5Reply.ANSWER_WAIT_SECONDS]: the plugin isn't reading. */
    NoAnswer("no_answer"),

    /** The chat isn't open on the gateway (no live session takes the message). */
    NotOpen("not_open"),

    /** The gateway's operator hasn't let herald-push queue messages (`allow_gateway_injection`). */
    NotAllowed("not_allowed"),

    /** It arrived too late, or with a clock too far off. */
    Stale("stale"),

    /** Too many replies from this phone in a short time. */
    Rate("rate"),

    /** The chat is no longer that bot's chat (it was replaced or deleted). */
    Session("session"),

    /** Longer than the gateway takes. */
    TooLong("too_long"),

    /** This phone turned that bot off, or the gateway doesn't have it. */
    Profile("profile"),

    /** This phone isn't signed up for replies on the gateway (the switch was turned on while it was away). */
    NotEnabled("not_enabled"),

    /** Anything else the gateway said. */
    Other("other"),
    ;

    companion object {
        fun fromWire(wire: String?): Push5ReplyFailure = entries.firstOrNull { it.wire == wire } ?: Other
    }
}

/**
 * One reply sent from a notification, as the chat shows it. The words are kept in memory only ([text]); what is saved
 * on the phone ([Push5ReplyPersistence]) has no text, so a restart shows "a reply from a notification" without them.
 */
@Serializable
data class Push5PendingReply(
    /** The `reply` message's id, which the gateway's `reply_status` names. */
    val id: String,
    val gateway: String,
    val bot: String,
    /** The stored session id of the bot's chat. */
    val session: String,
    /** Unix seconds when it was sent. */
    val sentAt: Long,
    val state: State = State.Sending,
    val failure: Push5ReplyFailure? = null,
    /** In memory only; never written to the phone's storage. */
    @kotlinx.serialization.Transient val text: String? = null,
    /** Unix seconds of the last change. */
    val changedAt: Long = sentAt,
) {
    enum class State {
        /** Being sealed and posted. */
        Sending,

        /** Posted to the push server; the gateway hasn't said anything yet. */
        Sent,

        /** The gateway queued it in the chat. */
        Delivered,

        /** It didn't get there ([failure] says why). */
        Failed,
    }

    /** Still on its way: the chat says it was sent from a notification and waits. */
    val waiting: Boolean get() = state == State.Sending || state == State.Sent
}

/** Where [Push5ReplyBook] keeps its list between runs; the records carry no text. */
interface Push5ReplyPersistence {
    fun load(): List<Push5PendingReply>
    fun save(replies: List<Push5PendingReply>)
}

/** Keeps nothing: the desktop, tests, and a phone before its storage is ready. */
class Push5MemoryPersistence : Push5ReplyPersistence {
    private var saved: List<Push5PendingReply> = emptyList()
    override fun load() = saved
    override fun save(replies: List<Push5PendingReply>) {
        saved = replies.map { it.copy(text = null) }
    }
}

/**
 * The replies sent from notifications and what became of each: sending, sent (waiting for the gateway), delivered
 * (the gateway queued it in the chat) or failed, with why. The chat shows the waiting and failed ones for its session.
 */
class Push5ReplyBook(
    private val persistence: Push5ReplyPersistence = Push5MemoryPersistence(),
    private val now: () -> Long = { kotlin.time.Clock.System.now().epochSeconds },
) {
    private val _replies = MutableStateFlow(runCatching { persistence.load() }.getOrDefault(emptyList()).map { it.copy(text = null) })
    val replies: StateFlow<List<Push5PendingReply>> = _replies.asStateFlow()

    /** A reply about to be sealed and posted. */
    fun sending(id: String, gateway: String, bot: String, session: String, text: String): Push5PendingReply {
        val at = now()
        val reply = Push5PendingReply(id = id, gateway = gateway, bot = bot, session = session, sentAt = at, text = text)
        change { list -> list.filter { it.id != id } + reply }
        return reply
    }

    /** The push server took reply [id] ([ok]) or didn't. */
    fun posted(id: String, ok: Boolean) = move(id) {
        if (it.state != Push5PendingReply.State.Sending) it
        else if (ok) it.copy(state = Push5PendingReply.State.Sent) else it.copy(state = Push5PendingReply.State.Failed, failure = Push5ReplyFailure.Post)
    }

    /**
     * The gateway's `reply_status` for [id] from [gateway]: queued, or failed with [reason]. Only for a reply this
     * phone sent to that gateway; true when it changed one.
     */
    fun status(id: String, gateway: String?, status: String?, reason: String?): Boolean {
        var changed = false
        move(id) { reply ->
            if (gateway != null && reply.gateway != gateway) return@move reply
            if (reply.state == Push5PendingReply.State.Delivered) return@move reply
            changed = true
            when (status) {
                Push5Reply.STATUS_QUEUED -> reply.copy(state = Push5PendingReply.State.Delivered, failure = null)
                else -> reply.copy(state = Push5PendingReply.State.Failed, failure = Push5ReplyFailure.fromWire(reason))
            }
        }
        return changed
    }

    /** The bot answered in [session]: its waiting replies got there (the answer can only follow them). */
    fun answered(bot: String?, session: String, gateway: String? = null) = change { list ->
        list.map {
            if (it.session == session && it.bot == bot && (gateway == null || it.gateway == gateway) && it.waiting) {
                it.copy(state = Push5PendingReply.State.Delivered, changedAt = now())
            } else it
        }
    }

    fun dismiss(id: String) = change { list -> list.filter { it.id != id } }

    /** Replies left waiting too long fail as unanswered; old finished ones go. */
    fun expire() {
        val at = now()
        change { list ->
            list.mapNotNull { reply ->
                when {
                    reply.waiting && at - reply.sentAt > Push5Reply.ANSWER_WAIT_SECONDS ->
                        reply.copy(state = Push5PendingReply.State.Failed, failure = Push5ReplyFailure.NoAnswer, changedAt = at)
                    !reply.waiting && at - reply.changedAt > Push5Reply.KEEP_SECONDS -> null
                    else -> reply
                }
            }
        }
    }

    /** What chat [session] shows: its waiting and failed replies, oldest first. */
    fun forSession(session: String?): List<Push5PendingReply> =
        if (session == null) emptyList() else replies.value.filter { it.session == session && it.state != Push5PendingReply.State.Delivered }.sortedBy { it.sentAt }

    private fun move(id: String, step: (Push5PendingReply) -> Push5PendingReply) = change { list ->
        list.map { reply ->
            if (reply.id != id) reply else step(reply).let { next -> if (next == reply) reply else next.copy(changedAt = now()) }
        }
    }

    private fun change(step: (List<Push5PendingReply>) -> List<Push5PendingReply>) {
        _replies.update { step(it).takeLast(MAX_KEPT) }
        // The words stay in memory: what the phone stores has none.
        runCatching { persistence.save(_replies.value.map { it.copy(text = null) }) }
    }

    private companion object {
        const val MAX_KEPT = 50
    }
}
