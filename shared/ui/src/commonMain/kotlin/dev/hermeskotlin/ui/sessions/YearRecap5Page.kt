package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Sparkles
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.insights.InsightsApi
import dev.hermeskotlin.core.insights.YEAR_RECAP5_DAYS
import dev.hermeskotlin.core.insights.YearRecap5
import dev.hermeskotlin.core.insights.YearRecap5Share
import dev.hermeskotlin.core.insights.YearRecap5Top
import dev.hermeskotlin.core.insights.yearRecap5Weekday
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.chat.AppMark
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform
import kotlin.time.Clock

/** Today, in days since 1970-01-01 (the device's UTC date, as Insights' own range uses). */
private fun yearRecap5Today(): Long = Clock.System.now().toEpochMilliseconds() / 86_400_000

/**
 * Insights' way into the yearly recap: in December (and the first week of January) a banner under the period
 * switch ([banner] true); the rest of the year a plain row at the end of the report ([banner] false). One line each
 * in InsightsPage. Nothing is read until it is opened.
 */
@Composable
internal fun YearRecap5Entry(banner: Boolean, today: Long = yearRecap5Today()) {
    val target = LocalOps4ReplayTarget.current ?: return
    if (YearRecap5.inSeason(today) != banner) return
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Theme[radii][radiusLarge])
    Row(
        Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .glass(shape, if (banner) Theme[colors][accentSoft] else Theme[colors][surface])
            .clip(shape)
            .handCursor()
            .clickable(role = Role.Button, onClick = { open = true })
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(Lucide.Sparkles, contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.yr5_entry_title), style = Theme[typography][body], color = Theme[colors][text])
            Text(stringResource(Res.string.yr5_entry_detail), style = Theme[typography][caption], color = Theme[colors][textTertiary])
        }
    }
    if (open) YearRecap5Sheet(target, today, onDismiss = { open = false })
}

@Composable
private fun YearRecap5Sheet(target: Ops4ReplayTarget, today: Long, onDismiss: () -> Unit) {
    val api = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<InsightsApi>() }.getOrNull() }
    var recap by remember { mutableStateOf<YearRecap5?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var sharing by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(target, reload) {
        val insights = api ?: return@LaunchedEffect
        error = null
        when (val read = insights.usage(target.gateway, YEAR_RECAP5_DAYS, target.profile)) {
            is ApiResult.Success -> recap = runCatching { YearRecap5.of(read.value, today) }.getOrNull()
            else -> error = read.errorMessage.orEmpty()
        }
    }
    val dismiss = { visible = false; onDismiss() }
    BottomSheet(visible = visible, onDismiss = dismiss) {
        val shown = recap
        SheetHeader(
            stringResource(Res.string.yr5_title),
            shown?.let { yearRecap5Range(it.firstDay, it.lastDay) } ?: stringResource(Res.string.yr5_subtitle),
        )
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            when {
                shown != null -> YearRecap5View(shown, onShare = { sharing = true })
                error != null -> Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(Res.string.yr5_failed, error.orEmpty()), style = Theme[typography][bodySmall], color = Theme[colors][danger])
                    Button(stringResource(Res.string.sessions_try_again), onClick = { reload++ }, variant = ButtonVariant.Secondary, leadingIcon = Lucide.RefreshCw)
                }
                else -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spinner(Modifier.size(20.dp))
                    Text(stringResource(Res.string.yr5_loading), style = Theme[typography][caption], color = Theme[colors][textTertiary])
                }
            }
        }
    }
    recap?.takeIf { sharing }?.let { YearRecap5ShareDialog(it.shareFigures(), onDismiss = { sharing = false }) }
}

/** "1 Jan 2026 – 20 Dec 2026", from days since 1970. */
@Composable
internal fun yearRecap5Range(first: Long, last: Long): String {
    val short = rememberShortDate()
    val iso = { d: Long -> dev.hermeskotlin.core.insights.isoDateOf(d) }
    return "${short(iso(first))} ${iso(first).take(4)} – ${short(iso(last))} ${iso(last).take(4)}"
}

