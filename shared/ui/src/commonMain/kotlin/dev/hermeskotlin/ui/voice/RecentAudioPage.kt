package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog as WindowDialog
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.cache.OfflineCache
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.core.voice.RecentAudioHeard
import dev.hermeskotlin.core.voice.RecentAudioItem
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.core.voice.SpokenAudio
import dev.hermeskotlin.core.voice.recentAudio
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.FolderPageFrame
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Whether the Recent audio page is open; the chat menu opens it. */
@Stable
internal class RecentAudioPanel {
    var open by mutableStateOf(false)
}

@Composable
internal fun rememberRecentAudioPanel(): RecentAudioPanel = remember { RecentAudioPanel() }

/** The chat menu's row: Recent audio. [dismiss] closes the menu first. */
@Composable
internal fun RecentAudioMenuAction(panel: RecentAudioPanel, dismiss: () -> Unit) {
    SheetAction(stringResource(Res.string.vo3_recent_audio), Glyphs.AudioLines, {
        dismiss()
        panel.open = true
    })
}

/**
 * Recent audio (R3-14-9): the clips Hermes sent in the chats last active on [gateway] for [profile], newest first, the
 * ones not yet played marked new, from this device's saved copies (so it shows at once and offline). Each plays here,
 * or opens its chat ([onOpenChat]) to reply.
 */
@Composable
internal fun RecentAudioOverlay(panel: RecentAudioPanel, gateway: GatewayUrl, profile: String?, onOpenChat: (sessionId: String, title: String?) -> Unit) {
    if (!panel.open) return
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val cache = remember(koin) { koin?.getOrNull<OfflineCache>() }
    val media = remember(koin) { koin?.getOrNull<MediaApi>() }
    val player = remember(koin) { koin?.getOrNull<SpeechPlayer>() }
    val heard = remember(koin) { koin?.getOrNull<KeyValueStore>()?.let { RecentAudioHeard(it) } }
    var items by remember(gateway, profile) { mutableStateOf<List<RecentAudioItem>?>(null) }
    LaunchedEffect(gateway, profile) {
        heard?.refresh()
        items = cache?.let { runCatching { recentAudio(it, gateway, profile) }.getOrNull() }.orEmpty()
    }
    val played by (heard?.heard ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<String>()) }).collectAsState()
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val couldnt = stringResource(Res.string.vo3_recent_audio_failed)
    fun close() {
        job?.cancel()
        panel.open = false
    }
    fun play(item: RecentAudioItem) {
        job?.cancel()
        if (playing == item.key) {
            playing = null
            return
        }
        val api = media ?: return
        val speaker = player ?: return
        playing = item.key
        problem = null
        job = scope.launch {
            try {
                when (val got = api.download(gateway, item.source.removePrefix("file://"), profile)) {
                    is ApiResult.Success -> {
                        heard?.played(item.key)
                        speaker.play(SpokenAudio(got.value, recentAudioMime(item.name)))
                    }
                    else -> problem = couldnt
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = couldnt
            } finally {
                if (playing == item.key) playing = null
            }
        }
    }
    WindowDialog(onDismissRequest = { close() }, properties = fullScreenDialogProperties()) {
        PlatformBackHandler(enabled = true, onBack = { close() })
        FolderPageFrame {
            LunaPageHead(stringResource(Res.string.vo3_recent_audio), onBack = null) {
                IconButton(Glyphs.X, contentDescription = stringResource(Res.string.vo3_recent_audio_close), onClick = { close() })
            }
            problem?.let {
                LunaVoiceNotice(Glyphs.TriangleAlert, it, Modifier.padding(start = PageGutter, end = PageGutter, bottom = 8.dp), tint = Theme[colors][danger])
            }
            val list = items
            when {
                list == null -> Unit
                list.isEmpty() -> EmptyState(Glyphs.AudioLines, stringResource(Res.string.vo3_recent_audio_empty), body = "")
                else -> {
                    val days = remember(list) { list.groupBy { it.moment?.epochDay } }
                    FadingColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        days.forEach { (day, ofDay) ->
                            ofDay.first().at?.let { at ->
                                item(key = "day-$day") { SectionLabel(dayHeading(at.toLong()), Modifier.padding(start = PageGutter, end = PageGutter, top = 14.dp, bottom = 6.dp)) }
                            }
                            items(ofDay, key = { it.key }) { item ->
                                RecentAudioRow(
                                    item = item,
                                    new = item.key !in played,
                                    playing = playing == item.key,
                                    canPlay = media != null && player != null,
                                    onPlay = { play(item) },
                                    onOpen = {
                                        scope.launch { heard?.played(item.key) }
                                        close()
                                        onOpenChat(item.sessionId, item.chatTitle)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One clip in the ledger: when it came, its name, and the chat it's from, which a press opens. One that hasn't been played
 * says so beside a full moon. The key that plays it, and stops it while it plays, stands in the column of the marks.
 */
@Composable
private fun RecentAudioRow(item: RecentAudioItem, new: Boolean, playing: Boolean, canPlay: Boolean, onPlay: () -> Unit, onOpen: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val use24Hour = uses24HourClock()
    val chat = item.chatTitle ?: stringResource(Res.string.vo3_recent_audio_untitled)
    Box(Modifier.padding(horizontal = PageCardSide), contentAlignment = Alignment.CenterEnd) {
        LedgerRow(
            // The clock alone: the day stands over its rows.
            time = item.moment?.let { ledgerTime(it, it, use24Hour) }.orEmpty(),
            title = item.name,
            modifier = Modifier
                .clip(shape)
                .background(pressFill(press))
                .handCursor()
                .clickable(
                    press, rememberHoverIndication(Theme[colors][text], shape), role = Role.Button,
                    onClickLabel = stringResource(Res.string.vo3_recent_audio_open, item.name), onClick = onOpen,
                ),
            detail = if (new) stringResource(Res.string.moon_voice_pair, stringResource(Res.string.vo3_recent_audio_new), chat) else chat,
            fresh = new,
            gutter = PageGutter - PageCardSide,
            beside = if (new) ({ PhaseMark(1f, size = 10.dp) }) else null,
            // The room of the key that lies over it.
            mark = if (canPlay) ({ Spacer(Modifier.width(22.dp)) }) else null,
        )
        if (canPlay) {
            IconButton(
                if (playing) Glyphs.Square else Glyphs.Play,
                contentDescription = stringResource(if (playing) Res.string.vo3_recent_audio_stop else Res.string.vo3_recent_audio_play, item.name),
                onClick = onPlay,
                tint = Theme[colors][if (playing) accentText else textSecondary],
            )
        }
    }
}

/** When the clip came, on the device's clock; null for a row without a time. */
private val RecentAudioItem.moment: LocalMoment? get() = at?.let { localMoment((it * 1000).toLong()) }

/** The audio type a clip's name says, for the player. */
internal fun recentAudioMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "ogg", "oga", "opus" -> "audio/ogg"
    "wav" -> "audio/wav"
    "m4a", "aac", "mp4" -> "audio/mp4"
    "flac" -> "audio/flac"
    "webm" -> "audio/webm"
    else -> "audio/mpeg"
}
