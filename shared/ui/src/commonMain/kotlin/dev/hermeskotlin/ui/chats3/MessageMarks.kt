package dev.hermeskotlin.ui.chats3

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.hermeskotlin.designsystem.icons.Bookmark
import dev.hermeskotlin.designsystem.icons.BookmarkMinus
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.PinOff
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chats3.PinnedMessage
import dev.hermeskotlin.core.chats3.PinnedMessagesStore
import dev.hermeskotlin.core.chats3.SavedMessagesStore
import dev.hermeskotlin.core.chats3.chatPinKey
import dev.hermeskotlin.core.chats3.pinnableText
import dev.hermeskotlin.core.chats3.resolvePins
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.chat.READING_WIDTH
import dev.hermeskotlin.ui.chatnav4.overTranscript
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Saving and pinning the open chat's messages ([SavedMessagesStore], [PinnedMessagesStore]). Only a stored chat's: a
 * new one has nothing to find them again by until its first message is sent.
 */
@Stable
class Chats3MessageMarks internal constructor(
    val gateway: String,
    val profile: String?,
    val sessionId: String,
    val chatTitle: String?,
    internal val saved: SavedMessagesStore,
    internal val pins: PinnedMessagesStore,
    private val scope: CoroutineScope,
) {
    val pinKey: String get() = chatPinKey(gateway, profile, sessionId)

    fun toggleSaved(message: ChatMessage) {
        val text = pinnableText(message) ?: return
        scope.launch {
            if (saved.isSaved(gateway, sessionId, message.key)) saved.unsave(gateway, sessionId, message.key)
            else saved.save(gateway, profile, sessionId, chatTitle, message.key, if (message is ChatMessage.User) "user" else "assistant", text)
        }
    }

    fun togglePinned(message: ChatMessage) {
        scope.launch { pins.toggle(pinKey, message) }
    }

    fun unpin(pin: PinnedMessage) {
        scope.launch { pins.unpin(pinKey, pin) }
    }
}

val LocalChats3MessageMarks = staticCompositionLocalOf<Chats3MessageMarks?> { null }

/** The marks for the open chat; null for a new chat, or where the stores aren't there (previews, tests). */
@Composable
fun rememberChats3MessageMarks(gateway: String, profile: String?, sessionId: String?, chatTitle: String?): Chats3MessageMarks? {
    val scope = rememberCoroutineScope()
    val stores = remember {
        val koin = runCatching { KoinPlatform.getKoinOrNull() }.getOrNull()
        val saved = koin?.getOrNull<SavedMessagesStore>()
        val pins = koin?.getOrNull<PinnedMessagesStore>()
        if (saved != null && pins != null) saved to pins else null
    } ?: return null
    if (sessionId == null) return null
    return remember(gateway, profile, sessionId, chatTitle, stores) {
        scope.launch {
            stores.first.load()
            stores.second.load()
        }
        Chats3MessageMarks(gateway, profile, sessionId, chatTitle, stores.first, stores.second, scope)
    }
}

/** The Save and Pin rows of [message]'s menu: its More menu under a reply, its long-press menu on a prompt. */
@Composable
internal fun chats3MessageItems(message: ChatMessage): List<RowMenuItem> {
    val marks = LocalChats3MessageMarks.current ?: return emptyList()
    if (pinnableText(message) == null) return emptyList()
    val saved by marks.saved.saved.collectAsState()
    val pins by marks.pins.pins.collectAsState()
    val isSaved = saved.any { it.gateway == marks.gateway && it.sessionId == marks.sessionId && it.messageKey == message.key }
    val isPinned = resolvePins(pins[marks.pinKey].orEmpty(), listOf(message)).any { it.second != null }
    val saveLabel = stringResource(if (isSaved) Res.string.chats3_unsave_message else Res.string.chats3_save_message)
    val pinLabel = stringResource(if (isPinned) Res.string.chats3_unpin_message else Res.string.chats3_pin_message)
    return listOf(
        RowMenuItem(saveLabel, if (isSaved) Glyphs.BookmarkMinus else Glyphs.Bookmark) { marks.toggleSaved(message) },
        RowMenuItem(pinLabel, if (isPinned) Glyphs.PinOff else Glyphs.Pin) { marks.togglePinned(message) },
    )
}

