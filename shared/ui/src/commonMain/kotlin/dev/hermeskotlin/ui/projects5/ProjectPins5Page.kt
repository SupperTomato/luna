package dev.hermeskotlin.ui.projects5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects5.PROJECT_PINS_NOTE_BUDGET
import dev.hermeskotlin.core.projects5.ProjectPin5
import dev.hermeskotlin.core.projects5.ProjectPinboard5
import dev.hermeskotlin.core.projects5.ProjectPinboards5
import dev.hermeskotlin.core.projects5.ProjectPinsRead5
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetTiles
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.designsystem.icons.Paperclip
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.PinOff
import dev.hermeskotlin.designsystem.icons.StickyNote
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.files.rememberFilesUploadPicker
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.sessions.NameField
import dev.hermeskotlin.ui.sessions.PlaceRow
import dev.hermeskotlin.ui.sessions.SheetHairline
import dev.hermeskotlin.ui.sessions.SheetKeys
import dev.hermeskotlin.ui.sessions.SheetNote
import dev.hermeskotlin.ui.sessions.WorldHead
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** A project's pinboard asked to be shown: where it is, and the project's name. */
data class Projects5PinsRequest(val gateway: GatewayUrl, val profile: String?, val folder: String, val label: String)

/** The pinboard asked for; shown by [Projects5PinsHost], which outlives the project's options sheet. */
object Projects5PinsRequests {
    val open = MutableStateFlow<Projects5PinsRequest?>(null)
}

internal fun projects5Boards(): ProjectPinboards5? =
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ProjectPinboards5>() }.getOrNull()

/** "Pinned" in a project's options, with how many pins it holds as last read; only for a project with a folder. */
@Composable
internal fun Projects5PinnedAction(gateway: GatewayUrl, profile: String?, project: Project, dismiss: () -> Unit) {
    val path = project.path ?: return
    if (project.isNoProject) return
    val boards = remember { projects5Boards() } ?: return
    val all by boards.boards.collectAsState()
    val count = all[ProjectPinboards5.boardKey(gateway, path)]?.pins?.size ?: 0
    val label = if (count > 0) stringResource(Res.string.projects5_pins_menu_count, count) else stringResource(Res.string.projects5_pins_menu)
    SheetAction(label, Glyphs.Pin, {
        dismiss()
        Projects5PinsRequests.open.value = Projects5PinsRequest(gateway, profile, path, project.label)
    })
}

/** Shows the pinboard when one is asked for ([Projects5PinsRequests]); drawn once, by the chat's frame. */
@Composable
fun Projects5PinsHost() {
    val asked by Projects5PinsRequests.open.collectAsState()
    // The board last asked for stays on the sheet while it slides out.
    var last by remember { mutableStateOf(asked) }
    if (asked != null) last = asked
    val request = last ?: return
    val boards = remember { projects5Boards() } ?: return
    ProjectPinsSheet(request, boards, onDismiss = { Projects5PinsRequests.open.value = null }, visible = asked != null)
}

/** What the board's editor is changing: a new pin of [kind], or the [pin] opened. */
internal data class PinDraft(val kind: String, val pin: ProjectPin5? = null)

/** How the board's read went, for the page. */
internal sealed interface PinsShown {
    data object Loading : PinsShown
    data object Unsupported : PinsShown
    data class Failed(val message: String) : PinsShown
    data class Shown(val board: ProjectPinboard5) : PinsShown
}

/**
 * What is pinned in a project, as its folder has it: what can be pinned, side by side, then the pins. A tap on one opens it
 * on the same sheet, to be changed or unpinned.
 */
