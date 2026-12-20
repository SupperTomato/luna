package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.MESSAGE_AGENT_TOOL
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.magpie.MagpieApi
import dev.hermeskotlin.core.magpie.MagpieServedBy5
import dev.hermeskotlin.core.magpie.RequestsReply
import dev.hermeskotlin.core.magpie.ServedBy5
import dev.hermeskotlin.core.magpie.ServedTurn5
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.composer3.LocalComposer3Chat
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Under a finished reply, beside its speed: "via <provider>", the provider Magpie's request log says served the turn
 * (Settings › Chats & models › Show which provider served a reply; off by default). Only for a turn this device
 * watched (its model and times are known) within the last day; nothing when the match is unsure or the gateway has
 * no Magpie page plugin.
 */
@Composable
internal fun MagpieServedBy5Label(message: ChatMessage.Assistant, modifier: Modifier = Modifier) {
    if (message.streaming || !LocalAppSettings.current.chat5.magpieServedBy) return
    val chat = LocalComposer3Chat.current ?: return
    val turn = remember(message.key, message.timestamp, message.seconds, message.answeredBy) { servedTurn5(message) } ?: return
    var providers by remember(message.key, turn) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(message.key, turn, chat.gateway, chat.profile) {
        providers = MagpieServedBy5Reads.providers(chat.gateway, chat.profile, turn)
    }
    val shown = providers?.takeIf { it.isNotEmpty() } ?: return
    MagpieServedBy5Text(stringResource(Res.string.chat5_served_via, shown.joinToString(" → ")), modifier)
}

@Composable
internal fun MagpieServedBy5Text(words: String, modifier: Modifier = Modifier) {
    Text(
        words,
        style = Theme[typography][caption].let { it.copy(fontFamily = Theme[typography][code].fontFamily, fontSize = it.fontSize * 0.92f) },
        color = Theme[colors][textMuted],
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth(),
    )
}

/** A watched turn as the matcher takes it; null when it can't be matched (read back, no model, too old). */
internal fun servedTurn5(message: ChatMessage.Assistant, nowSeconds: Double = Clock.System.now().toEpochMilliseconds() / 1000.0): ServedTurn5? {
    val model = message.answeredBy?.takeIf { it.isNotBlank() } ?: return null
    val end = message.timestamp?.takeIf { it > 0 } ?: return null
    val length = message.seconds?.takeIf { it >= 0 } ?: return null
    if (nowSeconds - end > 23 * 3600) return null
    val steps = message.tools.count { it.name != MESSAGE_AGENT_TOOL }
    return ServedTurn5(model, end - length, end, calls = steps + 1)
}

/**
 * The request log, read at most once each [FRESH_MS] per gateway and profile for every reply on screen, and again for
 * a turn that ended after the last read (the log may not have had it yet).
 */
internal object MagpieServedBy5Reads {
    private const val FRESH_MS = 30_000L

    /** How long after a turn its rows can take to reach the log. */
    private const val SETTLE_MS = 3_000L

    private class Read(val at: Long, val rows: RequestsReply?)

    private val lock = Mutex()
    private val reads = mutableMapOf<String, Read>()

    suspend fun providers(gateway: GatewayUrl, profile: String?, turn: ServedTurn5): List<String> = try {
        val now = Clock.System.now().toEpochMilliseconds()
        val wait = (turn.endedAt * 1000).toLong() + SETTLE_MS - now
        if (wait > 0) delay(wait)
        val reply = read(gateway, profile, turn)
        when (val found = reply?.let { MagpieServedBy5.match(it.rows, turn, localOffsetSeconds(), pageFull = it.rows.size >= MagpieServedBy5.PAGE) }) {
            is ServedBy5.Match -> found.providers
            else -> emptyList()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private suspend fun read(gateway: GatewayUrl, profile: String?, turn: ServedTurn5): RequestsReply? = lock.withLock {
        val key = "$gateway|${profile.orEmpty()}"
        val now = Clock.System.now().toEpochMilliseconds()
        reads[key]?.takeIf { now - it.at < FRESH_MS && it.at >= (turn.endedAt * 1000).toLong() + SETTLE_MS }?.let { return@withLock it.rows }
        val api = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<MagpieApi>() }.getOrNull() ?: return@withLock null
        val rows = when (val got = api.get(gateway, "usage-requests", MagpieServedBy5.QUERY, profile)) {
            is ApiResult.Success -> runCatching { got.value.decodeMagpie<RequestsReply>() }.getOrNull()
            else -> null
        }
        reads[key] = Read(now, rows)
        rows
    }

    /** How far this device's wall clock is ahead of UTC, in seconds, to the quarter hour. */
    internal fun localOffsetSeconds(nowMillis: Long = Clock.System.now().toEpochMilliseconds()): Long {
        val local = localMoment(nowMillis)
        val localSeconds = local.epochDay * 86_400 + local.hour * 3_600 + local.minute * 60
        val utcSeconds = nowMillis / 1000 - (nowMillis / 1000).mod(60L)
        val quarter = 900.0
        return (kotlin.math.round((localSeconds - utcSeconds) / quarter) * quarter).toLong()
    }
}
