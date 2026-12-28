package dev.hermeskotlin.ui.rooms

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.mentionQuery
import dev.hermeskotlin.core.rooms.RoomAttachment
import dev.hermeskotlin.core.rooms.RoomCommand
import dev.hermeskotlin.core.rooms.mentionable
import dev.hermeskotlin.core.rooms.mentionsEveryone
import dev.hermeskotlin.core.rooms.roomRecipients
import dev.hermeskotlin.core.slash.SlashSuggestion
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.commitComposingOnEnter
import dev.hermeskotlin.designsystem.icons.AtSign
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Paperclip
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalFocusHeld
import dev.hermeskotlin.ui.LocalWindowFit
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.ShortcutHandler
import dev.hermeskotlin.ui.WindowFit
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.chat.AttachSheet
import dev.hermeskotlin.ui.chat.BarButton
import dev.hermeskotlin.ui.chat.ComposerKey
import dev.hermeskotlin.ui.chat.ComposerTray
import dev.hermeskotlin.ui.chat.ContinueLists
import dev.hermeskotlin.ui.chat.MentionChoice
import dev.hermeskotlin.ui.chat.MentionSuggestions
import dev.hermeskotlin.ui.chat.SendButton
import dev.hermeskotlin.ui.chat.SendIcon
import dev.hermeskotlin.ui.chat.SlashSuggestions
import dev.hermeskotlin.ui.chat.composerKey
import dev.hermeskotlin.ui.chat.isPickKey
import dev.hermeskotlin.ui.chat.moveHighlight
import dev.hermeskotlin.ui.chat.rememberAttachmentPicker
import dev.hermeskotlin.ui.chat.suggestionStep
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.inbox.Words
import dev.hermeskotlin.ui.inbox.words
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * What the user says to the room: the words on the page's margin with nothing round them, and under them what goes with
 * them, who will hear them and the key that sends. While the room works that key is Stop, with Send beside it for what is
 * typed meanwhile.
 */
