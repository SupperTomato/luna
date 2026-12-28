package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.voice.AudioApi
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.core.voice.SpokenAudio
import dev.hermeskotlin.core.voice.VoiceActivity
import dev.hermeskotlin.core.voice.VoiceNote
import dev.hermeskotlin.core.voice.VoiceNotesInbox
import dev.hermeskotlin.core.voice.VoicePrompt
import dev.hermeskotlin.core.voice.VoiceRecorder
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Inbox
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.NotebookPen
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.chat.Dictation3Nav
import dev.hermeskotlin.ui.chat.dictation3Clock
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.hasVoice
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.Listening2
import dev.hermeskotlin.ui.voice.dictation3WavMillis
import dev.hermeskotlin.ui.voice.rememberMicrophonePermission
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The app's object of type [T] from Koin; null without one (a test, a preview). */
internal inline fun <reified T : Any> dictation3Koin(): T? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<T>() }.getOrNull()

/**
 * Settings › Voice › Notes inbox: spoken and typed notes captured now, put together into one prompt later and run in a
 * new chat. [gateway] writes down a recorded note's words when asked; nothing leaves the device otherwise.
 */
@Composable
internal fun Dictation3NotesRow(inbox: VoiceNotesInbox, gateway: String?) {
    val gatewayUrl = remember(gateway) { gateway?.let(GatewayUrl::parseOrNull) }
    LaunchedEffect(inbox) { inbox.load() }
    val notes by inbox.notes.collectAsState()
    var open by remember { mutableStateOf(false) }
    NavRow(
        stringResource(Res.string.dict3_notes_title),
        if (notes.isEmpty()) stringResource(Res.string.dict3_notes_detail) else pluralStringResource(Res.plurals.dict3_notes_count, notes.size, notes.size),
        Glyphs.Inbox,
        onClick = { open = true },
    )
    if (open) Dictation3NotesPage(inbox, gatewayUrl, onDismiss = { open = false })
}

/**
 * The notes as a ledger, newest first, with the saved prompts under them and the place to write or record one at the foot.
 * A tap picks a note; what is picked becomes one prompt, on a page of its own over this one.
 */
