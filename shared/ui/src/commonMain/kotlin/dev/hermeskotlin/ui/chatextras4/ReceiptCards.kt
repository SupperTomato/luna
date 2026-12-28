package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.ToolReceipt
import dev.hermeskotlin.core.cron.Routines
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.Brain
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.SquareKanban
import dev.hermeskotlin.designsystem.icons.UserRound
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalShortcuts
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.SidebarPage
import dev.hermeskotlin.ui.admin.kanban4LaneName
import dev.hermeskotlin.ui.apiserver.NextRunWords
import dev.hermeskotlin.ui.apiserver.apiServerNextRun
import dev.hermeskotlin.ui.chatfinish5.ChatFinish5JobFocus
import dev.hermeskotlin.ui.chatfinish5.ChatFinish5KanbanFocus
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.LOCAL_DELIVERY
import dev.hermeskotlin.ui.sessions.readableScheduleText
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.time.Clock
import kotlin.time.Instant
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A run of one call with a receipt shows as its row; anything else as [fallback] (the plain tool line). The receipt
 * was parsed when the call finished (core ToolReceipts.kt), so nothing is parsed while the chat draws.
 */
@Composable
fun ChatExtras4ReceiptOr(run: List<ToolActivity>, fallback: @Composable () -> Unit) {
    val tool = run.singleOrNull()
    val receipt = tool?.receipt?.takeIf { !tool.running }
    when {
        receipt == null -> fallback()
        receipt is ToolReceipt.ForMe -> ForMeReceipt(tool.id, receipt)
        else -> ReceiptCard(receipt)
    }
}

@Composable
internal fun ReceiptCard(receipt: ToolReceipt) {
    val shortcuts = LocalShortcuts.current
    // The open chat: the gateway and profile a job or a task opens on (chatfinish5/ReceiptOpen5.kt).
    val chat = LocalChatExtras4Chat.current
    when (receipt) {
        is ToolReceipt.Job -> ReceiptCardView(
            icon = Glyphs.AlarmClock,
            title = stringResource(jobTitle(receipt.action), receipt.name),
            lines = listOfNotNull(
                // "0 7 * * *" as "Daily at 07:00"; a schedule it can't put in words stays as it came.
                facts(listOfNotNull(receipt.schedule?.let { readableScheduleText(it) }) + answersGo(receipt.delivery)),
                receipt.next?.let { nextRun(it) },
            ),
            flag = when {
                receipt.offline -> stringResource(Res.string.cx4_receipt_offline)
                receipt.paused && receipt.action != "remove" -> stringResource(Res.string.cx4_receipt_paused)
                else -> null
            },
            // Removed, there's no job to open.
            onOpen = if (receipt.action == "remove") null else ({
                // The Scheduled page opens on this job's own page once it has read the jobs.
                chat?.let { ChatFinish5JobFocus.request(it.gateway, receipt.id) }
                shortcuts.fire(Shortcut.Go(SidebarPage.Scheduled))
            }),
            openLabel = stringResource(Res.string.cx4_receipt_open_scheduled),
            waits = receipt.offline,
        )
        is ToolReceipt.Task -> ReceiptCardView(
            icon = Glyphs.SquareKanban,
            title = stringResource(Res.string.cx4_receipt_task_created, receipt.title),
            lines = listOfNotNull(
                facts(
                    listOfNotNull(
                        receipt.board ?: stringResource(Res.string.cx4_receipt_default_board),
                        receipt.status?.let { kanban4LaneName(it) },
                        receipt.assignee?.let { stringResource(Res.string.moon_composer_receipt_for, it) },
                        // A bare task id ("t_8") says nothing to a reader: another task, in words.
                        receipt.waitingOn?.let {
                            if (CX4_TASK_ID.matches(it)) stringResource(Res.string.moon_composer_receipt_waits_task) else stringResource(Res.string.moon_composer_receipt_waits, it)
                        },
                    ),
                ),
            ),
            flag = null,
            // The task on Luna's board, its sheet open; no chat (a preview), nothing to open it on.
            onOpen = chat?.let { c -> { c.kanbanFocus = ChatFinish5KanbanFocus(c.gateway, c.profile, receipt.board, receipt.id) } },
            openLabel = stringResource(Res.string.cf5_kanban_open_task),
        )
        is ToolReceipt.ForMe -> ReceiptCardView(
            icon = Glyphs.ListChecks,
            title = pluralStringResource(Res.plurals.cx4_forme_asked, receipt.items.size, receipt.items.size),
            lines = receipt.items,
            flag = null,
            onOpen = null,
            openLabel = null,
        )
        is ToolReceipt.Memory -> ReceiptCardView(
            icon = if (receipt.user) Glyphs.UserRound else Glyphs.Brain,
            title = stringResource(if (receipt.user) Res.string.cx4_receipt_profile else Res.string.cx4_receipt_memory),
            lines = listOfNotNull(
                facts(
                    listOfNotNull(
                        receipt.actions["add"]?.let { pluralStringResource(Res.plurals.cx4_receipt_memory_added, it, it) },
                        receipt.actions["patch"]?.let { pluralStringResource(Res.plurals.cx4_receipt_memory_updated, it, it) },
                        receipt.actions["remove"]?.let { pluralStringResource(Res.plurals.cx4_receipt_memory_removed, it, it) },
                    ),
                ),
                stringResource(Res.string.cx4_receipt_unchanged).takeIf { receipt.unchanged },
            ),
            flag = stringResource(Res.string.cx4_receipt_pending).takeIf { receipt.pending },
            onOpen = null,
            openLabel = null,
            waits = true,
        )
    }
}

