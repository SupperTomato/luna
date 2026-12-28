package dev.hermeskotlin.ui.apiserver

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.apiserver.ApiServerApproval
import dev.hermeskotlin.core.apiserver.ApiServerChatState
import dev.hermeskotlin.core.apiserver.ApiServerLine
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.EclipsedMoon
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.TalkMoonButton
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.askedStyle
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/*
 * The chat with an API server, set as Luna sets its own: what one asked in the book's voice, the answer in the text one
 * reads in, a question of Hermes's on a pane under its eclipse, and the message field on the horizon.
 */

/** On a wide window the chat keeps to a line one can read. */
private val CHAT_MOST = 720.dp

/** Under this height, the cover screen's, a question takes the room the chat has. */
private val SHORT = 420.dp

/** The server's chat, under a head that says where it runs, so it can't be taken for one on the usual gateway. */
@Composable
internal fun ApiServerChatPage(ui: ApiServerPageUi, actions: ApiServerPageActions, voice: ApiServerVoiceSlots, onHistory: () -> Unit) {
    val chat = ui.chat
    BoxWithConstraints(
        Modifier.fillMaxSize().skyBackground().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding(),
    ) {
        val alone = maxHeight < SHORT && chat.approval != null
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            LunaPageHead(
                ui.title, onBack = actions::back, modifier = Modifier.widthIn(max = CHAT_MOST),
                subtitle = stringResource(Res.string.moon_admin_api_where, ui.address).takeIf { !alone }, large = false,
            ) {
                IconButton(Glyphs.History, contentDescription = stringResource(Res.string.port4_endpoints4_api_tab_chats), onClick = onHistory)
                IconButton(Glyphs.SquarePen, contentDescription = stringResource(Res.string.port4_polish9_api_new_chat_spoken), onClick = actions::newChat, enabled = !chat.busy)
            }
            Box(Modifier.weight(1f).widthIn(max = CHAT_MOST).fillMaxWidth()) {
                when {
                    alone -> Box(Modifier.fillMaxSize().verticalScrollWithBar()) { chat.approval?.let { Question(it, actions, short = true) } }
                    chat.lines.isEmpty() && chat.approval == null ->
                        EmptyState(Glyphs.MessagesSquare, stringResource(Res.string.port4_polish9_api_empty_title), stringResource(Res.string.port4_polish9_api_empty_detail))
                    else -> Conversation(chat, voice)
                }
            }
            // Over the message field, so its answers stay in view however far the chat has gone.
            if (!alone) chat.approval?.let { Box(Modifier.widthIn(max = CHAT_MOST)) { Question(it, actions, short = false) } }
            Composer(ui, actions, voice)
        }
    }
}

@Composable
private fun Conversation(chat: ApiServerChatState, voice: ApiServerVoiceSlots) {
    val list = rememberLazyListState()
    // Follows the reply as it's written: to the end of the last line, however tall it is. A request, as
    // ChatScreen does, so the list moves at its next layout rather than being measured from the effect's thread.
    LaunchedEffect(chat.lines.size, chat.lines.lastOrNull()?.text?.length) {
        if (chat.lines.isNotEmpty()) list.requestScrollToItem(chat.lines.size - 1, 1_000_000)
    }
    // The reply still being written while an approval waits: its last tool waits for that OK.
    val waitingId = chat.lines.lastOrNull()?.takeIf { chat.approval != null && it.streaming }?.id
    // The last words end clear of the dark over the message field, or, with a question under them, close to its moon.
    val end = if (chat.approval == null) FIELD_VEIL + 4.dp else 8.dp
    ScrollbarBox(list, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = 8.dp, bottom = end)) {
            itemsIndexed(chat.lines, key = { _, line -> line.id }) { i, line ->
                if (line.role == ApiServerLine.Role.User) Asked(line.text, first = i == 0) else Answer(line, voice, waiting = line.id == waitingId)
            }
        }
    }
}

/** How far over the message field's horizon the chat goes dark. */
private val FIELD_VEIL = 36.dp

