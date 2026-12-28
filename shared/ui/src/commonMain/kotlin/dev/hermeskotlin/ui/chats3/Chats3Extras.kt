package dev.hermeskotlin.ui.chats3

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chats3.ProjectBrief
import dev.hermeskotlin.core.chats3.ProjectBriefs
import dev.hermeskotlin.core.chats3.WorkingFolderMarks
import dev.hermeskotlin.core.chats3.chatTitleTags
import dev.hermeskotlin.core.chats3.dashboardChatUrl
import dev.hermeskotlin.core.chats3.folderChipName
import dev.hermeskotlin.core.chats3.parseBriefSkills
import dev.hermeskotlin.core.chats3.projectFolderKey
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.icons.ClipboardList
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.FolderInput
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Star
import dev.hermeskotlin.designsystem.icons.StarOff
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.ProjectChoices
import dev.hermeskotlin.ui.sessions.SheetKeys
import dev.hermeskotlin.ui.sessions.SheetNote
import dev.hermeskotlin.ui.sessions.WorldHead
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

private inline fun <reified T : Any> koinOrNull(): T? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<T>() }.getOrNull()

// ---- Favourite and recent working folders -------------------------------------------------------------------------

/**
 * Over the working-folder picker: a star for the folder shown, then a line of starred folders and one of folders used
 * lately, each a tap away. Nothing shows where there are none and the stores aren't there.
 */
@Composable
internal fun Chats3FolderMarks(gateway: GatewayUrl, shown: String, onGo: (String) -> Unit) {
    val store = remember { koinOrNull<WorkingFolderMarks>() } ?: return
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) { store.load() }
    val all by store.marks.collectAsState()
    val marks = all[gateway.value] ?: dev.hermeskotlin.core.chats3.FolderMarks()
    val here = projectFolderKey(shown)
    val starred = here in marks.favourites
    val recents = marks.recents.filter { it !in marks.favourites }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FolderLine {
            Button(
                stringResource(if (starred) Res.string.chats3_folder_unstar else Res.string.chats3_folder_star),
                onClick = { scope.launch { store.toggleFavourite(gateway.value, shown) } },
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Small,
                leadingIcon = if (starred) Glyphs.StarOff else Glyphs.Star,
            )
            marks.favourites.forEach { folder -> Chip(folderChipName(folder), selected = here == folder, onClick = { onGo(folder) }) }
        }
        if (recents.isNotEmpty()) {
            FolderLine {
                Text(stringResource(Res.string.chats3_folder_recent), style = Theme[typography][label], color = Theme[colors][textSecondary], modifier = Modifier.padding(end = 4.dp))
                recents.forEach { folder -> Chip(folderChipName(folder), selected = here == folder, onClick = { onGo(folder) }) }
            }
        }
    }
}

/** A line of folders that begins on the page's edge and runs on under its side. */
@Composable
private fun FolderLine(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().sidewaysScroll().padding(horizontal = PageGutter),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)

/** [folder] was picked as a chat's working folder: it goes to the front of the recent ones. */
internal fun chats3FolderUsed(gateway: GatewayUrl, folder: String) {
    val store = koinOrNull<WorkingFolderMarks>() ?: return
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { store.used(gateway.value, folder) }
}

// ---- #tags in chat titles -----------------------------------------------------------------------------------------

/** A tag tapped on a chat row, for the chat list to filter by; the list takes it and sets this back to null. */
object Chats3TagRequests {
    val tapped = MutableStateFlow<String?>(null)
}

/** The #tags of a chat's title after it, in quiet words; a tap filters the list by that tag. */
@Composable
internal fun Chats3TagChips(title: String?) {
    val tags = remember(title) { chatTitleTags(title) }
    val shape = RoundedCornerShape(Theme[radii][radiusXSmall])
    tags.take(3).forEach { tag ->
        Text(
            "#$tag",
            style = Theme[typography][caption],
            color = Theme[colors][textTertiary],
            maxLines = 1,
            modifier = Modifier
                .clip(shape)
                .handCursor()
                .clickable(role = Role.Button) { Chats3TagRequests.tapped.value = tag }
                .padding(horizontal = 2.dp),
        )
    }
}

