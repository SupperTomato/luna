package dev.hermeskotlin.ui.rooms

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.chat.AttachmentKind
import dev.hermeskotlin.core.chat.ShownAttachment
import dev.hermeskotlin.core.chat.linkFileUris
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomNote
import dev.hermeskotlin.core.rooms.RoomsBotsNote
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.LocalFileLinks
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.prompt
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalWindowFit
import dev.hermeskotlin.ui.WindowFit
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.chat.LocalMediaLoader
import dev.hermeskotlin.ui.chat.LocalNotice
import dev.hermeskotlin.ui.chat.LocalOpenImage
import dev.hermeskotlin.ui.chat.MessageTimeLabel
import dev.hermeskotlin.ui.chat.ReplyMediaList
import dev.hermeskotlin.ui.chat.SentAttachments
import dev.hermeskotlin.ui.chat.ViewerImage
import dev.hermeskotlin.ui.inbox.Words
import dev.hermeskotlin.ui.inbox.text
import dev.hermeskotlin.ui.inbox.words
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// What was said in a room, line by line, set as a chat sets a conversation: words straight on the page, the user's in the
// serif, a bot's under its world and its name. The hosted room, the Desktop room's copy and the rooms across gateways
// (chatlist4/CrossRoomsUi.kt) all draw these.

/**
 * Whether [line] goes on from [previous]: the same speaker's next words, which sit right under the last ones and, a
 * bot's, take their face and name from the first.
 */
internal fun roomLineFollows(previous: RoomLine?, line: RoomLine): Boolean =
    previous is RoomLine.Message && line is RoomLine.Message && previous.fromUser == line.fromUser &&
        (line.fromUser || (previous.profile == line.profile && previous.speaker == line.speaker))

/**
 * The air over [line], which comes after [before]: a question stands well away from what was said before it, an answer
 * nearer to its question, a bot's next words right under its last. A bot's words end with their Copy key, whose own
 * target adds a little to each of these.
 */
internal fun roomLineAir(before: RoomLine?, line: RoomLine): Dp = when {
    before == null -> 0.dp
    before !is RoomLine.Message || line !is RoomLine.Message -> 14.dp
    before.fromUser -> if (line.fromUser) 14.dp else 18.dp
    line.fromUser -> 22.dp
    roomLineFollows(before, line) -> 4.dp
    else -> 16.dp
}

/** How large the user's words are set: a question as a title is, a page that was pasted in as one reads a page. */
internal enum class PromptSize { Prompt, Heading, Section, Body }

/**
 * The size [words] are set in, by how many there are and over how many lines they go. On a [cover] screen it is a step
 * smaller, so that some of the answer still shows under them.
 */
internal fun promptSize(words: String, cover: Boolean = false): PromptSize {
    val lines = words.trim().count { it == '\n' } + 1
    val size = when {
        words.length <= 90 && lines <= 3 -> PromptSize.Prompt
        words.length <= 200 && lines <= 6 -> PromptSize.Heading
        words.length <= 420 && lines <= 12 -> PromptSize.Section
        else -> PromptSize.Body
    }
    return if (cover && size != PromptSize.Body) PromptSize.entries[size.ordinal + 1] else size
}

@Composable
private fun promptStyle(words: String): TextStyle {
    val cover = LocalWindowFit.current == WindowFit.Cover
    val style = when (remember(words, cover) { promptSize(words, cover) }) {
        PromptSize.Prompt -> prompt
        PromptSize.Heading -> heading
        PromptSize.Section -> section
        PromptSize.Body -> body
    }
    return Theme[typography][style].atMost(PROMPT_MOST)
}

/**
 * The user's words, as a question is printed in a book: in the serif on the page's margin, with nothing round them, the
 * time over them and the files they came with between the two.
 */