@Composable
internal fun RoomComposer(room: OpenRoom, viewModel: RoomActions, mentions: RoomMentionList, commands: RoomCommandList, keysEnabled: Boolean) {
    val hasText = viewModel.composer.text.isNotBlank() || room.attachments.isNotEmpty()
    var attachOpen by remember(room.draftKey) { mutableStateOf(false) }
    // A file read belongs to this opening, even if another room opens while it finishes.
    val picker = key(viewModel, room.draftKey) {
        val draftKey = room.draftKey
        rememberAttachmentPicker(
            onPicked = { viewModel.addAttachments(it, draftKey) },
            onError = { viewModel.attachmentError(Words.Raw(it), draftKey) },
        )
    }
    AttachSheet(attachOpen, onDismiss = { attachOpen = false }, picker = picker,
        subtitle = stringResource(
            Res.string.rooms_attachment_limits,
            RoomAttachment.MAX_COUNT,
            RoomAttachment.MAX_BYTES / 1_000_000,
            RoomAttachment.MAX_TOTAL_BYTES / 1_000_000,
        ))
    val focus = remember { FocusRequester() }
    // The desktop's keys, as the chat's composer has them: an opened room takes the keyboard unless something else
    // holds it, Ctrl+L comes back to it, and typing or a paste with nothing focused lands in it.
    val focusHeld = LocalFocusHeld.current
    LaunchedEffect(room.draftKey) {
        if (!isDesktop || !keysEnabled) return@LaunchedEffect
        withFrameNanos {}
        if (!focusHeld.value) focus.requestFocus()
    }
    ShortcutHandler(enabled = isDesktop && keysEnabled && !room.attachmentRetry) { shortcut ->
        fun write(text: String) {
            focus.requestFocus()
            viewModel.composer.edit {
                append(text)
                placeCursorAtEnd()
            }
        }
        when (shortcut) {
            Shortcut.FocusComposer -> true.also { focus.requestFocus() }
            is Shortcut.Type -> true.also { write(shortcut.text) }
            Shortcut.Paste -> when {
                room.attachmentsSupported && picker.pasteAttachments() -> true
                else -> picker.clipboardText()?.let { write(it) } != null
            }
            else -> false
        }
    }
    Column(Modifier.fillMaxWidth()) {
        if (room.attachments.isNotEmpty()) {
            // The tray adds the last of the way to the margin its tiles, as panes, stand on.
            Box(Modifier.padding(horizontal = PageCardSide - 4.dp)) { ComposerTray(room.attachments, onRemove = viewModel::removeAttachment) }
        }
        if (room.attachmentRetry) Text(
            if (room.retryText.isBlank()) stringResource(Res.string.rooms_send_again)
            else stringResource(Res.string.rooms_send_again_quoted, room.retryText),
            modifier = Modifier.padding(horizontal = PageGutter),
            style = Theme[typography][caption],
            color = Theme[colors][textSecondary],
        )
        RoomField(
            viewModel.composer,
            stringResource(Res.string.rooms_message_placeholder),
            Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(horizontal = PageGutter, vertical = WORDS_AIR).focusRequester(focus).then(
                // The desktop's keys, as the chat's composer has them: Enter sends, Shift+Enter starts a line,
                // and with the `@` or `/` list up, Up and Down mark a row and Enter or Tab takes it.
                if (!isDesktop) {
                    Modifier.commitComposingOnEnter(viewModel.composer, ContinueLists)
                } else {
                    Modifier.onPreviewKeyEvent { event ->
                        mentions.onKey(event) || commands.onKey(event) || (composerKey(event) == ComposerKey.Send).also { send ->
                            if (send && hasText && !room.sending) viewModel.send()
                        }
                    }
                },
            ),
            enabled = !room.attachmentRetry,
            // Lists go on as in the chat's composer.
            typing = ContinueLists,
        )
        Row(
            Modifier.fillMaxWidth().padding(start = KEYS_START, end = KEYS_END, bottom = if (LocalWindowFit.current == WindowFit.Cover) 2.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(Glyphs.Paperclip, stringResource(Res.string.rooms_add_files), onClick = {
                // A desktop has no camera, and its file dialog picks photos as well: it opens straight away.
                if (room.attachmentsSupported) { if (isDesktop) picker.pickFiles() else attachOpen = true }
                else viewModel.attachmentError(words(Res.string.rooms_attachments_unsupported), room.draftKey)
            }, enabled = !room.sending && !room.attachmentRetry && room.attachments.size < RoomAttachment.MAX_COUNT)
            BarButton(Glyphs.AtSign, stringResource(Res.string.rooms_mention), onClick = { viewModel.composer.startMention() }, enabled = !room.attachmentRetry)
            // Who answers first, by the gateway's own @ rule: everyone, unless the message names someone.
            val members = room.room.members
            val recipients by remember(members) { derivedStateOf { roomRecipients(viewModel.composer.text.toString(), members) } }
            Text(
                stringResource(Res.string.rooms_to, recipients.joinToString(", ") { it.label }).takeIf { recipients.isNotEmpty() }.orEmpty(),
                modifier = Modifier.weight(1f).padding(start = 4.dp, end = 8.dp),
                style = Theme[typography][caption],
                color = Theme[colors][textTertiary],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            RoomDictationButton(viewModel.dictation, enabled = !room.sending && !room.attachmentRetry) { viewModel.attachmentError(it, room.draftKey) }
            if (room.working) {
                if (hasText) SendButton(SendIcon.Send, onClick = viewModel::send, enabled = !room.sending)
                SendButton(SendIcon.Stop, onClick = viewModel::stop, enabled = true)
            } else {
                SendButton(SendIcon.Send, onClick = viewModel::send, enabled = hasText && !room.sending)
            }
        }
    }
}

/**
 * Where the words to a room are typed: on the page itself, with nothing round them, and [hint] until there are some. It
 * grows to [lines] and scrolls from there on.
 */
@Composable
internal fun RoomField(
    state: TextFieldState,
    hint: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    lines: Int = 8,
    typing: InputTransformation = InputTransformation,
) {
    UnstyledTextField(
        state = state,
        enabled = enabled,
        textStyle = Theme[typography][body],
        textColor = Theme[colors][text],
        cursorBrush = SolidColor(Theme[colors][accent]),
        // UnstyledTextField defaults to unspecified colors, which hides the selection and its handles.
        selectionColors = LocalTextSelectionColors.current,
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = lines),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        inputTransformation = typing,
        modifier = modifier,
    ) {
        TextInput(placeholder = { Text(hint, style = Theme[typography][body], color = Theme[colors][textTertiary]) })
    }
}

/** Puts an `@` where the cursor is, which brings up the members to pick from. */
private fun TextFieldState.startMention() = edit {
    val at = selection
    val previous = asCharSequence().getOrNull(at.start - 1)
    // A second tap doesn't start another @.
    if (at.collapsed && previous == '@') return@edit
    val before = if (previous != null && !previous.isWhitespace()) " @" else "@"
    replace(at.start, at.end, before)
    // Over a selection, the cursor goes after the @ rather than selecting it.
    placeCursorBeforeCharAt(at.start + before.length)
}

/**
 * The `@` list over the room's composer: "Everyone" and the members that what's typed after `@` can mean.
 * A pick puts the member's room handle in, which is what the gateway matches (not the chat's `@hermes`).
 */
@Composable
internal fun RoomMentions(room: OpenRoom, mentions: RoomMentionList) {
    val choices = mentions.choices
    AnimatedVisibility(visible = !room.attachmentRetry && choices.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
        // Kept through the fade-out, so the list doesn't empty before it leaves.
        var shown by remember { mutableStateOf(choices) }
        if (choices.isNotEmpty()) shown = choices
        MentionSuggestions(shown, hazeState = null, marked = if (isDesktop) mentions.marked.coerceAtLeast(0) else -1, onPick = mentions::pick)
    }
}

/** The members what's typed after `@` can mean, the one Up and Down have marked on the desktop, and the pick. */
@Stable
internal class RoomMentionList(val choices: List<MentionChoice>, private val pickAt: (MentionChoice) -> Unit) {
    var marked by mutableIntStateOf(-1)

    fun pick(choice: MentionChoice) = pickAt(choice)

    /** The desktop's keys in the composer while the list shows: Up and Down mark, Enter or Tab takes the marked one. */
    fun onKey(event: KeyEvent): Boolean {
        if (choices.isEmpty()) return false
        suggestionStep(event)?.let { step -> return true.also { marked = moveHighlight(marked, step, choices.size) } }
        if (!isPickKey(event)) return false
        pick(choices[marked.coerceIn(choices.indices)])
        return true
    }
}

@Composable
internal fun rememberRoomMentions(room: OpenRoom, viewModel: RoomActions, faces: BotFaces): RoomMentionList {
    val members = room.room.members
    val mention by remember(viewModel) {
        derivedStateOf { viewModel.composer.let { mentionQuery(it.text.toString(), it.selection.end) } }
    }
    val retry = room.attachmentRetry
    val everyoneLabel = stringResource(Res.string.rooms_everyone)
    return remember(mention, members, faces, retry, everyoneLabel) {
        val typed = mention
        val everyone = MentionChoice(everyoneLabel, "all", bot = null).takeIf { typed != null && mentionsEveryone(typed.query) }
        val choices = if (typed == null || retry) emptyList() else listOfNotNull(everyone) + members.mentionable(typed.query).mapNotNull { member ->
            member.handle?.let { MentionChoice(member.label, it, faces.roomBot(member.profile ?: member.memberId)) }
        }
        RoomMentionList(choices) { choice ->
            if (!retry && typed != null) viewModel.composer.edit { replace(typed.start, typed.end, "@${choice.handle} ") }
        }
    }
}

/**
 * The `/` list over the room's composer: the commands a room takes ([RoomCommand]), while what's typed is a
 * command's name and nothing after it.
 */
@Composable
internal fun RoomCommands(room: OpenRoom, commands: RoomCommandList) {
    val choices = commands.choices
    AnimatedVisibility(visible = !room.attachmentRetry && choices.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
        // Kept through the fade-out, so the list doesn't empty before it leaves.
        var shown by remember { mutableStateOf(choices) }
        if (choices.isNotEmpty()) shown = choices
        SlashSuggestions(shown, hazeState = null, marked = if (isDesktop) commands.marked.coerceAtLeast(0) else -1, onPick = commands::pick)
    }
}

/** The room commands what's typed can mean, the one Up and Down have marked on the desktop, and the pick. */
@Stable
internal class RoomCommandList(val choices: List<SlashSuggestion>, private val pickAt: (SlashSuggestion) -> Unit) {
    var marked by mutableIntStateOf(-1)

    fun pick(choice: SlashSuggestion) = pickAt(choice)

    fun onKey(event: KeyEvent): Boolean {
        if (choices.isEmpty()) return false
        suggestionStep(event)?.let { step -> return true.also { marked = moveHighlight(marked, step, choices.size) } }
        if (!isPickKey(event)) return false
        pick(choices[marked.coerceIn(choices.indices)])
        return true
    }
}

@Composable
internal fun rememberRoomCommands(room: OpenRoom, viewModel: RoomActions): RoomCommandList {
    // Only a command's name so far: `/`, then letters, nothing after them.
    val typed by remember(viewModel) {
        derivedStateOf { viewModel.composer.text.toString().takeIf { ROOM_COMMAND_NAME.matches(it) }?.drop(1)?.lowercase() }
    }
    val retry = room.attachmentRetry || room.attachments.isNotEmpty()
    val status = stringResource(Res.string.rooms_slash_status)
    val model = stringResource(Res.string.rooms_slash_model)
    val new = stringResource(Res.string.rooms_slash_new)
    return remember(typed, retry, status, model, new) {
        val query = typed
        val choices = if (query == null || retry) emptyList() else RoomCommand.NAMES.filter { it.startsWith(query) }.map { name ->
            SlashSuggestion(text = "/$name ", label = "/$name", description = when (name) {
                "status" -> status
                "model" -> model
                else -> new
            })
        }
        RoomCommandList(choices) { choice -> viewModel.composer.setTextAndPlaceCursorAtEnd(choice.text) }
    }
}

private val ROOM_COMMAND_NAME = Regex("/[A-Za-z]*")

/** With this much over and under it, a single line of the field is as high as a finger's target. */
private val WORDS_AIR = if (isDesktop) 8.dp else 12.dp

/** The keys stand well inside their targets: from here their first glyph is on the page's margin, and Send's disc ends on it. */
private val KEYS_START = if (isDesktop) 16.dp else 10.dp
private val KEYS_END = if (isDesktop) PageGutter else 20.dp
