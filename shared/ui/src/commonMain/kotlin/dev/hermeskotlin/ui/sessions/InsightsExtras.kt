package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.insights.RankedChat
import dev.hermeskotlin.core.insights.UsageBudget
import dev.hermeskotlin.core.insights.UsageDay
import dev.hermeskotlin.core.insights.UsageReport
import dev.hermeskotlin.core.insights.hourlyTokens
import dev.hermeskotlin.core.insights.rankChatsByTokens
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.settings.ModelsUsageSettings
import dev.hermeskotlin.core.settings.ModelsUsageSpendCaps
import dev.hermeskotlin.core.settings.budgetsAt
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.FileSpreadsheet
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ImageDown
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.usd
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaLinkRow
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.roundToInt
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/** What the Insights page needs for its extras; absent in previews, which then show none. */
class InsightsExtrasHost(
    val state: InsightsExtrasState,
    val setAllProfiles: (Boolean) -> Unit,
    val updateSettings: ((ModelsUsageSettings) -> ModelsUsageSettings) -> Unit,
    val onOpenChat: ((id: String, title: String?) -> Unit)?,
    /** The page's own report and period's days, for the CSV and the usage card. */
    val exportCsv: (List<UsageDay>) -> Unit,
    val shareCard: (UsageReport) -> Unit,
    val retryBudgets: () -> Unit = {},
    val spendAccount: String? = null,
    val changeSpend: (previous: Long?, next: Long?) -> Unit = { _, _ -> },
)

val LocalInsightsExtras = staticCompositionLocalOf<InsightsExtrasHost?> { null }

/** [state] with every profile's usage in place of the one profile's while the all-profiles view is on. */
internal fun InsightsUiState.withAllProfiles(extras: InsightsExtrasState): InsightsUiState =
    if (!extras.allProfiles) this
    else copy(report = extras.combined, loading = extras.combinedLoading, error = if (extras.combinedLoading) null else error)

/**
 * What may go this month and today, against what went, and the limit the gateway itself holds to: rows of one pane. They
 * are kept on this device and don't wait for a report, so they are there before the first spend and when none can be read.
 */
@Composable
internal fun ProfileBudgets86() {
    val host = LocalInsightsExtras.current ?: return
    val state = host.state
    val settings = LocalAppSettings.current.budgetsAt(state.budgetKey)
    var editing by remember(state.budgetKey) { mutableStateOf(false) }
    // Not to be had, or still on its way.
    val unknown = if (state.budgetError) "—" else "…"
    val none = stringResource(Res.string.moon_pages_no_budget)
    val monthly = settings.monthlyBudgetUsd
    val daily = settings.dailyTokenBudget
    val month = monthly?.let { most -> state.monthCost?.let { UsageBudget(it, most, settings.budgetAlertPercent) } }
    val today = daily?.let { most -> state.todayTokens?.let { UsageBudget(it.toDouble(), most.toDouble()) } }
    Column(Modifier.fillMaxWidth()) {
        LunaGroup(stringResource(Res.string.models_usage_budgets), Modifier.padding(horizontal = PageCardSide)) {
            BudgetRow(
                stringResource(Res.string.models_usage_calendar),
                value = if (monthly == null) none else stringResource(Res.string.moon_pages_of, state.monthCost?.let { usd(it) } ?: unknown, usd(monthly)),
                budget = month,
                note = month?.takeIf { it.alert || it.over }?.let {
                    stringResource(if (it.over) Res.string.models_usage_month_over else Res.string.models_usage_month_alert, (it.fraction * 100).roundToInt())
                },
                onClick = { editing = true },
            )
            Divider()
            BudgetRow(
                stringResource(Res.string.time_today),
                value = if (daily == null) {
                    none
                } else {
                    stringResource(Res.string.moon_pages_of, state.todayTokens?.let { compactCount(it) } ?: unknown, stringResource(Res.string.sessions_insights_tokens, compactCount(daily)))
                },
                budget = today,
                note = if (today?.over == true) stringResource(Res.string.models_usage_today_over) else null,
                onClick = { editing = true },
            )
            Divider()
            SpendControls86(host)
        }
        // The report over it may be every profile's; the budgets stay one's own.
        if (state.allProfiles) JobQuietLine(stringResource(Res.string.models_usage_this_profile), Modifier.padding(top = 8.dp))
        if (monthly == null && daily == null) JobQuietLine(stringResource(Res.string.models_usage_budgets_none), Modifier.padding(top = 8.dp))
        if (state.budgetError) {
            Box(Modifier.padding(horizontal = PageCardSide)) {
                ListNotice(stringResource(Res.string.model85_budget_unavailable), action = stringResource(Res.string.sessions_try_again), onAction = host.retryBudgets)
            }
        }
    }
    if (editing) {
        BudgetDialog(settings, onDismiss = { editing = false }) { next ->
            host.updateSettings { it.copy(monthlyBudgetUsd = next.monthlyBudgetUsd, budgetAlertPercent = next.budgetAlertPercent, dailyTokenBudget = next.dailyTokenBudget) }
            editing = false
        }
    }
}

