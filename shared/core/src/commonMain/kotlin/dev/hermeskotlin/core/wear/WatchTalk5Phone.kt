package dev.hermeskotlin.core.wear

import dev.hermeskotlin.wearlink.ReplyUpdate
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/*
 * B3-1, the phone's side of the watch riding out gaps in the link: each ask id is answered once (a turn the watch held
 * and sent again after a gap may have gone the first time), and a turn's last update is kept a while so a watch that
 * missed it across a gap gets it again when it asks ([TurnCheck], WatchTalk5.kt).
 */

/** The ask ids the phone has taken lately; [first] is true only the first time one comes. Used under the relay's turn lock. */
class WatchSeenAsks(private val keep: Int = KEEP) {
    private val seen = LinkedHashSet<String>()

    fun first(askId: String): Boolean {
        if (!seen.add(askId)) return false
        while (seen.size > keep) seen.remove(seen.first())
        return true
    }

    companion object {
        const val KEEP = 64
    }
}

/** The last update told for each of the latest few asks, for a watch that asks after one ([TurnCheck]). */
@OptIn(ExperimentalAtomicApi::class)
class WatchLastReplies(private val keep: Int = KEEP) {
    private val last = AtomicReference<List<ReplyUpdate>>(emptyList())

    fun note(update: ReplyUpdate) {
        while (true) {
            val before = last.load()
            val after = (before.filterNot { it.askId == update.askId } + update).takeLast(keep)
            if (last.compareAndSet(before, after)) return
        }
    }

    /** The last update told for [askId], if it's one of the latest few. */
    fun of(askId: String): ReplyUpdate? = last.load().lastOrNull { it.askId == askId }

    companion object {
        const val KEEP = 8
    }
}
