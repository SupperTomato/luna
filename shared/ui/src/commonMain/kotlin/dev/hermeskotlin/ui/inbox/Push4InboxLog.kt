package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.push4.Push4LogEntry
import dev.hermeskotlin.core.push4.Push4OutsideApproval
import dev.hermeskotlin.core.push4.push4Proposals
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Bell
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.relativeTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Clock
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** What an entry of the push log is called: its own title, else the bot it came from. */
@Composable
private fun push4EntryTitle(entry: Push4LogEntry): String =
    entry.title.ifBlank { entry.bot?.let(::push4BotLabel) ?: stringResource(Res.string.port4_push4_log_untitled) }

/**
 * The Inbox's push log ([158]): every push this phone accepted, a line of the ledger each, newest first under its day,
 * and one read in full with Open chat and, for a `[proposal:N]` marker, Approve and Deny. Kept on the phone only; Clear
 * empties it.
 */
@Composable
internal fun Push4PushLogView(
    entries: List<Push4LogEntry>,
    proposals: Boolean,
    onBack: () -> Unit,
    onClear: () -> Unit,
    onOpenChat: (Push4LogEntry) -> Unit,
    onProposal: (Push4LogEntry, Int, Boolean) -> Unit,
    /** Whether the page is in sight: only then is the system's back this log's. */
    visible: Boolean = true,
) {
    var open by remember { mutableStateOf<Push4LogEntry?>(null) }
    val shown = open?.let { o -> entries.firstOrNull { it.id == o.id } ?: o }
    // Back goes from an entry to the log first, as the page's own arrow does.
    PlatformBackHandler(enabled = visible && shown != null) { open = null }
    if (shown != null) {
        Push4PushLogEntryView(shown, proposals, onBack = { open = null }, onOpenChat = onOpenChat, onProposal = onProposal)
        return
    }
    LunaPageHead(
        stringResource(Res.string.port4_push4_log_title),
        onBack = onBack,
        subtitle = stringResource(Res.string.port4_push4_log_subtitle, entries.size),
        large = false,
    ) {
        if (entries.isNotEmpty()) {
            IconButton(Glyphs.Trash2, contentDescription = stringResource(Res.string.port4_push4_log_clear), onClick = onClear, tint = Theme[colors][textSecondary])
        }
    }
    if (entries.isEmpty()) {
        LunaFeedEmpty(stringResource(Res.string.port4_push4_log_empty), stringResource(Res.string.port4_push4_log_empty_detail), icon = Glyphs.Bell)
        return
    }
    val days = remember(entries) { lunaFeedDays(entries) { it.at } }
    ScrollbarBox(Modifier.fillMaxSize()) { list ->
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = lunaFeedPadding()) {
            for ((day, ofDay) in days) {
                item(key = "day-$day") { LunaFeedLabel(dayHeading(ofDay.first().at)) }
                items(ofDay, key = { it.id }, contentType = { "push" }) { entry ->
                    // Without a title of its own the bot heads the row already.
                    val owner = entry.bot?.takeIf { entry.title.isNotBlank() }
                    LedgerRow(
                        // Under its day, so the clock alone.
                        time = ledgerTime(entry.at.toDouble(), nowMillis = entry.at * 1000),
                        title = push4EntryTitle(entry),
                        modifier = Modifier.lunaFeedKey(onClick = { open = entry }, label = stringResource(Res.string.port4_push4_log_read)),
                        detail = remember(entry.text) { entry.text.lunaRowPreview() },
                        gutter = LunaFeedInset,
                        after = if (owner != null) ({ LunaFeedBy(owner) }) else null,
                    )
                }
            }
        }
    }
}

/** Whose a line of the ledger is, after its words, where more than one bot's are listed. */
@Composable
internal fun LunaFeedBy(bot: String) = Text(push4BotLabel(bot), style = Theme[typography][caption], color = Theme[colors][textMuted], singleLine = true)