@Composable
internal fun ProjectPinsSheet(request: Projects5PinsRequest, boards: ProjectPinboards5, onDismiss: () -> Unit, visible: Boolean = true) {
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var shown by remember(request) { mutableStateOf<PinsShown>(boards.cached(request.gateway, request.folder)?.let { PinsShown.Shown(it) } ?: PinsShown.Loading) }
    var draft by remember(request) { mutableStateOf<PinDraft?>(null) }
    var saving by remember { mutableStateOf(false) }
    var problem by remember(request) { mutableStateOf<String?>(null) }
    LaunchedEffect(request, reload, visible) {
        if (!visible) return@LaunchedEffect
        shown = when (val read = boards.load(request.gateway, request.profile, request.folder)) {
            is ProjectPinsRead5.Board -> PinsShown.Shown(read.board)
            ProjectPinsRead5.Unsupported -> PinsShown.Unsupported
            is ProjectPinsRead5.Failed -> PinsShown.Failed(read.message)
        }
    }
    // Put away while the gateway is asked: it comes up again only if there is something to put right.
    var away by remember(request) { mutableStateOf(false) }
    // The same board opened again begins with its pins, not with what was being written last time.
    LaunchedEffect(visible) {
        away = false
        if (visible) {
            draft = null
            problem = null
        }
    }
    val all by boards.boards.collectAsState()
    // Changes made here show at once, from the board as saved.
    val board = all[ProjectPinboards5.boardKey(request.gateway, request.folder)]
    val title = remember { TextFieldState() }
    val body = remember { TextFieldState() }
    val line = remember { TextFieldState() }
    val change: (suspend () -> String?) -> Unit = { ask ->
        saving = true
        problem = null
        scope.launch {
            problem = ask()
            if (problem == null) draft = null
            saving = false
        }
    }
    val picker = rememberFilesUploadPicker(
        onPicked = { picked ->
            change {
                var failed: String? = null
                picked.forEach { file -> boards.addFile(request.gateway, request.profile, request.folder, file)?.let { failed = it } }
                failed
            }
        },
        onError = { problem = it },
    )
    val open: (PinDraft) -> Unit = { next ->
        if (!saving) {
            val pin = next.pin
            title.setTextAndPlaceCursorAtEnd(pin?.title.orEmpty())
            body.setTextAndPlaceCursorAtEnd(if (pin?.kind == ProjectPin5.LINK) pin.url.orEmpty() else pin?.text.orEmpty())
            line.setTextAndPlaceCursorAtEnd(pin?.line.orEmpty())
            problem = null
            draft = next
        }
    }
    LaunchedEffect(saving) {
        if (saving || !away) return@LaunchedEffect
        if (problem == null) onDismiss() else away = false
    }
    val editing = draft
    val back: () -> Unit = { if (!saving) draft = null }
    BottomSheet(
        visible = visible && !away,
        onDismiss = { if (saving) away = true else onDismiss() },
        onEscape = if (editing != null) back else null,
    ) {
        if (editing != null) {
            if (!isDesktop) PlatformBackHandler(enabled = visible && !away) { back() }
            PinPage(
                editing, title, body, line, saving, problem,
                onBack = back,
                onRemove = { pin -> change { boards.remove(request.gateway, request.profile, request.folder, pin.id) } },
                onSave = {
                    val words = title.text.toString()
                    val said = body.text.toString()
                    val about = line.text.toString()
                    change {
                        when {
                            editing.pin != null -> boards.edit(request.gateway, request.profile, request.folder, editing.pin.id, words, said, about)
                            editing.kind == ProjectPin5.NOTE -> boards.addNote(request.gateway, request.profile, request.folder, words, said)
                            else -> boards.addLink(request.gateway, request.profile, request.folder, words, said, about)
                        }
                    }
                },
            )
            return@BottomSheet
        }
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            WorldHead(stringResource(Res.string.projects5_pins_title, request.label), request.folder, seed = request.label)
            val now = shown
            val pins = (board ?: (now as? PinsShown.Shown)?.board)?.pins
            when (now) {
                PinsShown.Loading -> if (pins == null) LunaSheetSkeleton(rows = 3)
                PinsShown.Unsupported -> SheetNote(stringResource(Res.string.projects5_pins_unsupported))
                is PinsShown.Failed -> {
                    SheetNote(stringResource(Res.string.projects5_pins_failed, now.message), wrong = true)
                    Button(stringResource(Res.string.projects5_try_again), onClick = { reload++ }, modifier = Modifier.padding(start = SheetGutter, bottom = 10.dp), variant = ButtonVariant.Secondary)
                }
                is PinsShown.Shown -> Unit
            }
            if (pins != null && now !is PinsShown.Unsupported) {
                SheetTiles {
                    SheetAction(stringResource(Res.string.projects5_pin_note), Glyphs.StickyNote, onClick = { open(PinDraft(ProjectPin5.NOTE)) })
                    SheetAction(stringResource(Res.string.projects5_pin_link), Glyphs.Link, onClick = { open(PinDraft(ProjectPin5.LINK)) })
                    SheetAction(stringResource(Res.string.projects5_pin_file), Glyphs.Paperclip, onClick = { if (!saving) picker.pick() })
                }
                if (saving) StatusDot(Status.Working, stringResource(Res.string.moon_lists_saving), Modifier.padding(horizontal = SheetGutter, vertical = 10.dp))
                problem?.let { SheetNote(it, wrong = true) }
                if (pins.isEmpty()) SheetNote(stringResource(Res.string.projects5_pins_empty)) else pins.forEach { pin -> PinRow(pin) { open(PinDraft(pin.kind, pin)) } }
                SheetNote(stringResource(Res.string.projects5_pins_detail, PROJECT_PINS_NOTE_BUDGET))
            }
        }
    }
}

