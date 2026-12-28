package dev.hermeskotlin.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.sessions.ChatFilterGroup
import dev.hermeskotlin.ui.sessions.ChatFolderOptionsDialog
import dev.hermeskotlin.ui.sessions.ChatLensFolderChips
import dev.hermeskotlin.ui.sessions.ChatLensPicks
import dev.hermeskotlin.ui.sessions.ChatLensSourceChips
import dev.hermeskotlin.ui.sessions.ChatLensTagChips
import dev.hermeskotlin.ui.sessions.ChatListLensState
import dev.hermeskotlin.ui.sessions.rememberChatLensChoices
import org.jetbrains.compose.resources.stringResource

/** The gateway's projects for the list's sheet: [all] of them, and the one the list is narrowed to ([picked]; null, none). */
internal class LunaProjects(
    val all: List<Project>,
    val picked: Project?,
    val onPick: (Project?) -> Unit,
    /** Null when the gateway can't make projects. */
    val onNew: (() -> Unit)? = null,
    val onArchived: (() -> Unit)? = null,
    /** The picked project's options, with where its ⋯ is, for a desktop's menu to hang from. */
    val onOptions: (Project, Rect?) -> Unit = { _, _ -> },
)

/**
 * The one key to everything about the list, at the end of its first heading: what it shows, its order, projects, folders
 * and the other lists. Lit while the list isn't as it comes. [onClick] gets where the key is, for a desktop's popover.
 */
@Composable
internal fun LunaListKey(changed: Boolean, onClick: (Rect?) -> Unit, modifier: Modifier = Modifier) {
    val place = remember { arrayOfNulls<Rect>(1) }
    IconButton(
        Glyphs.SlidersHorizontal,
        contentDescription = stringResource(Res.string.port4_chatlist4_filter_sort),
        onClick = { onClick(place[0]) },
        tint = Theme[colors][if (changed) accentText else textSecondary],
        modifier = modifier.onGloballyPositioned { place[0] = it.boundsInWindow() },
    )
}

/** One thing the list is narrowed to or ordered by, and how to let it go. */
internal class LunaPick(val words: String, val onClear: () -> Unit)

/**
 * What the list is narrowed to, under its heading: each a lit key that lets it go. Nothing when the list is as it comes.
 * A picked project's options stand beside it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LunaListPicks(picks: List<LunaPick>, lens: ChatListLensState, sessions: List<SessionSummary>, projects: LunaProjects?, modifier: Modifier = Modifier) {
    val choices = rememberChatLensChoices(lens, sessions)
    val project = projects?.picked
    if (picks.isEmpty() && project == null && !choices.now.active) return
    FlowRow(modifier.fillMaxWidth().padding(horizontal = LunaGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (project != null) {
            Chip(project.label, selected = true, onClick = { projects.onPick(null) }, count = project.sessionCount)
            val place = remember { arrayOfNulls<Rect>(1) }
            IconButton(
                Glyphs.Ellipsis, contentDescription = stringResource(Res.string.sessions_project_options, project.label),
                onClick = { projects.onOptions(project, place[0]) }, modifier = Modifier.onGloballyPositioned { place[0] = it.boundsInWindow() },
            )
        }
        picks.forEach { Chip(it.words, selected = true, onClick = it.onClear) }
        ChatLensPicks(choices)
    }
}

/**
 * The groups of the list's sheet beside its filters and order: its projects, where chats came from, folders and tags,
 * and last the other lists there are ([work], [views]).
 */
@Composable
internal fun LunaListMore(
    lens: ChatListLensState,
    sessions: List<SessionSummary>,
    projects: LunaProjects?,
    work: (@Composable () -> Unit)? = null,
    views: (@Composable () -> Unit)? = null,
) {
    val choices = rememberChatLensChoices(lens, sessions)
    var folderOptions by remember { mutableStateOf<String?>(null) }
    if (projects != null && (projects.all.isNotEmpty() || projects.onNew != null)) ProjectGroup(projects)
    if (choices.sources.isNotEmpty()) ChatFilterGroup(stringResource(Res.string.obsidian_home_group_source)) { ChatLensSourceChips(choices) }
    if (choices.hasFolders) ChatFilterGroup(stringResource(Res.string.obsidian_home_group_folders)) { ChatLensFolderChips(choices, onOptions = { folderOptions = it }) }
    if (choices.hasTags) ChatFilterGroup(stringResource(Res.string.obsidian_home_group_tags)) { ChatLensTagChips(choices) }
    if (work != null || views != null) ChatFilterGroup(stringResource(Res.string.obsidian_home_group_views)) {
        work?.invoke()
        views?.invoke()
    }
    ChatFolderOptionsDialog(folderOptions, lens, onDismiss = { folderOptions = null })
}

@Composable
private fun ProjectGroup(projects: LunaProjects) {
    var whole by remember { mutableStateOf(false) }
    val shown = if (whole || projects.all.size <= PROJECTS_FIRST + 1) projects.all
    else (projects.all.take(PROJECTS_FIRST) + listOfNotNull(projects.picked)).distinctBy { it.id }
    ChatFilterGroup(stringResource(Res.string.obsidian_home_projects)) {
        if (projects.all.isNotEmpty()) {
            Chip(stringResource(Res.string.sessions_all_projects), selected = projects.picked == null, onClick = { projects.onPick(null) })
        }
        shown.forEach { project ->
            Chip(
                project.label, selected = project.id == projects.picked?.id, onClick = { projects.onPick(project) }, count = project.sessionCount,
                onLongClick = { projects.onOptions(project, null) }, onLongClickLabel = stringResource(Res.string.sessions_project_options, project.label),
            )
        }
        if (shown.size < projects.all.size) {
            Chip(stringResource(Res.string.moon_home_more_projects, projects.all.size - shown.size), selected = false, onClick = { whole = true })
        }
        projects.onNew?.let { Chip(stringResource(Res.string.sessions_new_project), selected = false, onClick = it) }
        projects.onArchived?.let { Chip(stringResource(Res.string.projects85_archived), selected = false, onClick = it) }
    }
}

/** With more projects than a glance takes in, this many show first. */
private const val PROJECTS_FIRST = 9
