package dev.hermeskotlin.core.sync5

import dev.hermeskotlin.core.push.PushMessage
import dev.hermeskotlin.core.sessions.SessionSummary

/*
 * Notifications cleared on every device once read or answered on one (sync5, B2-1). The wire contract and the matching
 * rules follow hermes-conduit's NotificationClear.swift (MIT, kaishi00/hermes-conduit @8feeda05f, 3894f736d): a clear
 * names a kind (a finished reply, or something that waited on the user), up to 16 chats and maybe one request, room
 * or thread, and carries ids only, never words. A malformed clear matches nothing.
 */

/** What a clear is about: a chat's finished reply ([Completion]) or an approval or question it waited on ([Waiting]). */
enum class Sync5ClearKind(val wire: String) {
    Completion("completion"),
    Waiting("waiting"),
    ;

    companion object {
        fun of(wire: String?): Sync5ClearKind? = entries.firstOrNull { it.wire == wire?.trim() }
    }
}

/** One clear, as herald-push sends it (`type` = [PushMessage.CLEAR]): ids only. */
data class Sync5ClearSignal(
    val kind: Sync5ClearKind,
    val sessionIds: List<String> = emptyList(),
    val requestId: String? = null,
    val room: String? = null,
    val profile: String? = null,
) {
    companion object {
        const val MAX_SESSIONS = 16
        private val ID = Regex("^[A-Za-z0-9_.:-]{1,128}$")

        fun validId(id: String?): Boolean = id != null && ID.matches(id)

        /**
         * The clear in [message], or null for anything else and for a malformed one: an unknown kind, more than
         * [MAX_SESSIONS] chats, an id that isn't one, or nothing named at all.
         */
        fun parse(message: PushMessage): Sync5ClearSignal? {
            if (message.type != PushMessage.CLEAR) return null
            val kind = Sync5ClearKind.of(message.kind) ?: return null
            val sessions = message.sessionIds
            if (sessions.size > MAX_SESSIONS || sessions.any { !validId(it) }) return null
            val request = message.requestId?.takeIf { it.isNotEmpty() }
            val room = message.room?.takeIf { it.isNotEmpty() }
            if (request != null && !validId(request)) return null
            if (room != null && !validId(room)) return null
            if (sessions.isEmpty() && request == null && room == null) return null
            // A finished reply is a chat's or a room's, never a request's.
            if (kind == Sync5ClearKind.Completion && sessions.isEmpty() && room == null) return null
            val profile = message.profile?.takeIf { validId(it) }
            return Sync5ClearSignal(kind, sessions.distinct(), request, room, profile)
        }
    }
}

/** A notification this device shows, as the clear rules see it: which chat, request or room it's about. */
sealed interface Sync5Notice {
    /** A finished reply in chat [sessionId] (a bot's message too), shown at [postedAtMillis] on this device's clock. */
    data class Reply(val sessionId: String, val profile: String?, val postedAtMillis: Long) : Sync5Notice

    /** An approval or question [requestId] waiting in chat [sessionId], when known. */
    data class Request(val requestId: String, val sessionId: String?, val profile: String?) : Sync5Notice

    /** New lines in room [roomId]. */
    data class Room(val roomId: String) : Sync5Notice
}

/** Which of the notifications shown a clear or the gateway's read state takes down. Pure, for the tests. */
object Sync5ClearRules {

    /**
     * Whether [signal] clears [notice]. A completion clears the replies of the chats it names (or the room's lines); a
     * waiting clear clears the request it names, or every request waiting in the chats it names when it names none.
     */
    fun matches(signal: Sync5ClearSignal, notice: Sync5Notice): Boolean = when (notice) {
        is Sync5Notice.Reply -> signal.kind == Sync5ClearKind.Completion && notice.sessionId in signal.sessionIds
        is Sync5Notice.Room -> signal.kind == Sync5ClearKind.Completion && signal.room == notice.roomId
        is Sync5Notice.Request -> signal.kind == Sync5ClearKind.Waiting && when {
            signal.requestId != null -> signal.requestId == notice.requestId
            else -> notice.sessionId != null && notice.sessionId in signal.sessionIds
        }
    }

    /**
     * Whether the gateway's shared read state says [session] was read after everything in it, so its reply notification
     * can go: a tracked watermark (`last_read_at`, set by whichever client read it; 0 is an explicit mark-unread, null
     * an untracked chat) at or past its last activity, both on the gateway's own clock. Anything unknown keeps the
     * notification: a wrong clear would hide a reply the user hasn't seen.
     */
    fun readElsewhere(session: SessionSummary): Boolean {
        val readAt = session.lastReadAt?.takeIf { it.isFinite() && it > 0 } ?: return false
        if (session.unread) return false
        val activity = session.activityAt ?: return false
        return readAt >= activity
    }

    /**
     * The reply notifications among [shown] that the gateway's [sessions] (by profile, null the launch profile) say were
     * read on another device. A chat the lists don't hold keeps its notification. A row lists its compression lineage,
     * so a notification for an earlier id of the chat is found too.
     */
    fun repliesRead(shown: List<Sync5Notice>, sessions: Map<String?, List<SessionSummary>>): List<Sync5Notice.Reply> =
        shown.filterIsInstance<Sync5Notice.Reply>().filter { reply ->
            val rows = sessions[reply.profile] ?: return@filter false
            val row = rows.firstOrNull { it.id == reply.sessionId } ?: rows.firstOrNull { it.isChat(reply.sessionId) }
            row != null && readElsewhere(row)
        }

    /**
     * The request notifications among [shown] whose chat this device follows live ([tracked]: the open chat, the
     * watched ones) and whose request no longer waits there ([waiting]). One in a chat it doesn't follow is left: only
     * a clear from the gateway can say that one was answered.
     */
    fun requestsGone(shown: List<Sync5Notice>, tracked: Set<String>, waiting: Set<String>): List<Sync5Notice.Request> =
        shown.filterIsInstance<Sync5Notice.Request>().filter { it.sessionId != null && it.sessionId in tracked && it.requestId !in waiting }
}