@Composable
internal fun UserLine(line: RoomLine.Message) {
    Column(Modifier.fillMaxWidth()) {
        MessageTimeLabel(line.createdAt, Modifier.padding(bottom = 3.dp))
        if (line.attachments.isNotEmpty()) {
            Column(Modifier.padding(top = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SentAttachments(remember(line.attachments) {
                    line.attachments.map { file -> ShownAttachment(file.attachmentId, file.name, when (file.kind) {
                        "image" -> AttachmentKind.Image
                        "pdf" -> AttachmentKind.Pdf
                        else -> AttachmentKind.File
                    }) }
                })
                // Open and Save for each file, read whole from the room (the gateway's download).
                RoomAttachmentDownloads(line)
            }
        }
        if (copyable(line.text)) {
            val shown = roomFind5Marked(line.text, Theme[colors][text])
            val style = promptStyle(line.text)
            if (isDesktop) SelectableWords(line.text, shown, style) else HeldWords(line.text, shown, style)
        }
    }
}

/** The user's [words] under a mouse: any part of them can be selected, and while the pointer is on them a key copies them all. */
@Composable
private fun SelectableWords(words: String, shown: AnnotatedString, style: TextStyle) {
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val seen by animateFloatAsState(if (hovered || focused) 1f else 0f, label = "copy key")
    Box(Modifier.fillMaxWidth().hoverable(pointer)) {
        SelectionContainer(Modifier.padding(end = 40.dp)) { Text(shown, style = style, color = Theme[colors][text]) }
        CopyButton(words, Modifier.align(Alignment.TopEnd).alpha(seen).onFocusChanged { focused = it.hasFocus }, label = copyLabel(null).text())
    }
}

/** The user's [words] under a finger, which held on them opens what can be done with them. */
@Composable
private fun HeldWords(words: String, shown: AnnotatedString, style: TextStyle) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    // How far down the words the finger is. The menu opens there: under words taller than the screen it would be off it.
    var at by remember { mutableIntStateOf(0) }
    Box {
        Text(
            shown,
            modifier = Modifier.holdToAct { y ->
                at = y
                open = true
            },
            style = style,
            color = Theme[colors][text],
        )
        Box(Modifier.offset { IntOffset(0, at) }) {
            DropdownMenu(
                expanded = open,
                onExpandedChange = { open = it },
                alignment = AnchorAlignment.Start,
                items = {
                    MenuAction(stringResource(Res.string.chat_copy), Glyphs.Copy) {
                        scope.launch { clipboard.setClipEntry(plainTextClipEntry(words)) }
                    }
                },
            ) { Spacer(Modifier.size(1.dp)) }
        }
    }
}

/**
 * Acts when a finger is held on it, with how far down it is. A tap does nothing, so touching the page while reading opens
 * nothing; a screen reader and a keyboard, which can't hold, act at once.
 */
@Composable
private fun Modifier.holdToAct(onAct: (y: Int) -> Unit): Modifier {
    val label = stringResource(Res.string.chat_message_actions)
    val haptics = LocalHapticFeedback.current
    val act by rememberUpdatedState(onAct)
    return clickable(interactionSource = null, indication = null, onClickLabel = label) { act(0) }
        .semantics { onLongClick(label) { act(0); true } }
        // Further in than clickable, so a finger's tap ends here.
        .pointerInput(Unit) {
            detectTapGestures(onLongPress = { held ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                act(held.y.roundToInt())
            })
        }
}

/**
 * A bot's words: its world and its name, unless it only goes on from its last line ([continued]), then the reply over the
 * page's whole width, what it delivered and a key to copy it.
 */
@Composable
internal fun MemberLine(line: RoomLine.Message, continued: Boolean, faces: BotFaces, onOpenFile: (String?, GatewayFile) -> Unit = { _, _ -> }) {
    val bot = remember(line.profile, faces) { faces.roomBot(line.profile) }
    val name = line.speaker ?: bot.label
    // Kept across recompositions: a new handler would redraw the whole message each time the room updates.
    val open by rememberUpdatedState(onOpenFile)
    val fileLinks = remember(line.profile) { { link: String -> roomFileLink(link, line.profile, open) } }
    Column(Modifier.fillMaxWidth()) {
        if (!continued) SpeakerRow(bot, name, faces, line.createdAt)
        if (line.body.isNotBlank()) SelectionContainer {
            CompositionLocalProvider(LocalFileLinks provides fileLinks) {
                MarkdownText(remember(line.body) { linkFileUris(line.body) })
            }
        }
        if (line.media.isNotEmpty()) MemberMedia(line)
        // Copies the message as the bot wrote it, not with its paths turned into links. A line of only pictures or files
        // has none.
        if (line.body.isNotBlank() && copyable(line.text)) CopyWords(line.text, name)
    }
}