/** What one asked, a headline over its answer. */
@Composable
private fun Asked(words: String, first: Boolean) {
    CopyableOnDesktop {
        Text(
            words, style = askedStyle(words), color = Theme[colors][text],
            modifier = Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 30.dp, bottom = 14.dp).semantics { heading() },
        )
    }
}

@Composable
private fun Answer(line: ApiServerLine, voice: ApiServerVoiceSlots, waiting: Boolean) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (line.tools.isNotEmpty()) ToolsRun(line.tools, waiting)
        if (line.text.isNotEmpty()) CopyableOnDesktop { MarkdownText(line.text, streaming = line.streaming) }
        if (line.cut) Text(stringResource(Res.string.port4_endpoints4_api_cut), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        if (!line.streaming && line.text.isNotEmpty()) voice.replyActions(line.text)
    }
}

/**
 * The tools behind a reply. [waiting]: its last one waits for the user's OK (the question under the chat), so it says so,
 * in the copper of what waits, rather than that it ran.
 */
@Composable
private fun ToolsRun(tools: List<String>, waiting: Boolean) {
    val names = tools.distinct()
    val words = if (waiting) {
        val last = tools.last()
        val before = names.filter { it != last }
        listOfNotNull(
            if (before.isEmpty()) null else stringResource(Res.string.port4_endpoints4_api_ran_tools, before.joinToString()),
            stringResource(Res.string.port4_polish9_api_tool_waiting, last),
        ).joinToString(". ")
    } else {
        stringResource(Res.string.port4_endpoints4_api_ran_tools, names.joinToString())
    }
    Row(
        Modifier.background(Theme[colors][surface2], RoundedCornerShape(Theme[radii][radiusSmall])).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (waiting) PhaseMark(1f, size = 12.dp, tone = PhaseTone.NeedsYou)
        else UnstyledIcon(Glyphs.Wrench.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(18.dp))
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][if (waiting) eclipse else textSecondary])
    }
}

