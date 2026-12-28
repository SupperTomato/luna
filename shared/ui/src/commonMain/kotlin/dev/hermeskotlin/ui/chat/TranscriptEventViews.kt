package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.DeliveryOutcome
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.TranscriptEvent
import dev.hermeskotlin.core.chat.messageTarget
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.CheckCheck
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.designsystem.icons.MessageCircleOff
import dev.hermeskotlin.designsystem.icons.Puzzle
import dev.hermeskotlin.designsystem.icons.Settings
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.bots.BotAvatar
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.stringResource

/**
 * A row the machinery wrote into the chat: one quiet line saying what happened, which opens to the words or the output
 * behind it. Desktop shows most of these as collapsed notes too; delivery receipts, which Desktop leaves as raw process
 * output, say in words how a message to another bot ended.
 */
@Composable
// Let the concrete row compare its input. Skipping at the interface can hide an equal card replacement.
@NonRestartableComposable
internal fun TranscriptEventRow(event: TranscriptEvent) {
    when (event) {
        is TranscriptEvent.SystemMessages -> SystemMessages(event.entries, LocalAppSettings.current.showRoutines)
        is TranscriptEvent.Compaction -> EventLine(
            Glyphs.History,
            stringResource(Res.string.chat_event_compaction),
            body = if (event.body.isNotBlank()) ({ MarkdownText(event.body) }) else null,
        )
        is TranscriptEvent.FromBot -> FromBotNote(event)
        is TranscriptEvent.Delivery -> DeliveryLine(event)
        is TranscriptEvent.Process -> EventLine(Glyphs.SquareTerminal, event.title, failed = event.failed, printed = event.output)
        is TranscriptEvent.Routine -> RoutineDisclosure(event)
        is TranscriptEvent.FailedTurn -> EventLine(
            Glyphs.CircleAlert,
            event.text.ifBlank { stringResource(Res.string.chat_event_failed_turn) },
            failed = true,
        )
        is TranscriptEvent.Label -> Text(event.text, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        is TranscriptEvent.PluginCard -> PluginCardDisclosure(event)
    }
}

@Composable
private fun PluginCardDisclosure(event: TranscriptEvent.PluginCard) {
    val title = event.pluginId?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.sessions_nav_plugins)
    if (event.text.isBlank()) {
        EventLine(Glyphs.Puzzle, title)
    } else {
        AdaptiveTranscriptDisclosure(
            icon = { LineGlyph(Glyphs.Puzzle) },
            label = title,
            disclosureKey = event.cardId?.let { "plugin-card:${event.pluginId?.length ?: -1}:${event.pluginId.orEmpty()}:$it" },
            initiallyOpen = true,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Plugin content is not a bot reply. Do not route links, files, or widgets in its text.
                CopyableOnDesktop { Text(event.text, style = Theme[typography][bodySmall]) }
                val forms = LocalResultSession.current?.forms
                val action = remember(forms, PluginFormBindingKey(event)) { forms?.card(event) }
                if (action != null) PluginControls(action)
            }
        }
    }
}

@Composable
private fun RoutineDisclosure(event: TranscriptEvent.Routine) {
    val icon = if (event.failed) Glyphs.CircleAlert else Glyphs.AlarmClock
    val title = when (val name = event.name) {
        null -> stringResource(if (event.failed) Res.string.chat_event_routine_problem_unnamed else Res.string.chat_event_routine_unnamed)
        else -> stringResource(if (event.failed) Res.string.chat_event_routine_problem else Res.string.chat_event_routine, name)
    }
    if (event.body.isBlank()) EventLine(icon, title, failed = event.failed)
    else AdaptiveTranscriptDisclosure(
        icon = { LineGlyph(icon, event.failed) },
        label = title,
        initiallyOpen = event.result,
    ) { CopyableOnDesktop { MarkdownText(event.body) } }
}

/** The same disclosure as Reasoning; open, each entry is its own line, its words a tap further. */
@Composable
private fun SystemMessages(entries: List<TranscriptEvent>, showRoutines: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val visible = remember(entries, showRoutines) { entries.visibleSystemEntries(showRoutines) }
    val label = stringResource(Res.string.moon_work_system_messages, visible.size)
    val icon: @Composable () -> Unit = { LineGlyph(Glyphs.Settings) }
    // Counted from the newest, as the group is keyed: one opened stays open when an earlier page adds entries above.
    val rows: @Composable () -> Unit = { Column { visible.forEach { (newestIndex, entry) -> key(newestIndex) { TranscriptEventRow(entry) } } } }
    if (LocalOpenTranscriptPreview.current != null && LocalTranscriptInlineBudget.current > 0.dp) {
        // Beside a details view a long section opens there; inline (the phone) it keeps the floating Close.
        AdaptiveTranscriptDisclosure(icon = icon, label = label, content = rows)
        return
    }
    TranscriptCollapseSection(expanded, stringResource(Res.string.chat_close_system_messages), onClose = { expanded = false }) {
        Disclosure(icon = icon, label = label, expanded = expanded, onToggle = { expanded = !expanded }, content = rows)
    }
}

