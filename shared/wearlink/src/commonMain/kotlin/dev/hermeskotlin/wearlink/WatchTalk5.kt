package dev.hermeskotlin.wearlink

import kotlinx.serialization.Serializable

/*
 * Talk on the watch, round 5 (watchwake5's follow-ups): the phone's settings for the watch's talk that ride with its
 * status ([PhoneStatus.talk5]), and the watch's check on a turn after a gap in the link ([TurnCheck]). All new: an
 * older phone sends no settings (the watch keeps its own defaults, all off) and ignores a check.
 */

/**
 * The watch's talk settings as the phone sets them. [holdTurns] (B3-1): a turn said while the phone is out of reach is
 * held on the watch for up to a minute and sent once the phone answers again; off until it has run on a watch.
 */
@Serializable
data class WatchTalk5Settings(
    val holdTurns: Boolean = false,
    /** B1-8: the quick prompts the phone picked for the watch, in order; none by default. */
    val prompts: List<WatchQuickPrompt> = emptyList(),
)

/** A quick prompt for the watch (B1-8): one of the composer's saved prompts, by [id], with its [label] and [text]. */
@Serializable
data class WatchQuickPrompt(val id: String, val label: String, val text: String) {
    companion object {
        /** The most the watch offers. */
        const val MAX = 8

        /** The most the tile shows. */
        const val TILE = 3
    }
}

/** Talk on the watch's Data Layer paths, under [WearPaths.PREFIX]. */
object WatchTalk5Paths {
    /** Watch → phone: how does turn [TurnCheck.askId] stand? The phone tells its last update again, if it has it. */
    const val TURN_CHECK = "/luna/t5/turn/check"
}

/** The watch asks after the turn [askId] (it heard nothing of it for a while, across a gap in the link). */
@Serializable
data class TurnCheck(val askId: String)