/** The tags among [sessions] with how many chats carry each, most first. */
internal fun chats3TagCounts(sessions: List<SessionSummary>): List<Pair<String, Int>> =
    sessions.flatMap { chatTitleTags(it.title) }.groupingBy { it }.eachCount().entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value }

// ---- The open chat's menu: the dashboard, the project's brief ------------------------------------------------------

/** "Continue on the dashboard": the chat in the gateway's web dashboard, in the browser. */
@Composable
internal fun Chats3DashboardAction(gateway: GatewayUrl, sessionId: String?, profile: String?, dismiss: () -> Unit) {
    val id = sessionId ?: return
    val uri = LocalUriHandler.current
    SheetAction(stringResource(Res.string.chats3_open_dashboard), Glyphs.ExternalLink, {
        dismiss()
        runCatching { uri.openUri(dashboardChatUrl(gateway, id, profile)) }
    })
}

/** The project brief asked to be edited: its gateway, folder and name; shown by [Chats3BriefHost], which outlives menus. */
object Chats3BriefRequests {
    val editing = MutableStateFlow<Triple<GatewayUrl, String, String?>?>(null)
}

/** The open chat's menu rows of this port: the dashboard, and the brief of the project the chat runs in. */
@Composable
fun Chats3ChatMenuActions(gateway: GatewayUrl, sessionId: String?, profile: String?, folder: String?, dismiss: () -> Unit) {
    Chats3DashboardAction(gateway, sessionId, profile, dismiss)
    if (folder != null && remember { koinOrNull<ProjectBriefs>() } != null) {
        SheetAction(stringResource(Res.string.chats3_brief_menu), Glyphs.ClipboardList, {
            dismiss()
            Chats3BriefRequests.editing.value = Triple(gateway, folder, null)
        })
    }
}

/** "Project brief…" in a project's options: its instructions, model and skills. */
@Composable
internal fun Chats3ProjectBriefAction(gateway: GatewayUrl, project: Project?, dismiss: () -> Unit) {
    val path = project?.path ?: return
    if (project.isNoProject || remember { koinOrNull<ProjectBriefs>() } == null) return
    SheetAction(stringResource(Res.string.chats3_brief_menu), Glyphs.ClipboardList, {
        dismiss()
        Chats3BriefRequests.editing.value = Triple(gateway, path, project.label)
    })
}

/** Shows the brief editor when one is asked for ([Chats3BriefRequests]); drawn once, by the chat's frame. */
@Composable
internal fun Chats3BriefHost() {
    val asked by Chats3BriefRequests.editing.collectAsState()
    // The one last asked for stays on the sheet while it slides out.
    var last by remember { mutableStateOf(asked) }
    if (asked != null) last = asked
    val (gateway, folder, label) = last ?: return
    ProjectBriefSheet(asked != null, gateway, folder, label ?: folderChipName(folder), onDismiss = { Chats3BriefRequests.editing.value = null })
}

/**
 * The brief of the project in [folder], under the project's own world and name: standing instructions every run of its
 * chats gets, the model a new chat there starts on (`provider/model`), and skills to point the agent at.
 */