@Composable
private fun Dictation3NotesPage(inbox: VoiceNotesInbox, gatewayUrl: GatewayUrl?, onDismiss: () -> Unit) {
    val notes by inbox.notes.collectAsState()
    val prompts by inbox.prompts.collectAsState()
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var building by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    val draft = rememberTextFieldState()
    val typed = rememberTextFieldState()
    val player = remember { dictation3Koin<SpeechPlayer>() }
    var playing by remember { mutableStateOf<Pair<String, Job>?>(null) }
    var writing by remember { mutableStateOf(emptySet<String>()) }
    var failed by remember { mutableStateOf(emptySet<String>()) }
    fun play(note: VoiceNote) {
        playing?.second?.cancel()
        if (playing?.first == note.id) {
            playing = null
            return
        }
        val speaker = player ?: return
        val job = scope.launch {
            try {
                val audio = inbox.audio(note.id) ?: return@launch
                speaker.play(SpokenAudio(audio, note.mimeType ?: "audio/wav"))
            } finally {
                if (playing?.first == note.id) playing = null
            }
        }
        playing = note.id to job
    }
    fun writeDown(note: VoiceNote) {
        val gateway = gatewayUrl ?: return
        val audio = dictation3Koin<AudioApi>() ?: return
        writing = writing + note.id
        failed = failed - note.id
        scope.launch {
            val bytes = inbox.audio(note.id)
            val result = bytes?.let { audio.transcribe(gateway, it, note.mimeType ?: "audio/wav", null) }
            val words = (result as? ApiResult.Success)?.value?.trim()
            if (words != null) {
                val prefs = dictation3Koin<SettingsStore>()?.settings?.value
                inbox.setText(note.id, if (prefs != null) Listening2.finish(words, prefs) else words, transcribed = true)
            } else {
                failed = failed + note.id
            }
            writing = writing - note.id
        }
    }
    // The picked notes go under what the prompt already has.
    fun build() {
        val added = VoiceNotesInbox.compose(notes.filter { it.id in selected })
        val before = draft.text.toString().trimEnd()
        if (added.isNotEmpty()) draft.setTextAndPlaceCursorAtEnd(if (before.isEmpty()) added else "$before\n\n$added")
        selected = emptySet()
        preview = false
        building = true
    }
    val kept = prompts.any { it.id == editing && it.text == draft.text.toString().trim() }
    DevicePageDialog(
        title = stringResource(if (building) Res.string.dict3_builder_title else Res.string.dict3_notes_title),
        onBack = { if (building) building = false else onDismiss() },
        state = when {
            building -> stringResource(if (kept) Res.string.moon_device_prompt_saved else Res.string.moon_device_prompt_short)
            notes.isEmpty() -> null
            else -> pluralStringResource(Res.plurals.moon_device_notes_state, notes.size, notes.size)
        },
        actions = {
            if (building) {
                IconButton(
                    if (preview) Glyphs.Pencil else Glyphs.Eye,
                    stringResource(if (preview) Res.string.dict3_builder_edit else Res.string.dict3_builder_preview),
                    onClick = { preview = !preview },
                )
            } else {
                if (selected.isNotEmpty()) {
                    IconButton(
                        Glyphs.Trash2,
                        stringResource(Res.string.dict3_notes_delete_selected),
                        onClick = {
                            val gone = selected
                            selected = emptySet()
                            scope.launch { inbox.delete(gone) }
                        },
                    )
                }
                IconButton(Glyphs.NotebookPen, stringResource(Res.string.dict3_builder_open), onClick = { build() })
            }
        },
    ) {
        if (building) {
            PromptBuilder(
                draft = draft,
                preview = preview,
                kept = kept,
                onSave = { scope.launch { editing = inbox.savePrompt(draft.text.toString(), editing)?.id } },
                onRun = {
                    val text = draft.text.toString().trim()
                    if (text.isNotEmpty() && Dictation3Nav.runInNewChat(text)) onDismiss()
                },
            )
        } else {
            Column(Modifier.fillMaxSize()) {
                if (notes.isEmpty() && prompts.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        EmptyState(Glyphs.Inbox, stringResource(Res.string.moon_device_notes_none), stringResource(Res.string.moon_device_notes_empty))
                    }
                } else {
                    FadingColumn(
                        Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(start = PageCardSide, end = PageCardSide, top = 6.dp, bottom = 16.dp),
                    ) {
                        if (notes.isEmpty()) item { DeviceNote(stringResource(Res.string.moon_device_notes_empty)) }
                        items(notes, key = { it.id }) { note ->
                            NoteEntry(
                                note = note,
                                picked = note.id in selected,
                                playing = playing?.first == note.id,
                                writing = note.id in writing,
                                failed = note.id in failed,
                                canWriteDown = gatewayUrl != null,
                                onPick = { selected = if (note.id in selected) selected - note.id else selected + note.id },
                                onPlay = { play(note) },
                                onWriteDown = { writeDown(note) },
                                onDelete = {
                                    selected = selected - note.id
                                    scope.launch { inbox.delete(listOf(note.id)) }
                                },
                            )
                        }
                        if (prompts.isNotEmpty()) {
                            item { Box(Modifier.padding(top = 26.dp, bottom = 4.dp)) { LunaGroupLabel(stringResource(Res.string.dict3_prompts_saved)) } }
                            items(prompts, key = { "p-" + it.id }) { saved ->
                                SavedPromptEntry(
                                    saved,
                                    onOpen = {
                                        draft.setTextAndPlaceCursorAtEnd(saved.text)
                                        editing = saved.id
                                        preview = false
                                        building = true
                                    },
                                    onDelete = { scope.launch { inbox.deletePrompt(saved.id) } },
                                )
                            }
                        }
                    }
                }
                Column(
                    Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (selected.isNotEmpty()) {
                        Button(
                            pluralStringResource(Res.plurals.dict3_notes_add_to_prompt, selected.size, selected.size),
                            onClick = { build() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    NoteCapture(
                        typed = typed,
                        onAdd = {
                            val text = typed.text.toString()
                            typed.clearText()
                            scope.launch { inbox.addText(text) }
                        },
                        onRecorded = { bytes, mime -> scope.launch { inbox.addRecording(bytes, mime, dictation3WavMillis(bytes)) } },
                    )
                }
            }
        }
    }
}

/** Where a note is typed, or recorded with the mic at its end: a tap starts, Stop keeps what was said. */
@Composable
private fun NoteCapture(typed: TextFieldState, onAdd: () -> Unit, onRecorded: (ByteArray, String) -> Unit) {
    val recorder = remember { dictation3Koin<VoiceRecorder>() }
    val microphone = rememberMicrophonePermission()
    val scope = rememberCoroutineScope()
    var recording by remember { mutableStateOf<Job?>(null) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(0L) }
    // Why the last recording didn't come about.
    var trouble by remember { mutableStateOf<StringResource?>(null) }
    LaunchedEffect(recording) {
        while (recording != null) {
            now = Clock.System.now().toEpochMilliseconds()
            delay(250)
        }
    }
    fun record(mic: VoiceRecorder) = microphone.withMicrophone(onDenied = { trouble = Res.string.moon_device_teach_mic }) {
        trouble = null
        startedAt = Clock.System.now().toEpochMilliseconds()
        recording = scope.launch {
            try {
                val heard = mic.record(VoiceActivity(silenceMs = NOTE_MAX_MS, idleMs = 0, maxMs = NOTE_MAX_MS))
                if (heard.bytes.isNotEmpty()) onRecorded(heard.bytes, heard.mimeType)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                trouble = Res.string.dict3_memo_failed
            } finally {
                recording = null
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        trouble?.let { Text(stringResource(it), style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
        if (recording != null) {
            Beside(
                start = { StatusDot(Status.Working, stringResource(Res.string.moon_device_note_recording, dictation3Clock((now - startedAt).coerceAtLeast(0)))) },
                end = { Button(stringResource(Res.string.listen4_capture_stop), onClick = { recorder?.finish() }, leadingIcon = Glyphs.Square) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            )
        } else {
            val recordKey: (@Composable () -> Unit)? = if (recorder == null || !hasVoice) null else ({
                IconButton(Glyphs.Mic, stringResource(Res.string.dict3_notes_record), onClick = { record(recorder) })
            })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                TextField(
                    typed,
                    Modifier.weight(1f),
                    placeholder = stringResource(Res.string.dict3_notes_write),
                    singleLine = false,
                    maxLines = 6,
                    trailing = recordKey,
                )
                if (typed.text.isNotBlank()) {
                    IconButton(
                        Glyphs.Plus,
                        stringResource(Res.string.dict3_notes_add),
                        onClick = onAdd,
                        modifier = Modifier.padding(bottom = 2.dp),
                        tint = Theme[colors][onAccent],
                        containerColor = Theme[colors][accent],
                    )
                }
            }
        }
    }
}

/** One note, whole once it is [picked]. A recording can be played, and written down by the gateway when asked. */
@Composable
private fun NoteEntry(
    note: VoiceNote,
    picked: Boolean,
    playing: Boolean,
    writing: Boolean,
    failed: Boolean,
    canWriteDown: Boolean,
    onPick: () -> Unit,
    onPlay: () -> Unit,
    onWriteDown: () -> Unit,
    onDelete: () -> Unit,
) {
    DeviceEntry(
        ledgerTime(note.createdAt / 1000.0),
        Modifier
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .toggleable(value = picked, role = Role.Checkbox, onValueChange = { onPick() }),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(LunaMarkGap)) {
            if (note.text.isNotBlank()) {
                Text(
                    note.text,
                    Modifier.weight(1f),
                    style = Theme[typography][body],
                    color = Theme[colors][text],
                    maxLines = if (picked) Int.MAX_VALUE else 8,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    stringResource(if (note.pending) Res.string.dict3_notes_pending else Res.string.listen2_clip_no_words),
                    Modifier.weight(1f),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textTertiary],
                )
            }
            PhaseMark(if (picked) 1f else 0f, Modifier.padding(top = 3.dp), size = 18.dp)
        }
        if (note.pending && canWriteDown) DeviceLineKey(stringResource(Res.string.dict3_notes_write_down), onWriteDown, loading = writing)
        val words = when {
            failed -> stringResource(Res.string.dict3_memo_words_failed)
            note.audio -> stringResource(Res.string.moon_device_note_recorded, dictation3Clock(note.millis))
            else -> stringResource(Res.string.moon_device_note_typed)
        }
        DeviceEntryFoot(words, alert = failed) {
            if (note.audio) RecordingKey(playing, stringResource(Res.string.dict3_memo_play), onPlay)
            DeviceMore(entryName(note.text.ifBlank { words })) { close ->
                MenuAction(stringResource(Res.string.dict3_notes_delete), Glyphs.Trash2, destructive = true, onClick = { close(); onDelete() })
            }
        }
    }
}

/** A prompt saved in the builder: a tap opens it there again. */
@Composable
private fun SavedPromptEntry(saved: VoicePrompt, onOpen: () -> Unit, onDelete: () -> Unit) {
    DeviceEntry(
        ledgerTime(saved.createdAt / 1000.0),
        Modifier.clip(RoundedCornerShape(Theme[radii][radiusMedium])).handCursor().clickable(role = Role.Button, onClick = onOpen),
    ) {
        Row {
            Text(saved.text, Modifier.weight(1f), style = Theme[typography][body], color = Theme[colors][text], maxLines = 4, overflow = TextOverflow.Ellipsis)
            // Level with the first line, its glyph on the margin.
            Box(Modifier.offset(x = LunaRowInset, y = (24.dp - MinTouchTarget) / 2)) {
                DeviceMore(entryName(saved.text)) { close ->
                    MenuAction(stringResource(Res.string.dict3_notes_delete), Glyphs.Trash2, destructive = true, onClick = { close(); onDelete() })
                }
            }
        }
    }
}

/** The notes put together into one prompt: to change, to read as it will go ([preview]), to save, or to open in a new chat. */
@Composable
private fun PromptBuilder(draft: TextFieldState, preview: Boolean, kept: Boolean, onSave: () -> Unit, onRun: () -> Unit) {
    val written = draft.text.isNotBlank()
    Column(Modifier.fillMaxSize().padding(horizontal = PageGutter)) {
        if (preview) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScrollWithBar().padding(top = 6.dp, bottom = 16.dp)) {
                Text(draft.text.toString().trim(), style = Theme[typography][prompt], color = Theme[colors][text])
            }
        } else {
            TextField(draft, Modifier.fillMaxWidth().weight(1f), placeholder = stringResource(Res.string.dict3_builder_placeholder), singleLine = false)
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(stringResource(Res.string.dict3_builder_run), onClick = onRun, modifier = Modifier.fillMaxWidth(), enabled = written)
            Button(
                stringResource(Res.string.dict3_builder_save),
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
                variant = ButtonVariant.Secondary,
                enabled = written && !kept,
            )
        }
    }
}

/** The longest note recording: five minutes. */
private const val NOTE_MAX_MS = 300_000L