/** Who speaks, over what they say: their world, their [name] and when it was. */
@Composable
internal fun SpeakerRow(bot: Bot, name: String, faces: BotFaces, createdAt: Double? = null) {
    Row(
        Modifier.padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoomMemberFace(bot, faces, SPEAKER)
        Text(
            name,
            modifier = Modifier.weight(1f, fill = false),
            style = Theme[typography][label].copy(fontWeight = FontWeight.SemiBold),
            color = Theme[colors][text],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        MessageTimeLabel(createdAt)
    }
}

/** The key under what [speaker] said that copies it. Its glyph, not its target, stands on the margin. */
@Composable
internal fun CopyWords(words: String, speaker: String) {
    CopyButton(words, Modifier.padding(top = 4.dp).offset(x = (-7).dp), label = copyLabel(speaker).text())
}

/**
 * The pictures and files a bot's line delivered, under what it said, as a chat's reply shows them: pictures
 * in a gallery, other files as chips. Each is read through the speaking bot's profile, as its file links are.
 */
@Composable
private fun MemberMedia(line: RoomLine.Message) {
    val media = LocalRoomMedia.current ?: return
    val profile = line.profile
    val eventId = line.eventId
    key(media, profile, eventId) {
        val load = remember<suspend (String) -> ByteArray?> { { source -> media.load(profile, source, eventId) } }
        val open = remember { { image: ViewerImage -> media.open(load, image) } }
        CompositionLocalProvider(LocalMediaLoader provides load, LocalOpenImage provides open, LocalNotice provides media.notify) {
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { ReplyMediaList(line.media, messageKey = eventId) }
        }
    }
}

/** A line the gateway wrote: an aside on the same margin, between what people said. */
@Composable
internal fun SystemLine(line: RoomLine.System) {
    Text(roomNoteText(line.note), modifier = Modifier.fillMaxWidth(), style = Theme[typography][caption], color = Theme[colors][textTertiary])
}

/** Whether a line has text worth a Copy button. */
internal fun copyable(text: String): Boolean = text.isNotBlank()

/** What a screen reader hears for a line's Copy: whose message it copies, the user's when [speaker] is null. */
internal fun copyLabel(speaker: String?): Words =
    if (speaker == null) words(Res.string.rooms_copy_your_message) else words(Res.string.rooms_copy_their_message, speaker)

/** [note] in the app's language; the gateway's own reasons and names stay as it wrote them. */
@Composable
internal fun roomNoteText(note: RoomNote): String {
    val someone = stringResource(Res.string.rooms_note_member)
    return when (note) {
        is RoomNote.TurnFailed -> stringResource(
            Res.string.rooms_note_turn_failed,
            note.member ?: someone,
            note.error ?: stringResource(Res.string.rooms_note_unknown_error),
        )
        is RoomNote.TurnStopped -> note.reason
            ?.let { stringResource(Res.string.rooms_note_turn_stopped_reason, it) }
            ?: stringResource(Res.string.rooms_note_turn_stopped)
        is RoomNote.Passed -> stringResource(Res.string.rooms_note_passed, note.member ?: someone)
        RoomNote.StopRequested -> stringResource(Res.string.rooms_note_stop_requested)
        is RoomNote.Renamed -> stringResource(Res.string.rooms_note_renamed, note.name)
        is RoomsBotsNote -> roomsBotsNoteText(note)
    }
}

/** A speaker's world beside its name. */
private val SPEAKER = 24.dp

/** The most the user's words grow to at large text, where a question would else fill the screen. */
private val PROMPT_MOST = 36.dp