/** The recap drawn from data: the year's tokens, the figures, the top model, tool and skill, the heat map, Share. */
@Composable
internal fun YearRecap5View(recap: YearRecap5, onShare: () -> Unit) {
    if (!recap.hasHistory) {
        Text(stringResource(Res.string.yr5_empty), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(16.dp))
        return
    }
    val short = rememberShortDate()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionLabel(stringResource(Res.string.yr5_tokens))
            Text(compactCount(recap.tokens), style = Theme[typography][display], color = Theme[colors][text])
            if (recap.partialYear) {
                recap.firstActiveDay?.let { Text(stringResource(Res.string.yr5_since, short(dev.hermeskotlin.core.insights.isoDateOf(it))), style = Theme[typography][caption], color = Theme[colors][textTertiary]) }
            }
        }
        YearRecap5Figures(
            listOf(
                compactCount(recap.sessions.toLong()) to stringResource(Res.string.yr5_chats),
                compactCount(recap.apiCalls.toLong()) to stringResource(Res.string.yr5_calls),
                compactCount(recap.toolCalls) to stringResource(Res.string.yr5_tool_calls),
                "${recap.activeDays}" to stringResource(Res.string.yr5_active_days),
                "${recap.bestStreak}" to stringResource(Res.string.yr5_best_streak),
                (recap.peakDay?.let { short(dev.hermeskotlin.core.insights.isoDateOf(it)) } ?: "—") to stringResource(Res.string.yr5_peak_day),
            ),
        )
        YearRecap5HeatMap(recap.days.map { it.level }, recap.firstDay)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            recap.topModel?.let { YearRecap5TopRow(stringResource(Res.string.yr5_top_model), displayModelName(it.name), it, tokens = true) }
            recap.topTool?.let { YearRecap5TopRow(stringResource(Res.string.yr5_top_tool), it.name, it, tokens = false) }
            recap.topSkill?.let { YearRecap5TopRow(stringResource(Res.string.yr5_top_skill), it.name, it, tokens = false) }
        }
        Text(stringResource(Res.string.yr5_share_note), style = Theme[typography][caption], color = Theme[colors][textTertiary])
        Button(stringResource(Res.string.yr5_share), onClick = onShare, leadingIcon = Lucide.Share2, modifier = Modifier.fillMaxWidth())
    }
}

/** The figures, two to a row, each a number over its words. */
@Composable
private fun YearRecap5Figures(figures: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in figures.chunked(3)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((value, label) in row) {
                    Column(Modifier.weight(1f)) {
                        Text(value, style = Theme[typography][title].copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), color = Theme[colors][text], maxLines = 1)
                        Text(label, style = Theme[typography][caption], color = Theme[colors][textTertiary])
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun YearRecap5TopRow(label: String, name: String, top: YearRecap5Top, tokens: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Theme[typography][caption], color = Theme[colors][textTertiary], modifier = Modifier.width(76.dp))
        Text(name, style = Theme[typography][body], color = Theme[colors][text], maxLines = 1, modifier = Modifier.weight(1f))
        Text(
            stringResource(if (tokens) Res.string.yr5_top_tokens else Res.string.yr5_top_uses, compactCount(top.value), top.percent),
            style = Theme[typography][caption],
            color = Theme[colors][textSecondary],
        )
    }
}

