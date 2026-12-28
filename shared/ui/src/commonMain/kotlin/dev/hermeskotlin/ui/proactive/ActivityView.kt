package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.proactive.ProactiveActivityReader
import dev.hermeskotlin.core.proactive.ProactiveActivityRow
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.inbox.LunaFeedEmpty
import dev.hermeskotlin.ui.inbox.LunaFeedLabel
import dev.hermeskotlin.ui.inbox.LunaFeedLine
import dev.hermeskotlin.ui.inbox.LunaFeedSkeleton
import dev.hermeskotlin.ui.inbox.lunaFeedKey
import dev.hermeskotlin.ui.inbox.lunaFeedPadding
import dev.hermeskotlin.ui.inbox.toPreview
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** The activity's rows grouped by the day they ended on this device's clock, newest day first. */
internal fun activityByDay(rows: List<ProactiveActivityRow>): List<Pair<Long, List<ProactiveActivityRow>>> =
    rows.groupBy { localMoment((it.at * 1000).toLong()).epochDay }.toList().sortedByDescending { it.first }

/**
 * What the agent did: one line per turn across every chat, cron run and messaging platform over the last days,
 * under the day it was, each with what was asked, what came of it, where and when. Tapping one opens its chat.
 */
@Composable
internal fun ActivityView(gateway: GatewayUrl, profile: String?, opener: ProactiveOpener, onBack: () -> Unit) {
    val reader = remember { proactiveKoin<ProactiveActivityReader>() } ?: return TodayUnavailable(TodayTab.Activity, onBack)
    val bots = remember { proactiveKoin<BotsApi>() }
    var result by remember(gateway) { mutableStateOf<ProactiveActivityReader.Result?>(null) }
    var days by remember { mutableIntStateOf(1) }
    var loads by remember { mutableIntStateOf(0) }
    LaunchedEffect(gateway, days, loads) {
        result = null
        val profiles = runCatching { bots?.roster()?.bots }.getOrNull()?.map { if (it.isDefault) null else it.name } ?: listOf(profile)
        val today = localMoment(proactiveNow())
        val since = (proactiveNow() - ((today.hour * 60 + today.minute) * 60_000L) - (days - 1) * 86_400_000L) / 1000.0
        result = runCatching { reader.read(gateway, profiles.ifEmpty { listOf(profile) }, since) }.getOrNull()
            ?: ProactiveActivityReader.Result(emptyList(), ProactiveActivityReader.From.Chats)
    }
    TodaySubpage(
        TodayTab.Activity,
        onBack,
        subtitle = stringResource(Res.string.luna_today_activity_detail),
        scrolls = false,
        actions = { IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.proactive_refresh), onClick = { loads++ }, tint = Theme[colors][textSecondary]) },
    ) {
        val spans = mapOf(1 to stringResource(Res.string.proactive_activity_today), 7 to stringResource(Res.string.proactive_activity_week))
        SegmentedControl(
            spans.keys.toList(), days, { days = it }, optionLabel = { spans.getValue(it) },
            modifier = Modifier.padding(horizontal = PageGutter, vertical = 4.dp).widthIn(max = 420.dp),
        )
        val r = result
        when {
            r == null -> LunaFeedSkeleton()
            r.rows.isEmpty() -> LunaFeedEmpty(stringResource(Res.string.proactive_activity_none), null)
            else -> ActivityLedger(r, onOpen = { row -> opener.open(row.profile, row.sessionId, row.chatTitle.ifBlank { row.title }) })
        }
    }
}

@Composable
private fun ActivityLedger(read: ProactiveActivityReader.Result, onOpen: (ProactiveActivityRow) -> Unit) {
    val byDay = remember(read) { activityByDay(read.rows) }
    ScrollbarBox(Modifier.fillMaxSize()) { list ->
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = lunaFeedPadding()) {
            for ((day, rows) in byDay) {
                item(key = "day$day") { LunaFeedLabel(dayHeading(rows.first().at.toLong())) }
                items(rows, key = { "${it.sessionId}/${it.at}" }) { row -> ActivityRowView(row) { onOpen(row) } }
            }
            if (read.from == ProactiveActivityReader.From.Chats) item(key = "source") { TodayNote(stringResource(Res.string.proactive_activity_no_plugin), Modifier.padding(top = 10.dp)) }
        }
    }
}

/** One turn: when it ended, what was asked, how it went where that isn't simply well, what came of it, and where it was. */
@Composable
internal fun ActivityRowView(row: ProactiveActivityRow, onOpen: () -> Unit) {
    LunaFeedLine(
        // Under its day, so the clock alone.
        time = ledgerTime(row.at, nowMillis = (row.at * 1000).toLong()),
        title = row.title,
        modifier = Modifier.lunaFeedKey(onOpen, label = stringResource(Res.string.sessions_open)),
        mark = if (row.status == "running") ({ PhaseMark(0.5f, tone = PhaseTone.Working) }) else null,
    ) {
        val quiet = Theme[typography][bodySmall]
        when (row.status) {
            "failed" -> Text(stringResource(Res.string.inbox_failed), style = quiet, color = Theme[colors][danger])
            "unanswered" -> Text(stringResource(Res.string.obsidian_activity_no_reply), style = quiet, color = Theme[colors][textSecondary])
            "running" -> Text(stringResource(Res.string.sessions_status_running), style = quiet, color = Theme[colors][earthshine])
        }
        // The reply's start, without its Markdown marks.
        row.summary?.toPreview()?.takeIf { it.isNotEmpty() }?.let { Text(it, style = quiet, color = Theme[colors][textSecondary], maxLines = 3, overflow = TextOverflow.Ellipsis) }
        val where = listOfNotNull(row.chatTitle.takeIf { it.isNotBlank() && it != row.title }, row.source, row.profile).joinToString(", ")
        if (where.isNotEmpty()) Text(where, style = quiet, color = Theme[colors][textTertiary])
    }
}