private val NoPins = MutableStateFlow<Map<String, List<PinnedMessage>>>(emptyMap())

/** The open chat's pins, oldest first; none for a new chat. */
@Composable
private fun openChatPins(): List<PinnedMessage> {
    val marks = LocalChats3MessageMarks.current
    val all by (marks?.pins?.pins ?: NoPins).collectAsState()
    return marks?.let { all[it.pinKey] }.orEmpty()
}

/** How much of the transcript's top [Chats3PinnedStrip] takes while it is folded; what else stands up there goes under it. */
@Composable
internal fun chats3PinnedHeight(): Dp = if (openChatPins().isEmpty()) 0.dp else MinTouchTarget

/**
 * The open chat's pinned messages, in a line over the top of the transcript: the first one's words while it is folded, and
 * unfolded each of them, the last pinned first, to jump to. A pin whose message isn't loaded (an older page) says so.
 */
@Composable
fun Chats3PinnedStrip(messages: List<ChatMessage>, listState: LazyListState, modifier: Modifier = Modifier, onJump: () -> Unit) {
    val marks = LocalChats3MessageMarks.current
    val pins = openChatPins()
    if (marks == null || pins.isEmpty()) return
    val resolved = remember(pins, messages) { resolvePins(pins, messages) }
    var open by rememberSaveable(marks.pinKey) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val folded = stringResource(if (open) Res.string.sessions_expanded else Res.string.sessions_collapsed)
    val light = rememberHoverIndication(Theme[colors][text])
    Column(
        modifier
            // Unfolded it reaches over the lines that stand under it while it's folded.
            .zIndex(1f)
            .widthIn(max = READING_WIDTH)
            .fillMaxWidth()
            .overTranscript()
            .then(if (lunaMotionAllowed()) Modifier.animateContentSize() else Modifier),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = MinTouchTarget)
                .handCursor()
                .clickable(null, light, role = Role.Button) { open = !open }
                .semantics { stateDescription = folded }
                .padding(horizontal = PageGutter),
            horizontalArrangement = Arrangement.spacedBy(PIN_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(Glyphs.Pin, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(PIN_MARK))
            Text(
                if (open) stringResource(Res.string.sessions_section_pinned) else resolved.first().first.opening,
                style = Theme[typography][if (open) section else label],
                color = Theme[colors][textSecondary],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val count = if (open) "${pins.size}" else "+${pins.size - 1}"
            if (open || pins.size > 1) Text(count, style = Theme[typography][caption], color = Theme[colors][textTertiary])
            UnstyledIcon(if (open) Glyphs.ChevronUp else Glyphs.ChevronDown, contentDescription = stringResource(Res.string.chats3_pinned_toggle), tint = Theme[colors][textTertiary], modifier = Modifier.size(PIN_MARK))
        }
        if (open) Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScrollWithBar()) {
            resolved.asReversed().forEach { (pin, index) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MinTouchTarget)
                        .handCursor(index != null)
                        .clickable(null, light, enabled = index != null, role = Role.Button) {
                            onJump()
                            open = false
                            scope.launch { listState.animateScrollToItem(index ?: return@launch) }
                        }
                        // Under the words of the line above; the key's glyph under its chevron.
                        .padding(start = PageGutter + PIN_MARK + PIN_GAP, end = PageGutter - 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(pin.opening, style = Theme[typography][bodySmall], color = Theme[colors][if (index != null) text else textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (index == null) Text(stringResource(Res.string.chats3_pinned_not_loaded), style = Theme[typography][caption], color = Theme[colors][textTertiary])
                    }
                    IconButton(Glyphs.PinOff, contentDescription = stringResource(Res.string.chats3_unpin_message), onClick = { marks.unpin(pin) }, iconSize = PIN_MARK)
                }
            }
        }
    }
}

private val PIN_MARK = 16.dp
private val PIN_GAP = 10.dp