/** Every day of the year as a cell, a week to a column, darker for busier days (levels 0–4). */
@Composable
internal fun YearRecap5HeatMap(levels: List<Int>, firstDay: Long, modifier: Modifier = Modifier) {
    val offset = yearRecap5Weekday(firstDay)
    val weeks = (offset + levels.size + 6) / 7
    // Empty days as a stronger hairline than surface3, so the calendar reads as a grid on the dark theme too.
    val empty = Theme[colors][strokeStrong]
    val tone = Theme[colors][accent]
    val shades = listOf(empty, tone.fade(0.3f), tone.fade(0.5f), tone.fade(0.75f), tone)
    val active = levels.count { it > 0 }
    val spoken = stringResource(Res.string.yr5_heatmap_spoken, active, levels.size)
    Canvas(modifier.fillMaxWidth().aspectRatio(weeks / 7f).semantics { contentDescription = spoken }) {
        val gap = size.width / weeks * 0.18f
        val cell = (size.width - gap * (weeks - 1)) / weeks
        val radius = CornerRadius(cell * 0.22f)
        for ((i, level) in levels.withIndex()) {
            val at = i + offset
            val col = at / 7
            val row = at % 7
            drawRoundRect(
                shades[level.coerceIn(0, 4)],
                topLeft = Offset(col * (cell + gap), row * (cell + gap)),
                size = Size(cell, cell),
                cornerRadius = radius,
            )
        }
    }
}

/** The picture to share: Luna's mark, the range, the numbers and the heat map; no names, no gateway, no chat. */
@Composable
internal fun YearRecap5Card(share: YearRecap5Share, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Theme[radii][radiusLarge])
    val short = rememberShortDate()
    Column(modifier.width(320.dp).glass(shape).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AppMark(28.dp, glow = false)
            Column {
                Text(stringResource(Res.string.yr5_card_title), style = Theme[typography][label], color = Theme[colors][text])
                Text(yearRecap5Range(share.firstDay, share.lastDay), style = Theme[typography][caption], color = Theme[colors][textTertiary])
            }
        }
        Column {
            Text(compactCount(share.tokens), style = Theme[typography][display], color = Theme[colors][text])
            Text(stringResource(Res.string.yr5_tokens), style = Theme[typography][caption], color = Theme[colors][textTertiary])
        }
        YearRecap5Figures(
            listOf(
                compactCount(share.sessions.toLong()) to stringResource(Res.string.yr5_chats),
                compactCount(share.apiCalls.toLong()) to stringResource(Res.string.yr5_calls),
                compactCount(share.toolCalls) to stringResource(Res.string.yr5_tool_calls),
                "${share.activeDays}" to stringResource(Res.string.yr5_active_days),
                "${share.bestStreak}" to stringResource(Res.string.yr5_best_streak),
                (share.peakDay?.let { short(dev.hermeskotlin.core.insights.isoDateOf(it)) } ?: "—") to stringResource(Res.string.yr5_peak_day),
            ),
        )
        YearRecap5HeatMap(share.levels, share.firstDay)
        Text(stringResource(Res.string.models_usage_poster_footer), style = Theme[typography][caption], color = Theme[colors][textTertiary])
    }
}

/** The card in a dialog with Save and Share: the card drawn is the picture shared, and only on a tap. */
@Composable
private fun YearRecap5ShareDialog(share: YearRecap5Share, onDismiss: () -> Unit) {
    val layer = rememberGraphicsLayer()
    val actions = rememberMediaActions()
    val scope = rememberCoroutineScope()
    val name = "luna-year-${dev.hermeskotlin.core.insights.isoDateOf(share.lastDay)}.png"
    suspend fun png(): ByteArray? = runCatching { usagePosterPng(layer.toImageBitmap()) }.getOrNull()
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.yr5_share),
        actions = {
            Button(stringResource(Res.string.models_usage_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.models_usage_save), onClick = { scope.launch { png()?.let { actions.save(it, name) } } }, variant = ButtonVariant.Secondary)
            Button(stringResource(Res.string.models_usage_share), onClick = { scope.launch { png()?.let { actions.share(it, name) } } })
        },
    ) {
        YearRecap5Card(share, Modifier.yearRecap5RecordInto(layer))
    }
}

private fun Modifier.yearRecap5RecordInto(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