/** Another bot's message, as that bot speaking. */
@Composable
private fun FromBotNote(event: TranscriptEvent.FromBot) {
    val faces = LocalBotFaces.current
    val bot = remember(faces, event.handle, event.sender) { faces.find(event.handle) ?: faces.find(event.sender) }
    Exchange(bot, handle = event.handle ?: event.sender, heading = bot?.label ?: event.sender, words = event.body, incoming = true)
}

/** How a message to another bot ended, in words: their reply, that it's still on its way, or why it failed. */
@Composable
private fun DeliveryLine(event: TranscriptEvent.Delivery) {
    val faces = LocalBotFaces.current
    val bot = remember(faces, event.target) { faces.find(event.target) }
    val who = bot?.label ?: event.target?.let { "@$it" } ?: stringResource(Res.string.chat_event_other_bot)
    when (val outcome = event.outcome) {
        // A receipt, not a reply. Its text is what the other bot wrote in its own turn after reading the
        // message, usually a note for its human (often quoting us); a real answer comes as its own message.
        is DeliveryOutcome.Replied -> EventLine(Glyphs.CheckCheck, stringResource(Res.string.chat_event_delivered, who)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(Res.string.chat_event_noted, who), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                MarkdownText(outcome.text)
            }
        }
        DeliveryOutcome.NoReply -> EventLine(Glyphs.MessageCircleOff, stringResource(Res.string.chat_event_no_reply, who))
        is DeliveryOutcome.Waiting -> EventLine(
            Glyphs.Hourglass, stringResource(Res.string.moon_work_still_waiting, who), printed = outcome.detail,
        )
        is DeliveryOutcome.Failed -> EventLine(
            Glyphs.CircleAlert, stringResource(Res.string.moon_work_unreachable, who, outcome.label), failed = true, printed = outcome.detail,
        )
    }
}

/**
 * This bot's answer to another bot's message, as a note addressed to it: "Reply to X" and the first lines; the whole
 * reply, with its tools and reasoning, a tap away.
 */
@Composable
internal fun RepliedToFold(to: String, preview: String, content: @Composable () -> Unit) {
    val faces = LocalBotFaces.current
    val bot = remember(faces, to) { faces.find(to) }
    val heading = stringResource(Res.string.moon_work_reply_to_bot, bot?.label ?: to)
    Exchange(bot, handle = to, heading = heading, words = preview, incoming = false, full = content)
}

/** This bot's `message_agent` call, as a note addressed to the other bot: "To X" and the message. */
@Composable
internal fun MessagedLine(tool: ToolActivity) {
    val target = remember(tool.input) { tool.input?.let { messageTarget(JsonPrimitive(it)) } }
    val message = remember(tool.input) { tool.input?.let(::messageText) }
    val faces = LocalBotFaces.current
    val bot = remember(faces, target) { faces.find(target) }
    val who = bot?.label ?: target?.let { "@$it" } ?: stringResource(Res.string.chat_to_bot_another)
    // Why it wasn't sent is what the call gave back, as it was printed.
    val problem = tool.output?.takeIf { tool.failed && it.isNotBlank() }
    Exchange(
        bot,
        handle = target,
        heading = stringResource(
            when {
                tool.running -> Res.string.moon_work_sending_to_bot
                tool.failed -> Res.string.moon_work_not_sent_to_bot
                else -> Res.string.moon_work_to_bot
            },
            who,
        ),
        words = if (tool.failed) problem.orEmpty() else message.orEmpty(),
        incoming = false,
        sending = tool.running,
        failed = tool.failed,
        full = if (problem != null) ({ OutputBlock(stringResource(Res.string.chat_tool_error), problem, failed = true) }) else null,
    )
}

/**
 * The bot a row is part of an exchange with (its profile), or null for a row that isn't: another bot's
 * message, a delivery to one, a reply to one, or a turn that messaged one.
 */
internal fun exchangePartner(message: ChatMessage, faces: dev.hermeskotlin.ui.bots.BotFaces): String? {
    fun profile(name: String?) = name?.let { faces.find(it)?.name ?: it.lowercase() }
    return when (message) {
        is ChatMessage.Event -> when (val event = message.event) {
            is TranscriptEvent.FromBot -> profile(event.handle ?: event.sender)
            is TranscriptEvent.Delivery -> profile(event.target)
            else -> null
        }
        is ChatMessage.Assistant -> profile(message.repliedTo)
            ?: message.tools.firstOrNull { it.name == dev.hermeskotlin.core.chat.MESSAGE_AGENT_TOOL }
                ?.let { tool -> profile(tool.input?.let { messageTarget(JsonPrimitive(it)) }) }
        else -> null
    }
}

/**
 * One side of an exchange with another bot, set like a line of a play: that bot's face on the margin, the [heading] that
 * says who speaks, or to whom, level with it, and the first lines of the [words] under that. A tap shows all of them, or
 * [full] instead when it is given (a whole reply with its tools, or an error as it was printed). What another bot says is
 * in full ink; what this one sent stands back a step.
 */
