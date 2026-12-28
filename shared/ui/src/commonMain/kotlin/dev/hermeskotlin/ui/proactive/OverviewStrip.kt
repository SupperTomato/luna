package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.proactive.ProactiveOverviewSource
import dev.hermeskotlin.core.proactive.ProactiveOverviews
import dev.hermeskotlin.core.proactive.ProactiveSummary
import dev.hermeskotlin.core.proactive.proactiveSummaryModel
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.inbox.LunaFeedInset
import dev.hermeskotlin.ui.inbox.LunaFeedLabel
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What there is of the summary across bots: the last one written, and whether another is under way. */
internal data class OverviewStripState(
    val summary: ProactiveSummary? = null,
    val writing: Boolean = false,
)

/**
 * The summary across bots (Settings › Chat, off by default): a few sentences on what matters across the chosen bots (what
 * waits on the user first, then what got done, then what's coming), with Play. Above the chat list it is a [pane] of two
 * lines, which a tap opens to the whole text and "Ask for a new one"; on Today it is a part of the page, read whole. It is
 * written again only when those chats moved on, and no more than once in the chosen gap. [waiting] is what waits on the
 * user in this profile's chats.
 */
@Composable
fun ProactiveOverviewStrip(gateway: GatewayUrl, profile: String?, waiting: List<String>, modifier: Modifier = Modifier, pane: Boolean = true) {
    val settingsStore = rememberProactiveSettingsStore() ?: return
    val settings = settingsStore.settings.collectAsState().value ?: return
    if (!settings.proactive.overview) return
    val overviews = remember { proactiveKoin<ProactiveOverviews>() } ?: return
    val bots = remember { proactiveKoin<BotsApi>() }
    val scope = rememberCoroutineScope()
    val reader = rememberProactiveReadAloud()
    var state by remember(gateway) { mutableStateOf(OverviewStripState()) }
    var open by remember { mutableStateOf(false) }
    val chosen = settings.proactive.overviewBots
    val gap = settings.proactive.overviewGapMinutes
    val waitingNow = if (settings.proactive.overviewWaiting) waiting else emptyList()

    suspend fun refresh(pressed: Boolean) {
        state = state.copy(writing = true)
        val roster = runCatching { bots?.roster()?.bots }.getOrNull().orEmpty()
        val sources = roster.filter { chosen.isEmpty() || it.name in chosen }
            .map { ProactiveOverviewSource(if (it.isDefault) null else it.name, it.label) }
            .ifEmpty { listOf(ProactiveOverviewSource(profile, profile ?: "Hermes")) }
        val summary = runCatching {
            overviews.refresh(
                gateway, sources, mapOf(profile.orEmpty() to waitingNow), gap, proactiveToday(),
                settings.proactiveSummaryModel(), profile, ::proactiveStamp, pressed,
            )
        }.getOrNull()
        state = OverviewStripState(summary ?: state.summary, writing = false)
    }
    LaunchedEffect(gateway, chosen, waitingNow) {
        state = state.copy(summary = overviews.kept(gateway))
        refresh(pressed = false)
    }
    val onAskAgain: () -> Unit = { scope.launch { refresh(pressed = true) } }
    val play: @Composable (String) -> Unit = { words -> ProactivePlayButton(reader, OVERVIEW_KEY + gateway.value, words, gateway, profile) }
    if (pane) OverviewStripView(state, open, onToggle = { open = !open }, onAskAgain, modifier, play) else OverviewPart(state, onAskAgain, modifier, play)
}

/**
 * The summary over the chat list: two lines of it on a pane, whole and with its foot once [open]. The key at its end reads
 * it out, a half moon stands there while another is written, and where none could be it is the key to ask again.
 */
@Composable
internal fun OverviewStripView(
    state: OverviewStripState,
    open: Boolean,
    onToggle: () -> Unit,
    onAskAgain: () -> Unit,
    modifier: Modifier = Modifier,
    play: @Composable (String) -> Unit = {},
) {
    if (!state.shows) return
    val written = state.summary?.text
    val shape = RoundedCornerShape(Theme[radii][radiusLarge])
    val key = if (written == null) Modifier else {
        Modifier.clip(shape).handCursor().clickable(
            interactionSource = null,
            indication = rememberHoverIndication(Theme[colors][text], shape),
            onClickLabel = stringResource(if (open) Res.string.chat_show_less else Res.string.chat_show_all),
            role = Role.Button,
            onClick = onToggle,
        )
    }
    Surface(modifier.fillMaxWidth(), overMoon = true) {
        Column(Modifier.fillMaxWidth().then(key).padding(start = LunaFeedInset)) {
            Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    written ?: overviewStanding(state),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                    maxLines = if (open) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                )
                when {
                    state.writing -> Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) {
                        // Without a summary the words beside it say so.
                        PhaseMark(0.5f, tone = PhaseTone.Working, contentDescription = if (written != null) stringResource(Res.string.proactive_overview_writing) else null)
                    }
                    written != null -> play(written)
                    else -> AskAgain(onAskAgain)
                }
            }
            if (open && written != null) Row(Modifier.heightIn(min = MinTouchTarget), verticalAlignment = Alignment.CenterVertically) {
                Text(overviewStanding(state), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.weight(1f).padding(vertical = 4.dp))
                if (!state.writing) AskAgain(onAskAgain)
            }
        }
    }
}

/** The summary as a part of Today: its words on the page, and under them when they were written, with its keys. */
@Composable
internal fun OverviewPart(state: OverviewStripState, onAskAgain: () -> Unit, modifier: Modifier = Modifier, play: @Composable (String) -> Unit = {}) {
    if (!state.shows) return
    val written = state.summary?.text
    Column(modifier.fillMaxWidth()) {
        LunaFeedLabel(stringResource(Res.string.proactive_settings_overview), Modifier.padding(top = 8.dp))
        if (written != null) {
            Text(
                written,
                style = Theme[typography][body],
                color = Theme[colors][text],
                modifier = Modifier.widthIn(max = TodayWordsMost).fillMaxWidth().padding(start = LunaFeedInset, end = LunaFeedInset, top = 4.dp),
            )
        }
        // The keys' glyphs stand on the margin, their targets reach past it.
        Row(Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(start = LunaFeedInset), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.writing) PhaseMark(0.5f, tone = PhaseTone.Working)
                Text(overviewStanding(state), style = Theme[typography][bodySmall], color = Theme[colors][if (state.writing) textSecondary else textTertiary])
            }
            if (written != null) play(written)
            if (!state.writing) AskAgain(onAskAgain)
        }
    }
}

@Composable
private fun AskAgain(onAskAgain: () -> Unit) =
    IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.proactive_overview_again), onClick = onAskAgain)

/** Something is there to be shown: a summary, one on its way, or that it couldn't be written. */
private val OverviewStripState.shows: Boolean get() = writing || summary?.text != null || summary?.problem == true

/** How the summary stands: being written, not to be had just now, or when it was written. */
@Composable
private fun overviewStanding(state: OverviewStripState): String = when {
    state.writing -> stringResource(Res.string.proactive_overview_writing)
    state.summary?.text == null -> stringResource(Res.string.proactive_overview_failed)
    state.summary.at > 0 -> stringResource(Res.string.proactive_overview_written, messageTime(state.summary.at / 1000.0, uses24HourClock()))
    else -> ""
}

private const val OVERVIEW_KEY = "proactive-overview:"