@Composable
private fun ProjectBriefSheet(visible: Boolean, gateway: GatewayUrl, folder: String, label: String, onDismiss: () -> Unit) {
    val briefs = remember { koinOrNull<ProjectBriefs>() } ?: return
    val scope = rememberCoroutineScope()
    val instructions = remember { TextFieldState() }
    val model = remember { TextFieldState() }
    val skills = remember { TextFieldState() }
    // It comes up with the brief in it, not empty first.
    var read by remember(gateway, folder) { mutableStateOf(false) }
    LaunchedEffect(gateway, folder, visible) {
        if (!visible) return@LaunchedEffect
        briefs.load()
        val brief = briefs.briefFor(gateway.value, folder) ?: ProjectBrief()
        instructions.setTextAndPlaceCursorAtEnd(brief.instructions)
        model.setTextAndPlaceCursorAtEnd(listOfNotNull(brief.provider, brief.model).joinToString("/"))
        skills.setTextAndPlaceCursorAtEnd(brief.skills.joinToString(", "))
        read = true
    }
    BottomSheet(visible = visible && read, onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            WorldHead(stringResource(Res.string.chats3_brief_title, label), folder, seed = label)
            Column(Modifier.padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TextField(state = instructions, label = stringResource(Res.string.chats3_brief_instructions), singleLine = false, maxLines = 8)
                TextField(state = model, label = stringResource(Res.string.chats3_brief_model), placeholder = "openrouter/anthropic/claude-sonnet")
                TextField(state = skills, label = stringResource(Res.string.chats3_brief_skills), placeholder = "github, obsidian")
            }
            SheetNote(stringResource(Res.string.chats3_brief_detail))
        }
        SheetKeys {
            Button(
                stringResource(Res.string.chats3_save),
                onClick = {
                    if (visible) {
                        val typed = model.text.toString().trim()
                        val (provider, id) = if ('/' in typed) typed.substringBefore('/') to typed.substringAfter('/') else null to typed
                        val brief = ProjectBrief(
                            instructions = instructions.text.toString(),
                            model = id.takeIf { it.isNotBlank() && provider != null },
                            provider = provider?.takeIf { it.isNotBlank() && id.isNotBlank() },
                            skills = parseBriefSkills(skills.text.toString()),
                        )
                        scope.launch { briefs.set(gateway.value, folder, brief) }
                        onDismiss()
                    }
                },
                size = ButtonSize.Large,
            )
        }
    }
}

// ---- Bulk actions --------------------------------------------------------------------------------------------------

/** Asks before archiving (or unarchiving) [targets], saying how many chats. */
@Composable
internal fun Chats3BulkArchiveDialog(targets: List<SessionSummary>, archive: Boolean, onDismiss: () -> Unit, onConfirm: (List<SessionSummary>) -> Unit) {
    var shown by remember { mutableStateOf(targets) }
    if (targets.isNotEmpty()) shown = targets
    val count = shown.size
    if (count == 0) return
    Dialog(
        visible = targets.isNotEmpty(),
        onDismissRequest = onDismiss,
        title = pluralStringResource(if (archive) Res.plurals.chats3_bulk_archive_title else Res.plurals.chats3_bulk_unarchive_title, count, count),
        message = stringResource(if (archive) Res.string.chats3_bulk_archive_detail else Res.string.chats3_bulk_unarchive_detail),
        actions = {
            Button(stringResource(Res.string.chats3_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(if (archive) Res.string.sessions_archive else Res.string.sessions_unarchive), onClick = {
                val picked = targets
                onDismiss()
                onConfirm(picked)
            })
        },
    )
}

/** Moves [targets] into one project: the projects with a folder to move into, by name. */
@Composable
internal fun Chats3BulkMoveSheet(targets: List<SessionSummary>, projects: List<Project>, onDismiss: () -> Unit, onMove: (List<SessionSummary>, Project) -> Unit) {
    var shown by remember { mutableStateOf(targets) }
    if (targets.isNotEmpty()) shown = targets
    val movable = projects.filter { it.path != null && !it.isNoProject }
    ActionSheet(visible = targets.isNotEmpty(), onDismiss = onDismiss) {
        SheetHeader(pluralStringResource(Res.plurals.chats3_bulk_move_title, shown.size, shown.size))
        if (movable.isEmpty()) {
            SheetNote(stringResource(Res.string.chats3_bulk_move_none))
        } else {
            ProjectChoices(movable) { project ->
                if (targets.isNotEmpty()) {
                    onDismiss()
                    onMove(targets, project)
                }
            }
        }
    }
}

/** The selection bar's Move to project button's icon, where the bar offers it. */
internal val Chats3MoveIcon get() = Glyphs.FolderInput