@Composable
private fun Exchange(
    bot: Bot?,
    handle: String?,
    heading: String,
    words: String,
    incoming: Boolean,
    sending: Boolean = false,
    failed: Boolean = false,
    full: (@Composable () -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val style = Theme[typography][bodySmall]
    val ink = Theme[colors][if (incoming) text else textSecondary]
    val toggle = if (words.isBlank() && full == null) Modifier else Modifier
        .clip(shape)
        .handCursor()
        .clickable(
            interactionSource = null,
            indication = rememberHoverIndication(Theme[colors][textSecondary], shape),
            onClickLabel = stringResource(if (open) Res.string.chat_show_less else Res.string.chat_show_all),
        ) { open = !open }
    // Opened on the desktop, the text is for selecting: only the heading folds it again.
    val reading = isDesktop && open
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .reach(EXCHANGE_LIGHT, EXCHANGE_LIGHT)
                .then(if (reading) Modifier else toggle)
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = EXCHANGE_LIGHT, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Face(bot, handle)
            Column(Modifier.weight(1f)) {
                Row(
                    // The first line of the heading stands level with the middle of the face.
                    (if (reading) toggle else Modifier).heightIn(min = EXCHANGE_FACE),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        heading,
                        Modifier.weight(1f, fill = false),
                        style = style.copy(fontWeight = FontWeight.SemiBold),
                        color = if (failed) Theme[colors][danger] else ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (sending) WorkMoon(WorkState.UnderWay, size = 12.dp)
                }
                when {
                    open && full != null -> Unit
                    open -> CopyableOnDesktop { MarkdownText(words) }
                    words.isNotBlank() -> Text(remember(words) { words.toPreview() }, style = style, color = ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (open && full != null) full()
    }
}

/** How far the light under the pointer reaches past an [Exchange], whose face stands on the transcript's margin. */
private val EXCHANGE_LIGHT = 8.dp

private val EXCHANGE_FACE = 28.dp

/** The face of the [bot] a line is about. One this app doesn't know is a world told by its [handle]; one with no name, just a bot. */
@Composable
private fun Face(bot: Bot?, handle: String?) {
    when {
        bot != null -> BotAvatar(bot, LocalBotFaces.current.picture(bot), size = EXCHANGE_FACE)
        handle != null -> World(handle.lowercase(), size = EXCHANGE_FACE)
        else -> TintedIcon(Glyphs.Bot, Theme[colors][textTertiary], size = TintedIconSize.Medium)
    }
}

private fun String.toPreview(): String = replace(Regex("""[*_`#>]+"""), "").replace(Regex("\\s+"), " ").trim()

private fun messageText(input: String): String? = runCatching {
    ((HermesJson.parseToJsonElement(input) as? JsonObject)?.get("message") as? JsonPrimitive)?.contentOrNull
}.getOrNull()?.takeIf { it.isNotBlank() }

/** A line's glyph, in two tones, in the column the tools' lines keep for theirs. */
@Composable
private fun LineGlyph(icon: ImageVector, failed: Boolean = false, modifier: Modifier = Modifier) {
    TintedIcon(icon, Theme[colors][if (failed) danger else textTertiary], modifier.size(WorkMark), TintedIconSize.Small)
}

/**
 * One quiet line on the transcript's margin: what happened, behind its glyph. It opens to the [body] behind it, under its
 * words, or to what was [printed], in a well with a way to copy it. With nothing to open, the line is all there is of it
 * (why a turn failed), so it says all of it.
 */
@Composable
private fun EventLine(
    icon: ImageVector,
    words: String,
    failed: Boolean = false,
    printed: String? = null,
    body: (@Composable () -> Unit)? = null,
) {
    val ink = Theme[colors][if (failed) danger else textSecondary]
    val output = printed?.takeIf { it.isNotBlank() }
    if (body == null && output == null) {
        val style = Theme[typography][bodySmall]
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(WorkGap)) {
            LineGlyph(icon, failed, Modifier.padding(top = ((style.lineHeightDp() - WorkMark) / 2).coerceAtLeast(0.dp)))
            Text(words, Modifier.weight(1f), style = style, color = ink)
        }
        return
    }
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        WorkLine(
            icon,
            remember(words, ink) { buildAnnotatedString { withStyle(SpanStyle(color = ink)) { append(words) } } },
            onClick = { open = !open },
            expanded = open,
            clickLabel = stringResource(if (open) Res.string.chat_hide_details else Res.string.chat_show_details),
            maxLines = if (open) Int.MAX_VALUE else 2,
            tint = Theme[colors][if (failed) danger else textTertiary],
        )
        if (open && body != null) Box(Modifier.padding(start = WorkMark + WorkGap, bottom = 8.dp)) { CopyableOnDesktop(body) }
        if (open && output != null) Box(Modifier.padding(bottom = 8.dp)) { OutputBlock(stringResource(Res.string.chat_tool_output), output) }
    }
}