/** A pin: its kind's mark, its title and what it says. */
@Composable
private fun PinRow(pin: ProjectPin5, onOpen: () -> Unit) = PlaceRow(
    name = pin.shownTitle,
    path = null,
    detail = pin.subtitle,
    onClick = onOpen,
    onClickLabel = stringResource(Res.string.projects5_pin_edit),
) {
    TintedIcon(
        when (pin.kind) {
            ProjectPin5.NOTE -> Glyphs.FileText
            ProjectPin5.LINK -> Glyphs.Link
            else -> Glyphs.Paperclip
        },
        Theme[colors][textSecondary],
    )
}

/**
 * One pin being written: its title, large, then a note's text, a link's address and line, or a file's line. One that is there
 * already can be unpinned, last.
 */
@Composable
private fun ColumnScope.PinPage(
    draft: PinDraft,
    title: TextFieldState,
    body: TextFieldState,
    line: TextFieldState,
    saving: Boolean,
    problem: String?,
    onBack: () -> Unit,
    onRemove: (ProjectPin5) -> Unit,
    onSave: () -> Unit,
) {
    val file = draft.kind == ProjectPin5.FILE
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
        Column(Modifier.padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        when (draft.kind) {
                            ProjectPin5.NOTE -> Res.string.projects5_pin_note
                            ProjectPin5.LINK -> Res.string.projects5_pin_link
                            else -> Res.string.projects5_pin_file
                        },
                    ),
                    style = Theme[typography][labelStyle],
                    color = Theme[colors][textSecondary],
                    modifier = Modifier.semantics { heading() },
                )
                val titled = stringResource(Res.string.projects5_pin_title_field)
                NameField(title, label = titled, hint = titled, modifier = Modifier.fillMaxWidth(), enabled = !saving, autofocus = file, imeAction = ImeAction.Next)
            }
            when (draft.kind) {
                ProjectPin5.NOTE -> TextField(
                    state = body,
                    label = stringResource(Res.string.projects5_pin_note_field),
                    supportingText = stringResource(Res.string.projects5_pin_note_hint, PROJECT_PINS_NOTE_BUDGET),
                    enabled = !saving,
                    singleLine = false,
                    maxLines = 8,
                    autofocus = true,
                )
                ProjectPin5.LINK -> TextField(state = body, label = stringResource(Res.string.projects5_pin_link_field), placeholder = "https://", enabled = !saving, autofocus = true)
            }
            if (draft.kind != ProjectPin5.NOTE) TextField(state = line, label = stringResource(Res.string.projects5_pin_line_field), enabled = !saving)
        }
        problem?.let { SheetNote(it, wrong = true) }
        if (draft.pin != null && !saving) {
            SheetHairline()
            SheetAction(stringResource(Res.string.projects5_pin_remove_named, draft.pin.shownTitle), Glyphs.PinOff, onClick = { onRemove(draft.pin) }, destructive = true)
        }
    }
    SheetKeys(quiet = { Button(stringResource(Res.string.common_back), onClick = onBack, variant = ButtonVariant.Ghost, size = ButtonSize.Large, enabled = !saving) }) {
        Button(stringResource(Res.string.projects5_save), onClick = onSave, size = ButtonSize.Large, enabled = file || body.text.isNotBlank(), loading = saving)
    }
}
