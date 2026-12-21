package dev.hermeskotlin.core.insights

/** How many days a recap covers: the 365 ending today. */
const val YEAR_RECAP5_DAYS = 365

/** One day of the heat map: its date (days since 1970-01-01), tokens, calls, and a level 0 (none) to 4 (busiest). */
data class YearRecap5Day(val epochDay: Long, val tokens: Long, val calls: Int, val level: Int)

/** The most used model, tool or skill: its name, its count (tokens for a model) and its share in percent. */
data class YearRecap5Top(val name: String, val value: Long, val percent: Int)

/**
 * A year of use from Insights' report over [YEAR_RECAP5_DAYS] days: totals, active days, the best streak, the peak
 * day, the top model, tool and skill, and a heat map of every day. Adapted from Hy4ri/hermes-mobile (Apache-2.0)
 * data/wrapped/Wrapped2026Summary.kt (`buildWrapped2026Summary`): the same day levels by rank, streak and peak rules.
 */
data class YearRecap5(
    val firstDay: Long,
    val lastDay: Long,
    val tokens: Long,
    val cacheReadTokens: Long,
    val sessions: Int,
    val apiCalls: Int,
    val toolCalls: Long,
    val cost: Double,
    val activeDays: Int,
    val bestStreak: Int,
    val peakDay: Long?,
    val peakDayTokens: Long,
    val firstActiveDay: Long?,
    val days: List<YearRecap5Day>,
    val topModel: YearRecap5Top?,
    val topTool: YearRecap5Top?,
    val topSkill: YearRecap5Top?,
) {
    /** Anything at all to show. */
    val hasHistory: Boolean get() = activeDays > 0 || tokens > 0 || sessions > 0 || apiCalls > 0

    /** Use began well into the period: the recap says it covers less than a year. */
    val partialYear: Boolean get() = firstActiveDay != null && firstActiveDay > firstDay + 14

    val tokensPerSession: Long get() = if (sessions > 0) tokens / sessions else 0

    /** Only the numbers, for the picture to share: no model, tool or skill names, no gateway, no chat. */
    fun shareFigures(): YearRecap5Share = YearRecap5Share(
        firstDay = firstDay,
        lastDay = lastDay,
        tokens = tokens,
        sessions = sessions,
        apiCalls = apiCalls,
        toolCalls = toolCalls,
        activeDays = activeDays,
        bestStreak = bestStreak,
        peakDay = peakDay,
        peakDayTokens = peakDayTokens,
        levels = days.map { it.level },
    )

    companion object {
        /** The recap of [report] (a 365-day Insights report) for the 365 days ending on [today] (days since 1970). */
        fun of(report: UsageReport, today: Long): YearRecap5 {
            val last = report.daily.mapNotNull { epochDayOf(it.day) }.maxOrNull()?.let { maxOf(it, today) } ?: today
            val first = last - YEAR_RECAP5_DAYS + 1
            data class Totals(val tokens: Long, val calls: Int)
            val byDay = HashMap<Long, Totals>()
            for (d in report.daily) {
                val day = epochDayOf(d.day) ?: continue
                if (day < first || day > last) continue
                val prev = byDay[day]
                byDay[day] = Totals(
                    (prev?.tokens ?: 0) + d.inputTokens.coerceAtLeast(0) + d.outputTokens.coerceAtLeast(0),
                    (prev?.calls ?: 0) + d.apiCalls.coerceAtLeast(0),
                )
            }
            // A day's level is its rank among the active days, so one huge day doesn't leave the rest pale.
            val scores = byDay.values.map { if (it.tokens > 0) it.tokens else it.calls.toLong() }.filter { it > 0 }.sorted()
            fun level(t: Totals?): Int {
                val score = t?.let { if (it.tokens > 0) it.tokens else it.calls.toLong() } ?: 0
                if (score <= 0 || scores.isEmpty()) return 0
                val rank = scores.indexOfFirst { it >= score }.coerceAtLeast(0)
                val ratio = (rank + 1).toDouble() / scores.size
                return when {
                    ratio <= 0.25 -> 1
                    ratio <= 0.50 -> 2
                    ratio <= 0.78 -> 3
                    else -> 4
                }
            }
            val days = (first..last).map { day ->
                val t = byDay[day]
                YearRecap5Day(day, t?.tokens ?: 0, t?.calls ?: 0, level(t))
            }
            var active = 0
            var streak = 0
            var best = 0
            var peak: Long? = null
            var peakTokens = 0L
            var peakCalls = 0
            var firstActive: Long? = null
            for (d in days) {
                if (d.tokens > 0 || d.calls > 0) {
                    if (firstActive == null) firstActive = d.epochDay
                    active++
                    streak++
                    if (streak > best) best = streak
                    if (d.tokens > peakTokens || (d.tokens == peakTokens && d.tokens == 0L && d.calls > peakCalls)) {
                        peak = d.epochDay
                        peakTokens = d.tokens
                        peakCalls = d.calls
                    }
                } else {
                    streak = 0
                }
            }
            val totals = report.totals
            val tokens = totals.input.coerceAtLeast(0) + totals.output.coerceAtLeast(0)
            val modelTokens = report.byModel.sumOf { it.tokens.coerceAtLeast(0) }.coerceAtLeast(tokens).coerceAtLeast(1)
            val topModel = report.byModel.filter { it.model.isNotBlank() && it.tokens > 0 }.maxByOrNull { it.tokens }
                ?.let { YearRecap5Top(it.model, it.tokens, (it.tokens * 100 / modelTokens).toInt().coerceIn(0, 100)) }
            val toolTotal = report.tools.sumOf { it.count.coerceAtLeast(0).toLong() }
            val topTool = report.tools.filter { it.tool.isNotBlank() && it.count > 0 }.maxByOrNull { it.count }
                ?.let { YearRecap5Top(it.tool, it.count.toLong(), (it.count * 100 / toolTotal.coerceAtLeast(1)).toInt().coerceIn(0, 100)) }
            val skillTotal = report.topSkills.sumOf { it.count.coerceAtLeast(0).toLong() }.coerceAtLeast(1)
            val topSkill = report.topSkills.filter { it.skill.isNotBlank() && it.count > 0 }.maxByOrNull { it.count }
                ?.let { YearRecap5Top(it.skill, it.count.toLong(), (it.count * 100 / skillTotal).toInt().coerceIn(0, 100)) }
            return YearRecap5(
                firstDay = first,
                lastDay = last,
                tokens = tokens,
                cacheReadTokens = totals.cacheRead.coerceAtLeast(0),
                sessions = totals.sessions.coerceAtLeast(0),
                apiCalls = totals.apiCalls.takeIf { it > 0 } ?: byDay.values.sumOf { it.calls },
                toolCalls = toolTotal,
                cost = totals.cost,
                activeDays = active,
                bestStreak = best,
                peakDay = peak,
                peakDayTokens = peakTokens,
                firstActiveDay = firstActive,
                days = days,
                topModel = topModel,
                topTool = topTool,
                topSkill = topSkill,
            )
        }

        /** Whether [epochDay] falls in the recap season (December, and the first week of January). */
        fun inSeason(epochDay: Long): Boolean {
            val iso = isoDateOf(epochDay)
            val month = iso.substring(5, 7).toInt()
            val day = iso.substring(8, 10).toInt()
            return month == 12 || (month == 1 && day <= 7)
        }
    }
}

/** What the picture to share holds: numbers and the heat map's levels, nothing else. */
data class YearRecap5Share(
    val firstDay: Long,
    val lastDay: Long,
    val tokens: Long,
    val sessions: Int,
    val apiCalls: Int,
    val toolCalls: Long,
    val activeDays: Int,
    val bestStreak: Int,
    val peakDay: Long?,
    val peakDayTokens: Long,
    val levels: List<Int>,
)

/** Day of week of [epochDay], 0 = Monday … 6 = Sunday (1970-01-01 was a Thursday). */
fun yearRecap5Weekday(epochDay: Long): Int = (((epochDay + 3) % 7 + 7) % 7).toInt()
