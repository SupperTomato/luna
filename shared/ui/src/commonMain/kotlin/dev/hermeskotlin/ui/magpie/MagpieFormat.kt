package dev.hermeskotlin.ui.magpie

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.magpie.privacyDate
import dev.hermeskotlin.ui.chat.usd
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** [value] with [digits] decimals, without a locale: "3.14", "-0.50", "12". */
internal fun magpieFixed(value: Double, digits: Int = 1): String {
    if (value.isNaN() || value.isInfinite()) return "—"
    if (digits <= 0) return value.roundToLong().toString()
    val scale = 10.0.pow(digits)
    val scaled = (abs(value) * scale).roundToLong()
    val whole = scaled / scale.toLong()
    val part = (scaled % scale.toLong()).toString().padStart(digits, '0')
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    return "$sign$whole.$part"
}

/** Dollars as the app writes them: "$0.42", "<$0.01"; from ten thousand, "$12.3K". */
internal fun magpieUsd(amount: Double?): String = when {
    amount == null || amount.isNaN() -> "—"
    abs(amount) >= 10_000 -> "$" + compactCount(amount.roundToLong())
    else -> usd(amount)
}

/** A count, compact past a thousand: "950", "12.4k", "3.1M", "20.9B". */
internal fun magpieCount(n: Long?): String = when {
    n == null -> "—"
    abs(n) >= 1_000_000_000 -> magpieFixed(n / 1_000_000_000.0, if (abs(n) >= 100_000_000_000) 0 else 1).removeSuffix(".0") + "B"
    else -> compactCount(n)
}

internal fun magpieCount(n: Int?): String = magpieCount(n?.toLong())

/** A share: 0.423 as "42%", with [digits] decimals when asked. */
internal fun magpiePercent(fraction: Double?, digits: Int = 0): String =
    if (fraction == null || fraction.isNaN()) "—" else magpieFixed(fraction * 100, digits) + "%"

/** How much something changed, [change] being a fraction of what it was before: "16%", or "12×" from ten times on. */
internal fun magpieChangeSize(change: Double): String =
    abs(change).let { if (it >= 10) "${it.roundToLong()}×" else "${(it * 100).roundToLong()}%" }

/** A [change] against before (see [magpieChangeSize]) in words: "16% more", "8% less", or "about the same" when it is hardly one. */
@Composable
internal fun magpieChange(change: Double): String = when {
    abs(change) < 0.02 -> stringResource(Res.string.moon_magpiea_same)
    change > 0 -> stringResource(Res.string.moon_magpiea_more, magpieChangeSize(change))
    else -> stringResource(Res.string.moon_magpiea_less, magpieChangeSize(change))
}

/** What is left of an allowance of which [used] percent are gone, in words: "14% left", "used up", "no limit". */
@Composable
internal fun magpieLeft(used: Double?, unlimited: Boolean = false): String = when {
    unlimited -> stringResource(Res.string.moon_magpiea_no_limit)
    used == null || used.isNaN() -> "—"
    used >= 99.5 -> stringResource(Res.string.moon_magpiea_used_up)
    else -> stringResource(Res.string.moon_magpiea_left, "${(100 - used).roundToLong().coerceIn(1, 100)}%")
}

/** Whose account it is: a [provider]'s name with the start of the masked [account] after it, "Acme (sam…)", or the one that is known; empty when neither is. */
internal fun magpieAccountName(provider: String, account: String): String {
    val who = account.removeSuffix("…").ifBlank { null }?.let { "$it…" }
    return when {
        who == null -> provider
        provider.isBlank() -> who
        else -> "$provider ($who)"
    }
}

/** A time span from milliseconds: "850 ms", "2.4 s", "3 min 5 s", "2 h 10 min", "3 d 4 h". */
internal fun magpieDuration(ms: Double?): String {
    if (ms == null || ms.isNaN() || ms < 0) return "—"
    val seconds = ms / 1000
    return when {
        ms < 1000 -> "${ms.roundToLong()} ms"
        seconds < 60 -> magpieFixed(seconds, if (seconds < 10) 1 else 0) + " s"
        seconds < 3600 -> "${(seconds / 60).toLong()} min ${(seconds % 60).toLong()} s"
        seconds < 86_400 -> "${(seconds / 3600).toLong()} h ${((seconds % 3600) / 60).toLong()} min"
        else -> "${(seconds / 86_400).toLong()} d ${((seconds % 86_400) / 3600).toLong()} h"
    }
}

/** Bytes: "512 B", "12.4 KB", "3.1 MB". */
internal fun magpieBytes(bytes: Long?): String = when {
    bytes == null || bytes < 0 -> "—"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> magpieFixed(bytes / 1024.0, 1) + " KB"
    bytes < 1024L * 1024 * 1024 -> magpieFixed(bytes / (1024.0 * 1024), 1) + " MB"
    else -> magpieFixed(bytes / (1024.0 * 1024 * 1024), 1) + " GB"
}

/**
 * A time the plugin wrote: ISO 8601 ("2026-12-17T02:14:31.38+00:00", a date alone counting as its midnight UTC), or
 * epoch seconds or milliseconds as a number. Null when it's none of those.
 */
@OptIn(ExperimentalTime::class)
internal fun magpieInstant(text: String?): Instant? {
    val value = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    value.toDoubleOrNull()?.let { number ->
        val millis = if (number > 100_000_000_000) number else number * 1000
        return Instant.fromEpochMilliseconds(millis.roundToLong())
    }
    val iso = if (value.length == 10 && value[4] == '-') value + "T00:00:00Z" else value
    return runCatching { Instant.parse(iso) }.getOrNull()
        // Without a zone, as UTC.
        ?: runCatching { Instant.parse(iso + "Z") }.getOrNull()
}

/** A day the plugin wrote ("2026-12-14") in the reader's own words, "Dec 14"; the text itself when it isn't a date. */
internal fun magpieDay(day: String): String {
    val date = privacyDate(day) ?: return day
    val words = TimeWords.current
    return fill(words.monthDay, words.monthsShort[date.month - 1], date.day)
}

/** How long ago [text] (see [magpieInstant]) was, in words: "just now", "5 min ago", "3 h ago", "2 d ago". */
@OptIn(ExperimentalTime::class)
@Composable
internal fun magpieAgo(text: String?, now: Instant = Clock.System.now()): String {
    val at = magpieInstant(text) ?: return "—"
    val seconds = (now - at).inWholeSeconds
    return when {
        seconds < 45 -> stringResource(Res.string.magpie_just_now)
        seconds < 3600 -> stringResource(Res.string.magpie_minutes_ago, ((seconds + 30) / 60).toInt().coerceAtLeast(1))
        seconds < 86_400 -> stringResource(Res.string.magpie_hours_ago, (seconds / 3600).toInt())
        else -> stringResource(Res.string.magpie_days_ago, (seconds / 86_400).toInt())
    }
}

/**
 * How long until [text] (see [magpieInstant]), in words: "in 5 min", "in 3 h 10 min"; "now" once it's passed.
 * For quota resets.
 */
@OptIn(ExperimentalTime::class)
@Composable
internal fun magpieUntil(text: String?, now: Instant = Clock.System.now()): String {
    val at = magpieInstant(text) ?: return "—"
    val seconds = (at - now).inWholeSeconds
    return if (seconds <= 0) stringResource(Res.string.magpie_now) else stringResource(Res.string.magpie_in, magpieDuration(seconds * 1000.0))
}