/** One push, read in full, and at its end what it asks for and the way to its chat. */
@Composable
private fun Push4PushLogEntryView(
    entry: Push4LogEntry,
    proposals: Boolean,
    onBack: () -> Unit,
    onOpenChat: (Push4LogEntry) -> Unit,
    onProposal: (Push4LogEntry, Int, Boolean) -> Unit,
) {
    LunaPageHead(
        push4EntryTitle(entry),
        onBack = onBack,
        subtitle = listOfNotNull(entry.bot?.let(::push4BotLabel), messageTime(entry.at.toDouble(), uses24HourClock())).joinToString(", "),
        large = false,
    )
    Column(
        Modifier.fillMaxSize().verticalScrollWithBar().padding(lunaFeedPadding()).padding(horizontal = LunaFeedInset),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CopyableOnDesktop {
            Text(entry.text.ifBlank { stringResource(Res.string.port4_push4_log_no_text) }, style = Theme[typography][body], color = Theme[colors][text])
        }
        if (entry.session != null) {
            // What it asks for comes before the way into its chat.
            val asked = if (proposals) push4Proposals(entry.text) else emptyList()
            asked.forEachIndexed { i, number ->
                LunaVerdictKeys(
                    allow = stringResource(Res.string.port4_push4_proposal_approve, number),
                    deny = stringResource(Res.string.port4_push4_proposal_deny, number),
                    onAllow = { onProposal(entry, number, true) },
                    onDeny = { onProposal(entry, number, false) },
                    lit = i == 0,
                )
            }
            Button(
                stringResource(Res.string.port4_push4_log_open_chat),
                onClick = { onOpenChat(entry) },
                variant = if (asked.isEmpty()) ButtonVariant.Primary else ButtonVariant.Secondary,
            )
        }
    }
}

/**
 * Approvals a script on the gateway's computer or a terminal session asks (A16, R3-32-8, luna-approvals), each with
 * Allow and Deny, above the Inbox's reports while they wait. The app is open and so unlocked: answering here is as
 * safe as answering an approval card in a chat. [inset]: kept off the page's sides itself (false in a list that does).
 */
@Composable
internal fun Push4OutsideApprovals(requests: List<Push4OutsideApproval>, inset: Boolean = true, onAnswer: (Push4OutsideApproval, Boolean) -> Unit) {
    Column(if (inset) Modifier.padding(horizontal = LunaFeedEdge) else Modifier.fillMaxWidth()) {
        LunaFolding(requests, { it.id }) { request, leaving ->
            Push4OutsidePane(
                request,
                lead = request.id == requests.firstOrNull()?.id,
                enabled = !leaving,
                onAllow = { onAnswer(request, true) },
                onDeny = { onAnswer(request, false) },
                modifier = Modifier.padding(top = LunaAskAir),
            )
        }
    }
}

/** One of them, on its pane as a chat's request is ([LunaNeedsYouCard]): what it is for, who asks and since when, the command, the answers. */
@Composable
private fun Push4OutsidePane(request: Push4OutsideApproval, lead: Boolean, enabled: Boolean, onAllow: () -> Unit, onDeny: () -> Unit, modifier: Modifier = Modifier) {
    val kind = stringResource(if (request.fromTerminal) Res.string.port4_push4_outside_from_cli else Res.string.port4_push4_outside_from_script)
    LunaAskPane(
        title = request.detail.ifBlank { kind }.replaceFirstChar { it.uppercase() },
        where = listOfNotNull(kind.takeIf { request.detail.isNotBlank() }, request.profile?.let(::push4BotLabel)).joinToString(", "),
        face = {
            val bot = request.profile
            if (bot != null) Push4BotFace(bot, LunaAskFace) else World(request.kind, size = LunaAskFace)
        },
        modifier = modifier,
        time = if (request.createdAt.isFinite() && request.createdAt > 0) sinceWords(request.createdAt) else null,
        lead = lead,
    ) {
        // The command in full, wrapped in its well: never cut short.
        if (request.title.isNotBlank()) LunaCommandWell(request.title, lines = Int.MAX_VALUE)
        LunaAskKeys {
            LunaVerdictKeys(
                allow = stringResource(Res.string.port4_push4_outside_allow),
                deny = stringResource(Res.string.port4_push4_outside_deny),
                onAllow = onAllow,
                onDeny = onDeny,
                lit = lead,
                enabled = enabled,
            )
        }
    }
}

/** How long ago [at] (epoch seconds) was, kept true while it shows: these requests live for minutes. */
@Composable
private fun sinceWords(at: Double): String {
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(SINCE_STEP_MILLIS)
            now = Clock.System.now().toEpochMilliseconds()
        }
    }
    return relativeTime(at, now)
}

private const val SINCE_STEP_MILLIS = 20_000L