private fun jobTitle(action: String) = when (action) {
    "create" -> Res.string.cx4_receipt_job_created
    "pause" -> Res.string.cx4_receipt_job_paused
    "resume" -> Res.string.cx4_receipt_job_resumed
    "remove" -> Res.string.cx4_receipt_job_removed
    else -> Res.string.cx4_receipt_job_updated
}

/** What is known, on one line; null when nothing is. */
private fun facts(known: List<String>): String? = known.takeIf { it.isNotEmpty() }?.joinToString(", ")

/** Where a job's answers go: this chat, apps by their names, or nowhere but the gateway. */
@Composable
private fun answersGo(delivery: List<String>): List<String> {
    val targets = remember(delivery) { receiptTargets(delivery) }
    val botChat = stringResource(Res.string.sessions_delivery_the_bot_chat)
    val places = targets.filterNot { it == CX4_ORIGIN || it == LOCAL_DELIVERY.id }
        .map { if (it.substringBefore(':') == Routines.BOT_CHAT_DELIVERY) botChat else receiptPlace(it) }.distinct()
    return listOfNotNull(
        stringResource(Res.string.moon_composer_receipt_here).takeIf { CX4_ORIGIN in targets },
        if (places.isEmpty()) null else stringResource(Res.string.moon_composer_receipt_in, places.joinToString(", ")),
        stringResource(Res.string.moon_composer_receipt_kept).takeIf { targets == listOf(LOCAL_DELIVERY.id) },
    )
}

/** The targets a job delivers to, one by one: the gateway gives a list, or several in one string. */
internal fun receiptTargets(delivery: List<String>): List<String> =
    delivery.flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

/** The app a target is in, "Telegram" for "telegram:1234": the number of its chat says nothing to a reader. */
internal fun receiptPlace(target: String): String = target.substringBefore(':').replaceFirstChar { it.uppercase() }

/** What Hermes calls the chat a job was made in, as a target. */
private const val CX4_ORIGIN = "origin"

private val CX4_TASK_ID = Regex("^t_[A-Za-z0-9]+$")

/** When a job runs next, on the device's clock: tomorrow, a weekday within the week, or the date. */
@Composable
private fun nextRun(iso: String): String {
    val words = NextRunWords(
        today = stringResource(Res.string.port4_polish9_api_next_today),
        tomorrow = stringResource(Res.string.port4_polish9_api_next_tomorrow),
        on = stringResource(Res.string.port4_polish9_api_next_on),
    )
    val use24Hour = uses24HourClock()
    val at = remember(iso) { runCatching { Instant.parse(iso).toEpochMilliseconds() }.getOrNull() }
        ?: return stringResource(Res.string.cx4_receipt_next, receiptTime(iso))
    return apiServerNextRun(localMoment(at), localMoment(Clock.System.now().toEpochMilliseconds()), use24Hour, words)
}

/** A time without a zone, which can't be put on this device's clock: "2026-12-19T07:00:00" as "2026-12-19 07:00"; anything else as it came. */
internal fun receiptTime(iso: String): String {
    val match = Regex("^(\\d{4}-\\d{2}-\\d{2})[T ](\\d{2}:\\d{2})").find(iso) ?: return iso.take(40)
    return "${match.groupValues[1]} ${match.groupValues[2]}"
}

/**
 * What Hermes did outside the chat, or offers to do on this phone, as a row of the conversation: the kind's mark, what it
 * is, what there is to know about it ([lines]) and how it stands ([flag]), with a copper moon when that [waits] for the user
 * and a dark one when it only rests. It has no box: a row that opens lights up from margin to margin under the finger.
 */
@Composable
internal fun ReceiptCardView(
    icon: ImageVector,
    title: String,
    lines: List<String>,
    flag: String?,
    onOpen: (() -> Unit)?,
    openLabel: String?,
    waits: Boolean = false,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    val opens = if (onOpen == null) Modifier.semantics(mergeDescendants = true) {} else Modifier
        .heightIn(min = MinTouchTarget)
        .clip(shape)
        .background(pressFill(press))
        .handCursor()
        .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
    val quiet = Theme[typography][bodySmall]
    Row(
        Modifier.reach(PageCardSide, PageCardSide).then(opens).padding(horizontal = PageCardSide, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
    ) {
        TintedIcon(icon, Theme[colors][accentText], size = TintedIconSize.Medium)
        // The mark is taller than a line: the first one stands at its middle.
        Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // A name cut short is whole on the page the row opens; without one it's whole here.
            Text(title, style = lunaRowWords, color = Theme[colors][textColor], maxLines = if (onOpen != null) 3 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            lines.forEach { Text(it, style = quiet, color = Theme[colors][textSecondary]) }
            if (flag != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhaseMark(if (waits) 1f else 0f, Modifier.alignBy { it.measuredHeight }, size = 10.dp, tone = if (waits) PhaseTone.NeedsYou else PhaseTone.Quiet)
                    Text(flag, style = quiet, color = Theme[colors][if (waits) textColor else textSecondary], modifier = Modifier.alignByBaseline())
                }
            }
        }
    }
}
