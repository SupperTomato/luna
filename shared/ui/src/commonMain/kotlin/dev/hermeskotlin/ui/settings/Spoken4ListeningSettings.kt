package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Gauge
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.voice.Spoken4QueueEntry
import dev.hermeskotlin.ui.voice.ReadAloudState
import dev.hermeskotlin.ui.voice.spoken4Listening
import dev.hermeskotlin.ui.voice.spoken4SpeedKey
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Settings › Voice › Read aloud: whether a reply is kept for later instead of read at once, and the list of those kept. */
@Composable
internal fun Spoken4ListeningSettings(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, address: String) {
    val listening = remember { spoken4Listening() }
    val gateway = remember(address) { GatewayUrl.parseOrNull(address) } ?: return
    listening ?: return
    val scope = rememberCoroutineScope()
    val queued by listening.queue.entries.collectAsState()
    val current by listening.playing.collectAsState()
    val reading by listening.reading.collectAsState()
    val connection by listening.connectionState.collectAsState()
    LaunchedEffect(listening) { listening.queue.load() }
    val entries = queued.filter { it.gateway == gateway.value }
    Spoken4ListeningRows(settings, onUpdate, entries, current, reading, (connection as? ConnectionState.Connected)?.gateway == gateway,
        { listening.play(gateway) }, listening::pause, listening::resume, listening::stop, { entry -> scope.launch { listening.remove(entry) } })
}

/** The switch, then the list as drawn: the keys that play it, and a line per reply with how far it has been read. */
@Composable
internal fun Spoken4ListeningRows(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    entries: List<Spoken4QueueEntry>,
    current: Spoken4QueueEntry?,
    reading: ReadAloudState,
    connected: Boolean,
    play: () -> Unit,
    pause: () -> Unit,
    resume: () -> Unit,
    stop: () -> Unit,
    remove: (Spoken4QueueEntry) -> Unit,
) {
    Divider()
    SwitchRow(stringResource(Res.string.spoken4_queue_switch), stringResource(Res.string.spoken4_queue_detail),
        settings.spoken4.queueInsteadOfReading, { on -> onUpdate { it.copy(spoken4 = it.spoken4.copy(queueInsteadOfReading = on)) } })
    if (LocalLunaSettingsRecorder.current != null) return
    if (entries.isEmpty()) {
        DeviceNote(stringResource(Res.string.spoken4_queue_empty))
        return
    }
    Divider()
    DevicePart(stringResource(Res.string.spoken4_queue_title), if (connected) null else stringResource(Res.string.moon_device_queue_offline))
    reading.error?.let { DeviceState(Status.Error, it) }
    DeviceKeys {
        val held = reading.key == null || reading.paused
        Button(
            stringResource(
                when {
                    reading.paused -> Res.string.chat_resume_reading
                    reading.key != null -> Res.string.chat_pause_reading
                    else -> Res.string.spoken4_queue_play
                },
            ),
            onClick = {
                when {
                    reading.paused -> resume()
                    reading.key != null -> pause()
                    else -> play()
                }
            },
            enabled = connected,
            leadingIcon = if (held) Glyphs.Play else Glyphs.Pause,
        )
        if (reading.key != null) Button(stringResource(Res.string.chat_stop_reading), stop, variant = ButtonVariant.Secondary)
    }
    for (entry in entries) {
        val playing = current?.takeIf { it.sameReply(entry) }
        val key = spoken4SpeedKey(entry.gateway, entry.profile)
        Spoken4QueueRow(
            entry = entry,
            paragraph = (playing?.next ?: entry.next) + 1,
            beingRead = playing != null && reading.key != null,
            speed = settings.spoken4.listenSpeeds[key] ?: settings.voiceOutput3.readAloudSpeed,
            onSpeed = { speed -> onUpdate { it.copy(spoken4 = it.spoken4.copy(listenSpeeds = it.spoken4.listenSpeeds + (key to speed))) } },
            onRemove = { remove(entry) },
        )
    }
}

/**
 * A reply that waits to be read: its opening words, how far it has been read, which its moon shows too, and in its menu
 * the speed (the same for every reply of that bot) and Remove.
 */
@Composable
private fun Spoken4QueueRow(entry: Spoken4QueueEntry, paragraph: Int, beingRead: Boolean, speed: Float, onSpeed: (Float) -> Unit, onRemove: () -> Unit) {
    val opening = entry.paragraphs.first()
    val all = entry.paragraphs.size
    // No room after the menu's key: it brings its own.
    Row(
        Modifier.fillMaxWidth().padding(start = LunaRowInset, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(LunaMarkColumn)) {
            PhaseMark((paragraph - 1f) / all, size = 18.dp, tone = if (beingRead) PhaseTone.Working else PhaseTone.Lit)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(opening, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(if (beingRead) Res.string.moon_device_queue_reading else Res.string.moon_device_queue_place, paragraph, all, speechStepLabel(speed)),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
            )
        }
        val removing = stringResource(Res.string.spoken4_queue_remove)
        val speeds = SPOKEN4_SPEEDS.map { it to stringResource(Res.string.moon_device_read_at, speechStepLabel(it)) }
        DeviceMore(opening.take(OPENING_SAID)) { close ->
            for ((step, words) in speeds) {
                MenuChoice(words, Glyphs.Gauge, selected = step == speed, onClick = {
                    close()
                    onSpeed(step)
                })
            }
            MenuAction(removing, Glyphs.Trash2) {
                close()
                onRemove()
            }
        }
    }
}

/** The speeds a waiting reply can be read at. */
private val SPOKEN4_SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/** How much of a reply's opening a screen reader hears on its menu's key. */
private const val OPENING_SAID = 60
