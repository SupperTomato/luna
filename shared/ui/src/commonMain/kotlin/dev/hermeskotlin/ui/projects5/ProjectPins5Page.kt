package dev.hermeskotlin.ui.projects5

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Pin
import com.composables.icons.lucide.StickyNote
import com.composables.icons.lucide.X
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects5.ProjectPin5
import dev.hermeskotlin.core.projects5.ProjectPinboard5
import dev.hermeskotlin.core.projects5.ProjectPinboards5
import dev.hermeskotlin.core.projects5.ProjectPinsRead5
import dev.hermeskotlin.core.projects5.PROJECT_PINS_NOTE_BUDGET
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.files.rememberFilesUploadPicker
import dev.hermeskotlin.ui.resources.*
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
    SheetAction(label, Lucide.Pin, {
        dismiss()
        Projects5PinsRequests.open.value = Projects5PinsRequest(gateway, profile, path, project.label)
    })
}

/** Shows the pinboard when one is asked for ([Projects5PinsRequests]); drawn once, by the chat's frame. */
@Composable
fun Projects5PinsHost() {
    val asked by Projects5PinsRequests.open.collectAsState()
    val request = asked ?: return
    val boards = remember { projects5Boards() } ?: return
    ProjectPinsDialog(request, boards, onDismiss = { Projects5PinsRequests.open.value = null })
}

/** What the board's editor is changing: a new pin of [kind], or the pin [id]. */
internal data class PinDraft(val kind: String, val id: String? = null)

