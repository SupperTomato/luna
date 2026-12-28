package dev.hermeskotlin.ui.magpie

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.magpie.LiveChat
import dev.hermeskotlin.core.magpie.LiveLoopChat
import dev.hermeskotlin.core.magpie.LiveReply
import dev.hermeskotlin.core.magpie.LiveRequest
import dev.hermeskotlin.core.magpie.livePhaseCounts
import dev.hermeskotlin.core.magpie.overviewEpochMs
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

// What the Live tab knows apart from how it draws it, and what other tabs share of it: the clock that moves the timers,
// words for a request's phase and speed, and the requests that have ended since the page was opened.

/** Now, in epoch ms, moved on every [stepMs] while shown: the Live tab's timers run between readings. */
@Composable
internal fun rememberLiveClock(stepMs: Long = 1000): Long {
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(stepMs) {
        while (true) {
            delay(stepMs)
            now = Clock.System.now().toEpochMilliseconds()
        }
    }
    return now
}

/** [ms] as an [Instant], for the kit's ago and until words. */
internal fun liveInstant(ms: Long): Instant = Instant.fromEpochMilliseconds(ms)

/** A running timer: "42s", "3m 05s", "1h 02m". */
internal fun liveElapsed(ms: Long): String {
    if (ms < 0) return "—"
    val s = ms / 1000
    val m = s / 60
    return when {
        s < 60 -> "${s}s"
        m < 60 -> "${m}m ${(s % 60).toString().padStart(2, '0')}s"
        else -> "${m / 60}h ${(m % 60).toString().padStart(2, '0')}m"
    }
}

/** Output speed: "142 tok/s", "38.5 tok/s". */
internal fun liveTps(value: Double): String = (if (value >= 100) value.roundToLong().toString() else magpieFixed(value, 1)) + " tok/s"

/** A wait as the desktop page writes it: "850 ms", "4.8 s", "12 s", "2.5 min". */
internal fun liveSeconds(ms: Double?): String = when {
    ms == null || ms.isNaN() -> "—"
    ms < 1000 -> "${ms.roundToLong()} ms"
    ms < 120_000 -> magpieFixed(ms / 1000, if (ms < 10_000) 1 else 0) + " s"
    else -> magpieFixed(ms / 60_000, 1) + " min"
}

/** A share with one decimal, two under 1%: "0.48%", "4.2%". */
internal fun livePercent(fraction: Double?): String =
    magpiePercent(fraction, if (fraction != null && fraction > 0 && fraction < 0.01) 2 else 1)

/** The clock time of [ms] on this device: "14:05" or "2:05 PM". */
@Composable
internal fun liveClockTime(ms: Long): String = clockTime(localMoment(ms), uses24HourClock(), TimeWords.current)

/** A chat's name: its title, else "Chat" and the start of its id. */
@Composable
internal fun liveChatName(title: String, chat: String): String = when {
    title.isNotBlank() -> title
    chat.isNotBlank() -> stringResource(Res.string.magpie_live_chat_short, chat.take(6))
    else -> stringResource(Res.string.magpie_live_chat_unnamed)
}

/** A request's phase in words. */
@Composable
internal fun livePhaseName(phase: String): String = stringResource(
    when (phase) {
        "waiting" -> Res.string.magpie_live_phase_waiting
        "thinking" -> Res.string.magpie_live_phase_thinking
        "answering" -> Res.string.magpie_live_phase_answering
        "tool" -> Res.string.magpie_live_phase_tool
        else -> Res.string.magpie_live_phase_working
    },
)

/** How much of a request's moon is lit in each phase: it waxes from the first wait to the answer. */
internal fun livePhaseLit(phase: String): Float = when (phase) {
    "waiting" -> 0.12f
    "answering" -> 0.8f
    else -> 0.5f
}

/** "1 thinking", "2 answering" for the requests in flight. */
@Composable
internal fun livePhaseSummary(items: List<LiveRequest>): List<String> =
    livePhaseCounts(items).map { (phase, n) -> "$n ${livePhaseName(phase).lowercase()}" }

/**
 * A request that was seen under way and no longer is: what it was, how long it had run when it was last seen ([ms]), and
 * when it was found gone ([at], epoch ms).
 */
internal data class LiveDone(val request: LiveRequest, val ms: Long, val at: Long)

/** How many of them the Live tab keeps. */
private const val DONE_KEPT = 12

/** Between two readings further apart than this nobody saw when a request ended, so nothing is said of it. */
private const val DONE_WITHIN_MS = 90_000L

/**
 * What has ended while the Live tab is open, newest first: Hermes's requests of one reading ([before]) that the next one
 * ([now]) no longer has, in front of those [kept] so far. How they ended a reading doesn't say.
 */
internal fun liveDone(kept: List<LiveDone>, before: LiveReply?, now: LiveReply): List<LiveDone> {
    if (before == null) return kept
    val from = overviewEpochMs(before.fetchedAt) ?: return kept
    val at = overviewEpochMs(now.fetchedAt) ?: return kept
    if (at <= from || at - from > DONE_WITHIN_MS) return kept
    val running = now.hermes.inflight.map { it.id }.toSet()
    val ended = before.hermes.inflight.filter { it.id.isNotBlank() && it.id !in running }.map { LiveDone(it, it.elapsedMs, at) }
    return (ended + kept).distinctBy { it.request.id }.take(DONE_KEPT)
}

/** A chat of the last ten minutes ([chat]) with what Magpie caught of its loops ([loop]); either can be all there is of it. */
internal class LiveChatLine(val chat: LiveChat?, val loop: LiveLoopChat?)

/** The [chats] of the last ten minutes, those Magpie caught looping ([loops]) first, each once. */
internal fun liveChatLines(chats: List<LiveChat>, loops: List<LiveLoopChat>): List<LiveChatLine> {
    val looping = loops.map { loop -> LiveChatLine(chats.firstOrNull { loop.chat.isNotBlank() && it.chat == loop.chat }, loop) }
    val told = looping.mapNotNull { it.chat }
    return looping + chats.filter { chat -> told.none { it === chat } }.map { LiveChatLine(it, null) }
}
