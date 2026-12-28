package dev.hermeskotlin.ui.entry3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.entry3.Entry3TaskerEvent
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Workflow
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.ui.automation.AutomationThemed
import dev.hermeskotlin.ui.automation.EntryFieldSide
import dev.hermeskotlin.ui.automation.EntryNote
import dev.hermeskotlin.ui.automation.EntryNotice
import dev.hermeskotlin.ui.automation.EntryPage
import dev.hermeskotlin.ui.chat.AttachmentPicker
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * The home-screen widget's Camera and Photos (R3-2-7): a new chat opens, and once it's on screen its camera or photo
 * picker opens, as the composer's own buttons do. Only a chat screen shown after the tap takes the request, so the chat
 * that was open before never opens the camera; a request no screen took within a few seconds is dropped.
 */
object Entry3WidgetAttach {
    enum class Kind { Camera, Photos }

    data class Request(val kind: Kind, val atMs: Long)

    val pending = MutableStateFlow<Request?>(null)

    fun ask(kind: Kind) {
        pending.value = Request(kind, now())
    }

    internal fun now(): Long = Clock.System.now().toEpochMilliseconds()

    /** Whether a screen composed at [composedAtMs] takes [request] at [nowMs]. */
    fun takes(request: Request, composedAtMs: Long, nowMs: Long): Boolean =
        composedAtMs >= request.atMs - SLACK_MS && nowMs - request.atMs <= WAIT_MS

    private const val SLACK_MS = 50L
    private const val WAIT_MS = 8_000L
}

/** In the chat screen, beside its attachment picker: takes a widget's Camera or Photos for a new chat shown after the tap. */
@Composable
fun Entry3WidgetAttachEffect(picker: AttachmentPicker, newChat: Boolean, nonce: Any?) {
    if (!newChat) return
    val composedAt = remember(nonce) { Entry3WidgetAttach.now() }
    val current by rememberUpdatedState(picker)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(nonce, lifecycle) {
        // Resumed first: the camera app started before the activity is in front gets lost on some phones.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            Entry3WidgetAttach.pending.filterNotNull().collect { request ->
                if (!Entry3WidgetAttach.takes(request, composedAt, Entry3WidgetAttach.now())) {
                    if (Entry3WidgetAttach.now() - request.atMs > 8_000L) Entry3WidgetAttach.pending.compareAndSet(request, null)
                    return@collect
                }
                if (!Entry3WidgetAttach.pending.compareAndSet(request, null)) return@collect
                delay(OPEN_DELAY_MS)
                when (request.kind) {
                    Entry3WidgetAttach.Kind.Camera -> current.takePhoto()
                    Entry3WidgetAttach.Kind.Photos -> current.pickPhotos()
                }
            }
        }
    }
}

private const val OPEN_DELAY_MS = 350L

/** A Tasker event's settings, as the host stores them: which event, and a chat (id or title) to listen to, blank for any. */
data class Entry3TaskerEventForm(val event: Entry3TaskerEvent = Entry3TaskerEvent.ReplyFinished, val chat: String = "")

/** Round 3's own windows (picture-in-picture, the floating chat) in the app's theme. */
@Composable
fun Entry3Themed(content: @Composable () -> Unit) = AutomationThemed(content)

/** The Tasker event's settings screen (Tasker's ACTION_EDIT_EVENT), in the app's theme. */
@Composable
fun Entry3TaskerEventScreen(on: Boolean, initial: Entry3TaskerEventForm, onSave: (Entry3TaskerEventForm) -> Unit, onCancel: () -> Unit) {
    AutomationThemed { Entry3TaskerEventContent(on, initial, onSave, onCancel) }
}

/** [Entry3TaskerEventScreen] inside a theme already given: what the profile waits for, one of a few, and in which chat. */
@Composable
internal fun Entry3TaskerEventContent(on: Boolean, initial: Entry3TaskerEventForm, onSave: (Entry3TaskerEventForm) -> Unit, onCancel: () -> Unit) {
    val title = stringResource(Res.string.ea3_tasker_title)
    if (!on) return EntryNotice(title, stringResource(Res.string.ea3_tasker_off), Glyphs.Workflow, onCancel)
    var event by remember { mutableStateOf(initial.event) }
    val chat = rememberTextFieldState(initial.chat)
    EntryPage(
        title = title,
        subtitle = stringResource(Res.string.ea3_tasker_pick),
        save = stringResource(Res.string.ea3_tasker_save),
        onSave = { onSave(Entry3TaskerEventForm(event, chat.text.toString().trim())) },
        onBack = onCancel,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = PageCardSide).selectableGroup()) {
            Entry3TaskerEvent.entries.forEach { choice -> EventChoice(stringResource(choice.words()), chosen = choice == event) { event = choice } }
        }
        TextField(
            chat,
            Modifier.fillMaxWidth().padding(start = EntryFieldSide, end = EntryFieldSide, top = 24.dp),
            label = stringResource(Res.string.ea3_tasker_chat),
            placeholder = stringResource(Res.string.ea3_tasker_chat_any),
        )
        EntryNote(stringResource(Res.string.ea3_tasker_vars))
    }
}

private fun Entry3TaskerEvent.words(): StringResource = when (this) {
    Entry3TaskerEvent.ReplyFinished -> Res.string.moon_assist_event_finished
    Entry3TaskerEvent.ReplyFailed -> Res.string.moon_assist_event_failed
    Entry3TaskerEvent.NeedsYou -> Res.string.moon_assist_event_needs_you
    Entry3TaskerEvent.JobReport -> Res.string.moon_assist_event_job_report
    Entry3TaskerEvent.JobFailed -> Res.string.moon_assist_event_job_failed
    Entry3TaskerEvent.Any -> Res.string.moon_assist_event_any
}

/** One of several, of which one is picked: its moon is full. */
@Composable
private fun EventChoice(words: String, chosen: Boolean, onChoose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onChoose)
            .heightIn(min = 52.dp)
            .padding(horizontal = PageGutter - PageCardSide, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(words, style = lunaRowWords, color = Theme[colors][textColor], modifier = Modifier.weight(1f))
        PhaseMark(if (chosen) 1f else 0f, size = 18.dp, tone = if (chosen) PhaseTone.Lit else PhaseTone.Quiet)
    }
}