/** How the board's read went, for the page. */
internal sealed interface PinsShown {
    data object Loading : PinsShown
    data object Unsupported : PinsShown
    data class Failed(val message: String) : PinsShown
    data class Shown(val board: ProjectPinboard5) : PinsShown
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProjectPinsDialog(request: Projects5PinsRequest, boards: ProjectPinboards5, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var shown by remember(request) { mutableStateOf<PinsShown>(boards.cached(request.gateway, request.folder)?.let { PinsShown.Shown(it) } ?: PinsShown.Loading) }
    LaunchedEffect(request, reload) {
        shown = when (val read = boards.load(request.gateway, request.profile, request.folder)) {
            is ProjectPinsRead5.Board -> PinsShown.Shown(read.board)
            ProjectPinsRead5.Unsupported -> PinsShown.Unsupported
            is ProjectPinsRead5.Failed -> PinsShown.Failed(read.message)
        }
    }
    val all by boards.boards.collectAsState()
    // Changes made here show at once, from the board as saved.
    val board = all[ProjectPinboards5.boardKey(request.gateway, request.folder)]
    var draft by remember(request) { mutableStateOf<PinDraft?>(null) }
    var saving by remember { mutableStateOf(false) }
    var problem by remember(request) { mutableStateOf<String?>(null) }
    val title = remember { TextFieldState() }
    val body = remember { TextFieldState() }
    val line = remember { TextFieldState() }
    val picker = rememberFilesUploadPicker(
        onPicked = { picked ->
            saving = true
            problem = null
            scope.launch {
                picked.forEach { file -> boards.addFile(request.gateway, request.profile, request.folder, file)?.let { problem = it } }
                saving = false
            }
        },
        onError = { problem = it },
    )
    val startEdit: (PinDraft, ProjectPin5?) -> Unit = { next, pin ->
        title.setTextAndPlaceCursorAtEnd(pin?.title.orEmpty())
        body.setTextAndPlaceCursorAtEnd(if (pin?.kind == ProjectPin5.LINK) pin.url.orEmpty() else pin?.text.orEmpty())
        line.setTextAndPlaceCursorAtEnd(pin?.line.orEmpty())
        problem = null
        draft = next
    }
    val editing = draft
    val save: () -> Unit = save@{
        val d = editing ?: return@save
        saving = true
        problem = null
        scope.launch {
            val g = request.gateway
            val failed = when {
                d.id != null -> boards.edit(g, request.profile, request.folder, d.id, title.text.toString(), body.text.toString(), line.text.toString())
                d.kind == ProjectPin5.NOTE -> boards.addNote(g, request.profile, request.folder, title.text.toString(), body.text.toString())
                else -> boards.addLink(g, request.profile, request.folder, title.text.toString(), body.text.toString(), line.text.toString())
            }
            saving = false
            problem = failed
            if (failed == null) draft = null
        }
    }
    val shortScreen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp
    Dialog(
        visible = true,
        onDismissRequest = { if (editing != null) draft = null else onDismiss() },
        title = stringResource(Res.string.projects5_pins_title, request.label),
        // A short screen (the cover) keeps its room for the pins and the buttons.
        message = if (editing == null && !shortScreen) stringResource(Res.string.projects5_pins_detail, PROJECT_PINS_NOTE_BUDGET) else null,
        actions = {
            if (editing != null) {
                Button(stringResource(Res.string.projects5_cancel), onClick = { draft = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = !saving)
                val ready = body.text.isNotBlank() || editing.kind == ProjectPin5.FILE
                Button(stringResource(Res.string.projects5_save), onClick = save, size = ButtonSize.Small, enabled = ready, loading = saving)
            } else {
                Button(stringResource(Res.string.projects5_done), onClick = onDismiss, size = ButtonSize.Small)
            }
        },
    ) {
        if (editing != null) {
            PinEditor(editing, title, body, line, saving)
        } else {
            when (val now = shown) {
                PinsShown.Loading -> if (board == null) Spinner(Modifier.padding(12.dp).size(20.dp))
                PinsShown.Unsupported -> Notice(stringResource(Res.string.projects5_pins_unsupported))
                is PinsShown.Failed -> {
                    Notice(stringResource(Res.string.projects5_pins_failed, now.message))
                    Button(stringResource(Res.string.projects5_try_again), onClick = { reload++ }, variant = ButtonVariant.Outline, size = ButtonSize.Small)
                }
                is PinsShown.Shown -> Unit
            }
            val pins = (board ?: (shown as? PinsShown.Shown)?.board)?.pins
            if (pins != null && shown !is PinsShown.Unsupported) {
                if (pins.isEmpty()) {
                    Notice(stringResource(Res.string.projects5_pins_empty))
                } else {
                    // Shrinks first on a short screen (the cover), so the buttons under it stay in view.
                    Column(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 300.dp).verticalScrollWithBar()) {
                        pins.forEach { pin ->
                            PinRow(
                                pin,
                                onEdit = { startEdit(PinDraft(pin.kind, pin.id), pin) },
                                onRemove = {
                                    saving = true
                                    scope.launch {
                                        problem = boards.remove(request.gateway, request.profile, request.folder, pin.id)
                                        saving = false
                                    }
                                },
                                enabled = !saving,
                            )
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(stringResource(Res.string.projects5_pin_note), onClick = { startEdit(PinDraft(ProjectPin5.NOTE), null) }, variant = ButtonVariant.Outline, size = ButtonSize.Small, leadingIcon = Lucide.StickyNote.takeUnless { shortScreen }, enabled = !saving)
                    Button(stringResource(Res.string.projects5_pin_link), onClick = { startEdit(PinDraft(ProjectPin5.LINK), null) }, variant = ButtonVariant.Outline, size = ButtonSize.Small, leadingIcon = Lucide.Link.takeUnless { shortScreen }, enabled = !saving)
                    Button(stringResource(Res.string.projects5_pin_file), onClick = { picker.pick() }, variant = ButtonVariant.Outline, size = ButtonSize.Small, leadingIcon = Lucide.Paperclip.takeUnless { shortScreen }, enabled = !saving, loading = saving && editing == null)
                }
            }
        }
        problem?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
    }
}

@Composable
private fun Notice(words: String) {
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
}

/** The fields for a note (title, text), a link (title, address, line) or a file (title, line). */
@Composable
private fun PinEditor(draft: PinDraft, title: TextFieldState, body: TextFieldState, line: TextFieldState, saving: Boolean) {
    TextField(state = title, label = stringResource(Res.string.projects5_pin_title_field), enabled = !saving, autofocus = draft.kind == ProjectPin5.FILE)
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
        ProjectPin5.LINK -> {
            TextField(state = body, label = stringResource(Res.string.projects5_pin_link_field), placeholder = "https://", enabled = !saving, autofocus = true)
            TextField(state = line, label = stringResource(Res.string.projects5_pin_line_field), enabled = !saving)
        }
        else -> TextField(state = line, label = stringResource(Res.string.projects5_pin_line_field), enabled = !saving)
    }
}

/** A pin: its kind's icon, its title and what it says, Edit and Remove. */
@Composable
private fun PinRow(pin: ProjectPin5, onEdit: () -> Unit, onRemove: () -> Unit, enabled: Boolean) {
    val icon: ImageVector = when (pin.kind) {
        ProjectPin5.NOTE -> Lucide.FileText
        ProjectPin5.LINK -> Lucide.Link
        else -> Lucide.Paperclip
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .clickable(enabled = enabled, onClickLabel = stringResource(Res.string.projects5_pin_edit), onClick = onEdit)
            .padding(start = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(icon, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(16.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(pin.shownTitle, style = Theme[typography][body], color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis)
            pin.subtitle?.let { Text(it, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        IconButton(Lucide.Pencil, stringResource(Res.string.projects5_pin_edit_named, pin.shownTitle), onClick = onEdit, enabled = enabled, iconSize = 16.dp)
        IconButton(Lucide.X, stringResource(Res.string.projects5_pin_remove_named, pin.shownTitle), onClick = onRemove, enabled = enabled, iconSize = 16.dp)
    }
}
