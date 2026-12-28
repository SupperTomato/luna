package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects.moveTargetsFor
import dev.hermeskotlin.core.projects.projectOf
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.components.ActionSheet
import dev.hermeskotlin.designsystem.components.MenuRow
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import org.jetbrains.compose.resources.stringResource

/**
 * Where a chat can be moved to: the projects with a folder, the one it is in first and marked, which it can't be moved to.
 * Picking another re-homes the chat on the gateway (`session.mutate` `workspace` on a session authority,
 * `session.workspace.move` on legacy gateways), which is what changes its project; nothing about the transcript moves.
 */
@Composable
internal fun MoveToProjectSheet(
    session: SessionSummary?,
    projects: List<Project>,
    onMove: (SessionSummary, Project) -> Unit,
    onDismiss: () -> Unit,
) {
    // Keep the last target while the sheet animates out.
    var shown by remember { mutableStateOf(session) }
    if (session != null) shown = session
    ActionSheet(visible = session != null, onDismiss = onDismiss) {
        val chat = shown ?: return@ActionSheet
        SheetHeader(stringResource(Res.string.sessions_move_to_project), chat.displayTitle)
        val targets = remember(projects, chat) { projects.moveTargetsFor(chat) }
        if (targets.isEmpty()) {
            SheetNote(stringResource(Res.string.sessions_move_no_targets))
        } else {
            val here = remember(projects, chat) { projects.projectOf(chat)?.takeUnless { it.isNoProject } }
            ProjectChoices(targets, here) { project ->
                if (session != null) {
                    onDismiss()
                    onMove(chat, project)
                }
            }
        }
    }
}

/**
 * The projects to pick one from, each with its world, its name and its folder. The one already picked ([here]) leads them with
 * the lit moon and isn't there to pick; the others end in a dark one.
 */
@Composable
internal fun ColumnScope.ProjectChoices(targets: List<Project>, here: Project? = null, onPick: (Project) -> Unit) {
    if (LocalDesktopLayout.current) {
        // A desktop's menu caps its own height and scrolls; a second scroll in it would draw two bars.
        if (here != null) {
            MenuRow(
                here.label, icon = null, onClick = {}, enabled = false,
                keys = stringResource(Res.string.moon_lists_here_now), leading = { World(here.label, size = 18.dp) },
            )
        }
        targets.forEach { project ->
            MenuRow(project.label, icon = null, onClick = { onPick(project) }, leading = { World(project.label, size = 18.dp) })
        }
        return
    }
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
        if (here != null) {
            PlaceRow(here.label, here.path, line = stringResource(Res.string.moon_lists_here_now), end = { PhaseMark(1f, size = 14.dp) }) {
                World(here.label, size = 28.dp)
            }
        }
        targets.forEach { project ->
            PlaceRow(project.label, project.path, onClick = { onPick(project) }, end = { PhaseMark(0f, size = 14.dp, tone = PhaseTone.Quiet) }) {
                World(project.label, size = 28.dp)
            }
        }
    }
}