/**
 * A budget: what it is for, and how much of it went. Once that is known a thin line repeats it, and past the mark a [note]
 * says so in the line's own colour. Pressed, it opens the form that sets both budgets.
 */
@Composable
private fun BudgetRow(title: String, value: String, budget: UsageBudget?, note: String?, onClick: () -> Unit) {
    val ink = Theme[colors][if (budget?.over == true) danger else if (budget?.alert == true) warning else accent]
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .handCursor()
            .clickable(onClickLabel = stringResource(Res.string.models_usage_edit), role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaRowInset, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Beside(
            start = { Text(title, style = lunaRowWords, color = Theme[colors][textColor]) },
            end = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(value, style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"), color = Theme[colors][textSecondary])
                    UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
                }
            },
        )
        if (budget != null) ShareLine(budget.fraction.toFloat(), Modifier.fillMaxWidth(), ink)
        if (note != null) Text(note, style = Theme[typography][bodySmall], color = ink)
    }
}

@Composable
private fun BudgetDialog(settings: ModelsUsageSettings, onDismiss: () -> Unit, onSave: (ModelsUsageSettings) -> Unit) {
    val monthly = rememberTextFieldState(settings.monthlyBudgetUsd?.let(::plainNumber).orEmpty())
    val alert = rememberTextFieldState(settings.budgetAlertPercent.toString())
    val daily = rememberTextFieldState(settings.dailyTokenBudget?.toString().orEmpty())
    val amount = monthly.amount()
    val percent = alert.text.toString().trim().toIntOrNull()?.takeIf { it in 1..100 }
    val tokens = daily.text.toString().trim().toLongOrNull()?.takeIf { it > 0 }
    val invalidAmount = monthly.text.isNotBlank() && amount == null
    val invalidTokens = daily.text.isNotBlank() && tokens == null
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.models_usage_budgets),
        message = stringResource(Res.string.model85_budget_note),
        actions = {
            Button(stringResource(Res.string.models_usage_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.models_usage_save), enabled = !invalidAmount && !invalidTokens && percent != null, onClick = {
                if (percent != null && !invalidAmount && !invalidTokens) {
                    onSave(settings.copy(monthlyBudgetUsd = amount, budgetAlertPercent = percent, dailyTokenBudget = tokens))
                }
            })
        },
    ) {
        NumberField(monthly, stringResource(Res.string.models_usage_monthly_budget), if (invalidAmount) stringResource(Res.string.model85_amount) else null)
        NumberField(alert, stringResource(Res.string.models_usage_alert_percent), if (percent == null) stringResource(Res.string.model85_percent) else null)
        NumberField(daily, stringResource(Res.string.models_usage_daily_tokens), if (invalidTokens) stringResource(Res.string.model85_tokens) else null)
    }
}