/**
 * What Hermes asks before it goes on: its words and the command under an eclipse, one lit key for a single yes, and the
 * other answers as words, the no in copper. On a [short] screen there is no moon, the no stands beside the yes, and what it
 * says about the command comes after the answers, so that neither has to be scrolled to.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Question(approval: ApiServerApproval, actions: ApiServerPageActions, short: Boolean) {
    val first = listOf("once", "session", "always").firstOrNull { it in approval.choices } ?: approval.choices.firstOrNull { it != "deny" }
    val rest = approval.choices.filter { it != first }.sortedBy { if (it == "deny") 1 else 0 }
    val beside = rest.filter { short && it == "deny" }
    val below = rest - beside.toSet()
    val about = @Composable {
        if (approval.description.isNotBlank()) Text(approval.description, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
    Box(Modifier.fillMaxWidth().padding(start = PageCardSide, end = PageCardSide, top = if (short) 4.dp else MOON_OVER, bottom = 10.dp)) {
        Surface(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = if (short) 10.dp else 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(if (short) 6.dp else 12.dp)) {
                Text(
                    stringResource(Res.string.port4_endpoints4_api_approval_title), style = Theme[typography][headingStyle], color = Theme[colors][text],
                    modifier = Modifier.padding(end = if (short) 0.dp else MOON_ACROSS + 8.dp).semantics { heading() },
                )
                if (!short) about()
                if (approval.command.isNotBlank()) {
                    // Whole, however long: what one says yes to can be read to its end. Half a line at its edge shows there is more.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                            .background(Theme[colors][well])
                            .heightIn(max = if (short) 62.dp else 142.dp)
                            .verticalScrollWithBar()
                            .padding(12.dp),
                    ) { CopyableOnDesktop { Text(approval.command, style = Theme[typography][code], color = Theme[colors][text]) } }
                }
                if (first != null || beside.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (first != null) Button(choiceLabel(first), onClick = { actions.answer(first) }, modifier = Modifier.weight(1f), size = if (short) ButtonSize.Medium else ButtonSize.Large)
                        for (choice in beside) QuietAnswer(choiceLabel(choice), refuses = true, onClick = { actions.answer(choice) })
                    }
                }
                if (below.isNotEmpty()) {
                    // The words stand on the pane's margin; what one presses reaches past them.
                    FlowRow(Modifier.offset(x = -ANSWER_REACH), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (choice in below) QuietAnswer(choiceLabel(choice), refuses = choice == "deny", onClick = { actions.answer(choice) })
                    }
                }
                if (short) about()
            }
        }
        if (!short) EclipsedMoon(MOON_ACROSS, Modifier.align(Alignment.TopEnd).padding(end = 12.dp).offset(y = -MOON_OVER))
    }
}

private val MOON_ACROSS = 84.dp
private val MOON_OVER = 34.dp
private val ANSWER_REACH = 10.dp

@Composable
private fun QuietAnswer(words: String, refuses: Boolean, onClick: () -> Unit) {
    val ink = Theme[colors][if (refuses) eclipse else textSecondary]
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier.clip(shape).handCursor().clickable(press, rememberHoverIndication(ink, shape), role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = ANSWER_REACH),
        contentAlignment = Alignment.Center,
    ) { Text(words, style = Theme[typography][label], color = ink) }
}

@Composable
private fun choiceLabel(choice: String): String = when (choice) {
    "once" -> stringResource(Res.string.port4_endpoints4_api_choice_once)
    "session" -> stringResource(Res.string.port4_endpoints4_api_choice_session)
    "always" -> stringResource(Res.string.port4_endpoints4_api_choice_always)
    "deny" -> stringResource(Res.string.port4_endpoints4_api_choice_deny)
    else -> choice
}

/** The message field on the horizon, with the moon that sends, or stops the reply; what goes on, or went wrong, is said over it. */
@Composable
private fun Composer(ui: ApiServerPageUi, actions: ApiServerPageActions, voice: ApiServerVoiceSlots) {
    val chat = ui.chat
    val activity = chat.status ?: chat.thinking?.let { stringResource(Res.string.port4_endpoints4_api_thinking) }
    Box(
        // A question stands right over the field: its answers aren't put in the dark.
        Modifier.fillMaxWidth().horizon(veil = if (chat.approval == null) FIELD_VEIL else 0.dp).navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = CHAT_MOST).fillMaxWidth().padding(start = PageGutter, end = PageGutter - 4.dp, top = HorizonRise + 6.dp, bottom = 10.dp)) {
            if (chat.busy && activity != null) AdminOutcome(activity, running = true, failed = false, modifier = Modifier.padding(vertical = 4.dp))
            chat.error?.let { error ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AdminOutcome(error, running = false, failed = true, modifier = Modifier.weight(1f))
                    IconButton(Glyphs.X, contentDescription = stringResource(Res.string.port4_endpoints4_api_dismiss), onClick = actions::dismissError)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                MessageField(ui.composer, onSend = actions::send, modifier = Modifier.weight(1f))
                voice.composerAction()
                if (chat.busy) TalkMoonButton(actions::stop, stringResource(Res.string.port4_endpoints4_api_stop), Glyphs.Square, size = 48.dp, disc = 44.dp)
                else TalkMoonButton(actions::send, stringResource(Res.string.port4_endpoints4_api_send), Glyphs.Send, size = 48.dp, disc = 44.dp)
            }
        }
    }
}

@Composable
private fun MessageField(state: TextFieldState, onSend: () -> Unit, modifier: Modifier) {
    val hint = stringResource(Res.string.port4_endpoints4_api_message)
    BasicTextField(
        state = state,
        modifier = modifier.semantics { contentDescription = hint },
        textStyle = Theme[typography][body].copy(color = Theme[colors][text]),
        cursorBrush = SolidColor(Theme[colors][accent]),
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
        keyboardOptions = KeyboardOptions(imeAction = if (isDesktop) ImeAction.Send else ImeAction.Default),
        onKeyboardAction = { if (isDesktop) onSend() },
        decorator = { words ->
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
                // The field already says its hint.
                if (state.text.isEmpty()) Text(hint, style = Theme[typography][body], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics { })
                // Without the width as its least, the field is only as wide as what's typed.
                Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { words() }
            }
        },
    )
}
