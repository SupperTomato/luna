package dev.hermeskotlin.core.magpie

import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * One finished turn as this device knows it: the model that wrote it, when it ran (epoch seconds), and at most how many
 * model calls it made (its tool steps plus one: parallel tool calls make it an upper bound).
 */
data class ServedTurn5(val model: String?, val startedAt: Double, val endedAt: Double, val calls: Int)

/** What Magpie's request log says served a turn. */
sealed interface ServedBy5 {
    /** The providers that served its calls, in the order they did (at most four). */
    data class Match(val providers: List<String>) : ServedBy5

    /** Rows are there, but they can't be pinned on this turn (another chat ran then, too many providers, the log page doesn't reach back far enough). */
    data object Unsure : ServedBy5

    /** Nothing in the log for it: the model doesn't go through Magpie, or the log hasn't got it yet. */
    data object None : ServedBy5
}

/**
 * Matches a turn to Magpie's request log (`usage-requests` [rows], newest first as the plugin sends them):
 *  - a row belongs to the turn when its time falls in the turn's span, widened by [SLACK_SECONDS] each side for the
 *    gap between this device's clock and the gateway's, and its model is the turn's (the row's model, display name or
 *    requested model, with any `provider/` prefix dropped, equal or one ending with the other);
 *  - only answered rows count (not failed attempts a retry or fallback followed, not canceled ones); rows without
 *    `served_by` add nothing;
 *  - it's [ServedBy5.Unsure] when more answered rows match than the turn made calls (each call ends in one answered
 *    row: another chat or an auxiliary call on the same model ran at the same time), when more than four providers
 *    did, or when the page is full and its oldest row is newer than the turn's start (the log page doesn't reach
 *    back to it).
 * A row time without a zone is the gateway's wall time, taken as this device's ([localOffsetSeconds]), as the Magpie
 * page in the desktop app reads it.
 */
object MagpieServedBy5 {
    const val SLACK_SECONDS = 10.0
    const val PAGE = 100
    const val MAX_PROVIDERS = 4

    fun match(rows: List<RequestsRow>, turn: ServedTurn5, localOffsetSeconds: Long, pageFull: Boolean = rows.size >= PAGE): ServedBy5 {
        if (turn.endedAt <= 0 || turn.startedAt > turn.endedAt) return ServedBy5.None
        val timed = rows.mapNotNull { row -> epochSeconds(row.t, localOffsetSeconds)?.let { row to it } }
        if (pageFull && timed.isNotEmpty() && timed.minOf { it.second } > turn.startedAt - SLACK_SECONDS) return ServedBy5.Unsure
        val from = turn.startedAt - SLACK_SECONDS
        val to = turn.endedAt + SLACK_SECONDS
        val mine = timed.filter { (row, at) ->
            at in from..to && row.ok && !row.isCanceled && (turn.model == null || sameModel(turn.model, row))
        }.sortedBy { it.second }
        if (mine.isEmpty()) return ServedBy5.None
        if (mine.size > turn.calls.coerceAtLeast(1)) return ServedBy5.Unsure
        val providers = mine.map { it.first.servedBy.trim() }.filter { it.isNotEmpty() }.distinct()
        if (providers.isEmpty()) return ServedBy5.None
        if (providers.size > MAX_PROVIDERS) return ServedBy5.Unsure
        return ServedBy5.Match(providers)
    }

    /** [t] as epoch seconds; one without a zone is wall time [localOffsetSeconds] ahead of UTC. Null when unreadable. */
    @OptIn(ExperimentalTime::class)
    fun epochSeconds(t: String, localOffsetSeconds: Long): Double? {
        val raw = t.trim().replace(' ', 'T').takeIf { it.length >= 16 } ?: return null
        val zoned = Regex("""(Z|[+-]\d\d:?\d\d)$""").containsMatchIn(raw)
        val instant = runCatching { Instant.parse(if (zoned) raw else raw + "Z") }.getOrNull() ?: return null
        val seconds = instant.toEpochMilliseconds() / 1000.0
        return if (zoned) seconds else seconds - localOffsetSeconds
    }

    internal fun sameModel(model: String, row: RequestsRow): Boolean {
        val wanted = bare(model).takeIf { it.isNotEmpty() } ?: return true
        return listOf(row.model, row.modelName, row.requested).map(::bare).filter { it.isNotEmpty() }
            .any { it == wanted || it.endsWith(wanted) || wanted.endsWith(it) }
    }

    private fun bare(name: String): String = name.trim().lowercase().substringAfterLast('/')

    /** The query that reads the newest page of the log. */
    val QUERY: Map<String, String> = mapOf("offset" to "0", "limit" to PAGE.toString(), "days" to "1", "status" to "all")
}