@Composable
private fun NumberField(state: TextFieldState, label: String, error: String?) {
    TextField(state, label = label, error = error, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
}

private fun TextFieldState.amount(): Double? = text.toString().trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

private fun plainNumber(value: Double): String = if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()

/** What each bot may spend before the page warns, and how much of that went. Pressed, a bot's row opens the form for its caps. */
@Composable
internal fun BotCaps() {
    val host = LocalInsightsExtras.current ?: return
    val state = host.state
    val settings = LocalAppSettings.current.budgetsAt(state.budgetKey)
    if (state.profiles.size < 2 && settings.botCaps.isEmpty()) return
    var editing by remember(state.budgetKey) { mutableStateOf<String?>(null) }
    LunaGroup(stringResource(Res.string.models_usage_bot_caps), Modifier.padding(horizontal = PageCardSide)) {
        for (profile in state.profiles) {
            val caps = settings.botCaps[profile.name]
            val spend = state.botSpend.firstOrNull { it.profile.name == profile.name }
            // Of a cap for the day and one for the month, the one that is nearer.
            val share = listOfNotNull(
                caps?.dailyUsd?.let { cap -> spend?.today?.let { it / cap } },
                caps?.monthlyUsd?.let { cap -> spend?.month?.let { it / cap } },
            ).maxOrNull()
            Divider()
            BotCapRow(
                profile.name,
                profile.label,
                value = when {
                    caps == null || !caps.any -> stringResource(Res.string.models_usage_no_cap)
                    share != null -> "${(share * 100).roundToInt()}%"
                    state.budgetError -> "—"
                    else -> "…"
                },
                share = share,
                onClick = { editing = profile.name },
            )
        }
    }
    editing?.let { name ->
        val label = state.profiles.firstOrNull { it.name == name }?.label ?: name
        CapsDialog(label, settings.botCaps[name] ?: ModelsUsageSpendCaps(), onDismiss = { editing = null }) { caps ->
            host.updateSettings { s -> s.copy(botCaps = if (caps.any) s.botCaps + (name to caps) else s.botCaps - name) }
            editing = null
        }
    }
}

/** A bot, its world as everywhere, and how much of its cap went: in words, and as a thin line once it is known. */
@Composable
private fun BotCapRow(name: String, label: String, value: String, share: Double?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaRowInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(name, size = LunaMarkColumn)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = lunaRowWords, color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    value,
                    style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"),
                    color = Theme[colors][if (share != null && share >= 1.0) danger else textSecondary],
                    singleLine = true,
                )
            }
            if (share != null) {
                ShareLine(share.toFloat(), Modifier.fillMaxWidth(), Theme[colors][if (share >= 1.0) danger else if (share >= CAP_WARNS) warning else accent])
            }
        }
    }
}

/** The part of a cap from which its line warns. */
private const val CAP_WARNS = 0.8

@Composable
private fun CapsDialog(label: String, caps: ModelsUsageSpendCaps, onDismiss: () -> Unit, onSave: (ModelsUsageSpendCaps) -> Unit) {
    val daily = rememberTextFieldState(caps.dailyUsd?.let(::plainNumber).orEmpty())
    val monthly = rememberTextFieldState(caps.monthlyUsd?.let(::plainNumber).orEmpty())
    val invalidDaily = daily.text.isNotBlank() && daily.amount() == null
    val invalidMonthly = monthly.text.isNotBlank() && monthly.amount() == null
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.models_usage_caps_title, label),
        message = stringResource(Res.string.model85_budget_note),
        actions = {
            Button(stringResource(Res.string.models_usage_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.models_usage_save), enabled = !invalidDaily && !invalidMonthly, onClick = {
                if (!invalidDaily && !invalidMonthly) onSave(ModelsUsageSpendCaps(daily.amount(), monthly.amount()))
            })
        },
    ) {
        NumberField(daily, stringResource(Res.string.models_usage_daily_cap), if (invalidDaily) stringResource(Res.string.model85_amount) else null)
        NumberField(monthly, stringResource(Res.string.models_usage_monthly_cap), if (invalidMonthly) stringResource(Res.string.model85_amount) else null)
    }
}

/** The chats that used the most tokens. They are this profile's, so they aren't there under every profile's numbers. */
@Composable
internal fun ChatsByTokens() {
    val host = LocalInsightsExtras.current ?: return
    val chats = host.state.chats?.takeIf { !host.state.allProfiles } ?: return
    val ranked = remember(chats) { rankChatsByTokens(chats) }
    if (ranked.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    ReportPart(stringResource(Res.string.models_usage_chats_by_tokens)) {
        JobQuietLine(stringResource(Res.string.models_usage_chats_by_tokens_note), Modifier.padding(bottom = 6.dp))
        for (row in if (all) ranked else ranked.take(CHATS_SHOWN)) RankedChatRow(row, host.onOpenChat)
        if (!all && ranked.size > CHATS_SHOWN) JobWordKey(stringResource(Res.string.chat_show_all), Theme[colors][textSecondary]) { all = true }
    }
}

/** How many chats the page names until all of them are asked for. */
private const val CHATS_SHOWN = 5

/** A chat by its world and its title: its share, its model and what it cost in the quiet line, its tokens at the right. Pressed, it opens. */
@Composable
private fun RankedChatRow(row: RankedChat, onOpen: ((id: String, title: String?) -> Unit)?) {
    val chat = row.chat
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val about = listOfNotNull(
        "${(row.share * 100).roundToInt()}%",
        chat.model?.takeIf { it.isNotBlank() }?.let { displayModelName(it) },
        chat.cost?.let { usd(it) },
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageCardSide)
            .clip(shape)
            .then(
                if (onOpen == null) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    Modifier.handCursor().clickable(interactionSource = null, indication = rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button) { onOpen(chat.id, chat.title) }
                },
            )
            .padding(horizontal = LunaRowInset, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(chat.id, size = LunaMarkColumn)
        Column(Modifier.weight(1f)) {
            Text(chat.displayTitle ?: stringResource(Res.string.models_usage_untitled), style = lunaRowWords, color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(about.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(compactCount(chat.tokens), style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"), color = Theme[colors][textSecondary], singleLine = true)
    }
}

/** When today's tokens went: the busiest hour in words, over a thin bar for each of the twenty-four. */
@Composable
internal fun TodayByHour() {
    val host = LocalInsightsExtras.current ?: return
    val chats = host.state.chats?.takeIf { !host.state.allProfiles } ?: return
    val now = remember(chats) { localMoment(Clock.System.now().toEpochMilliseconds()) }
    val hours = remember(chats, now) {
        hourlyTokens(chats) { seconds -> localMoment((seconds * 1000).toLong()).takeIf { it.epochDay == now.epochDay }?.hour }
    }
    val most = hours.max()
    if (most <= 0) return
    val use24Hour = uses24HourClock()
    val words = TimeWords.current
    fun clock(hour: Int) = clockTime(now.copy(hour = hour, minute = 0), use24Hour, words)
    val lit = Theme[colors][accent]
    val quiet = Theme[colors][surface3]
    ReportPart(stringResource(Res.string.models_usage_today_by_hour)) {
        Text(
            stringResource(Res.string.moon_pages_hours_most, compactCount(hours.sum()), clock(hours.indexOf(most))),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            modifier = Modifier.padding(horizontal = PageGutter),
        )
        // What the sentence over it says; an hour alone has nothing to add.
        Column(Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 14.dp).clearAndSetSemantics { }) {
            Spacer(Modifier.fillMaxWidth().height(56.dp).drawBehind { drawHours(hours, lit, quiet) })
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                for (hour in 0 until 24 step 6) {
                    Text(clock(hour), style = Theme[typography][caption].atMost(16.dp), color = Theme[colors][textTertiary], singleLine = true, overflow = TextOverflow.Clip, modifier = Modifier.weight(1f))
                }
            }
        }
        JobQuietLine(stringResource(Res.string.models_usage_today_by_hour_note), Modifier.padding(top = 8.dp))
    }
}

/** [hours] as thin round bars, each at the start of its hour, the fullest as tall as there is room; an hour without use is a dot. */
private fun DrawScope.drawHours(hours: List<Long>, ink: Color, quiet: Color) {
    val hour = size.width / hours.size
    val wide = minOf(3.dp.toPx(), hour * 0.6f)
    val most = hours.max().coerceAtLeast(1)
    hours.forEachIndexed { i, tokens ->
        val tall = (tokens.toFloat() / most * size.height).coerceAtLeast(wide)
        drawRoundRect(
            if (tokens > 0) ink else quiet,
            topLeft = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - i * hour - wide else i * hour, size.height - tall),
            size = Size(wide, tall),
            cornerRadius = CornerRadius(wide / 2),
        )
    }
}

/** The ways to take the numbers along: as a picture, or as a table for a spreadsheet. */
@Composable
internal fun TakeAway(report: UsageReport, days: List<UsageDay>) {
    val host = LocalInsightsExtras.current ?: return
    LunaGroup(stringResource(Res.string.moon_pages_take_away), Modifier.padding(horizontal = PageCardSide), flat = true) {
        LunaLinkRow(stringResource(Res.string.models_usage_share_card), stringResource(Res.string.moon_pages_card_detail), Glyphs.ImageDown, onClick = { host.shareCard(report) })
        LunaLinkRow(stringResource(Res.string.models_usage_export_csv), stringResource(Res.string.moon_pages_csv_detail), Glyphs.FileSpreadsheet, onClick = { host.exportCsv(days) })
    }
}
