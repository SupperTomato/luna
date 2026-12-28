package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.inbox.InboxGroups
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.Folder
import dev.hermeskotlin.designsystem.icons.FolderPlus
import dev.hermeskotlin.designsystem.icons.FolderX
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.LunaValueRow
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What the folders are made of, the user's own groups, and each job with the group it is in. A row opens what can be done
 * with its group or job. Groups and names live on this phone only: they sort what it shows, nothing on the gateway.
 */
@Composable
internal fun GroupsView(state: InboxUiState, viewModel: InboxActions) {
    val groups = state.groups
    val jobs = state.groupableJobs
    var naming by remember { mutableStateOf<GroupNaming?>(null) }
    var opened by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<InboxFilter.Job?>(null) }
    var renamingJob by remember { mutableStateOf<JobChip?>(null) }
    LunaPageHead(
        stringResource(Res.string.inbox_folders_and_groups),
        onBack = viewModel::closeGroups,
        subtitle = stringResource(if (isDesktop) Res.string.inbox_kept_on_computer else Res.string.inbox_kept_on_phone),
        large = false,
    )
    Box(Modifier.fillMaxSize().verticalScrollWithBar().padding(lunaFeedPadding())) {
        LunaStack {
            Column(Modifier.fillMaxWidth().padding(horizontal = LunaFeedInset)) { InboxSplitChoice(state, viewModel::setChipMode) }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (groups.names.isEmpty()) {
                    LunaGroupLabel(stringResource(Res.string.inbox_groups))
                    GroupsHint(stringResource(Res.string.moon_feed_groups_hint))
                } else {
                    LunaGroup(stringResource(Res.string.inbox_groups)) {
                        for (name in groups.names) {
                            val inIt = jobs.count { it.second == name }
                            LunaValueRow(name, detail = null, pluralStringResource(Res.plurals.inbox_job_count, inIt, inIt), onClick = { opened = name })
                            Divider()
                        }
                    }
                }
                Button(
                    stringResource(Res.string.inbox_new_group), onClick = { naming = GroupNaming(null) },
                    Modifier.padding(start = LunaFeedInset).heightIn(min = MinTouchTarget), ButtonVariant.Secondary, ButtonSize.Small, leadingIcon = Glyphs.Plus,
                )
            }
            if (jobs.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LunaGroupLabel(stringResource(Res.string.inbox_jobs))
                    GroupsHint(stringResource(Res.string.inbox_no_jobs_yet))
                }
            } else {
                LunaGroup(stringResource(Res.string.inbox_jobs)) {
                    for ((chip, group) in jobs) {
                        // A renamed job still says what it's called on the gateway.
                        LunaValueRow(chip.label, chip.own.takeIf { chip.renamed }, group ?: stringResource(Res.string.inbox_no_group), onClick = { picking = chip.filter })
                        Divider()
                    }
                }
            }
        }
    }
    GroupMenu(
        opened,
        jobs = jobs.count { it.second == opened },
        onDismiss = { opened = null },
        onRename = {
            opened = null
            naming = GroupNaming(it)
        },
        onRemove = {
            opened = null
            viewModel.removeGroup(it)
        },
    )
    JobMenu(
        state.chips.firstOrNull { it.filter == picking },
        groups,
        onDismiss = { picking = null },
        onPick = { job, group ->
            picking = null
            viewModel.assignGroup(job, group)
        },
        onNewGroup = {
            picking = null
            naming = GroupNaming(null, into = it)
        },
        onRename = {
            picking = null
            renamingJob = it
        },
    )
    GroupNameDialog(
        naming = naming,
        groups = groups,
        onDismiss = { naming = null },
        onSave = { from, to, into ->
            if (from == null) viewModel.addGroup(to) else viewModel.renameGroup(from, to)
            if (into != null) viewModel.assignGroup(into, to)
            naming = null
        },
    )
    RenameJobDialog(renamingJob, onDismiss = { renamingJob = null }) { chip, name ->
        viewModel.renameJob(chip, name)
        renamingJob = null
    }
}

/** A line of help on the groups page, on the margin of its rows' words. */
@Composable
private fun GroupsHint(words: String) =
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(horizontal = LunaFeedInset))

/** What can be done with a group: another name for it, or none of it, its jobs going back to no group. */
@Composable
private fun GroupMenu(name: String?, jobs: Int, onDismiss: () -> Unit, onRename: (String) -> Unit, onRemove: (String) -> Unit) {
    // Kept while the sheet slides away, so it doesn't empty as it goes.
    var shown by remember { mutableStateOf(name) }
    if (name != null) shown = name
    ActionSheet(visible = name != null, onDismiss = onDismiss) {
        val n = shown ?: return@ActionSheet
        SheetHeader(n, pluralStringResource(Res.plurals.inbox_job_count, jobs, jobs))
        SheetAction(stringResource(Res.string.inbox_rename), Glyphs.Pencil, onClick = { onRename(n) })
        SheetAction(stringResource(Res.string.common_remove), Glyphs.Trash2, onClick = { onRemove(n) }, destructive = true)
    }
}

/** What can be done with a job here: the group it is in, a tick on that one, or a new one for it; and the name it goes by. */
@Composable
private fun JobMenu(
    job: JobChip?,
    groups: InboxGroups,
    onDismiss: () -> Unit,
    onPick: (InboxFilter.Job, String?) -> Unit,
    onNewGroup: (InboxFilter.Job) -> Unit,
    onRename: (JobChip) -> Unit,
) {
    var shown by remember { mutableStateOf(job) }
    if (job != null) shown = job
    ActionSheet(visible = job != null, onDismiss = onDismiss) {
        val j = shown ?: return@ActionSheet
        val current = groups.of(j.filter.bot, j.filter.job)
        SheetHeader(j.label, j.own.takeIf { j.renamed })
        SheetAction(stringResource(Res.string.inbox_rename), Glyphs.Pencil, onClick = { onRename(j) })
        SheetSection(stringResource(Res.string.inbox_group)) {
            for (group in listOf<String?>(null) + groups.names) {
                SheetAction(
                    group ?: stringResource(Res.string.inbox_no_group),
                    if (group == current) Glyphs.Check else if (group == null) Glyphs.FolderX else Glyphs.Folder,
                    onClick = { onPick(j.filter, group) },
                )
            }
            SheetAction(stringResource(Res.string.inbox_new_group), Glyphs.FolderPlus, onClick = { onNewGroup(j.filter) })
        }
    }
}

/** Renames a job on this phone: what its row, its folder and its page say. Blank, or its own name, puts that back. */
@Composable
internal fun RenameJobDialog(chip: JobChip?, onDismiss: () -> Unit, onSave: (JobChip, String) -> Unit) {
    var shown by remember { mutableStateOf(chip) }
    if (chip != null) shown = chip
    val c = shown ?: return
    val name = rememberTextFieldState(c.label)
    LaunchedEffect(chip) { if (chip != null) name.edit { replace(0, length, chip.label) } }
    Dialog(
        visible = chip != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.inbox_rename_job),
        message = stringResource(if (isDesktop) Res.string.inbox_rename_job_detail_computer else Res.string.inbox_rename_job_detail_phone, c.own),
        actions = {
            if (c.renamed) Button(stringResource(Res.string.inbox_reset), onClick = { onSave(c, "") }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.inbox_save), onClick = { onSave(c, name.text.toString()) }, size = ButtonSize.Small)
        },
    ) {
        TextField(name, placeholder = c.own)
    }
}

/** The name dialog: a new group when [from] is null, and then for the job [into] when it was made for one; else a rename of [from]. */
private data class GroupNaming(val from: String?, val into: InboxFilter.Job? = null)

@Composable
private fun GroupNameDialog(naming: GroupNaming?, groups: InboxGroups, onDismiss: () -> Unit, onSave: (from: String?, to: String, into: InboxFilter.Job?) -> Unit) {
    var shown by remember { mutableStateOf(naming) }
    if (naming != null) shown = naming
    val n = shown ?: return
    val name = rememberTextFieldState(n.from.orEmpty())
    LaunchedEffect(naming) { if (naming != null) name.edit { replace(0, length, naming.from.orEmpty()) } }
    // At most what a group's name keeps, so what is checked is what is saved.
    LaunchedEffect(name) {
        snapshotFlow { name.text.length }.collect { if (it > InboxGroups.MAX_NAME) name.edit { replace(InboxGroups.MAX_NAME, length, "") } }
    }
    val typed = InboxGroups.cleanName(name.text.toString())
    // The no-group folder shows under its name in the app's language, so a group can't take that name either:
    // the two folders would read as one. The gateway never sees this check.
    val other = stringResource(Res.string.inbox_other)
    val refusal = groups.refusal(typed, renaming = n.from)
        ?: InboxGroups.NameRefusal.Reserved.takeIf { typed.equals(other, ignoreCase = true) }
    val error = when (refusal) {
        InboxGroups.NameRefusal.Taken -> stringResource(Res.string.inbox_group_name_taken)
        InboxGroups.NameRefusal.Reserved -> stringResource(Res.string.inbox_group_name_reserved, other)
        InboxGroups.NameRefusal.TooMany -> stringResource(Res.string.inbox_group_too_many)
        InboxGroups.NameRefusal.Blank, null -> null
    }
    Dialog(
        visible = naming != null,
        onDismissRequest = onDismiss,
        title = stringResource(if (n.from == null) Res.string.inbox_new_group else Res.string.inbox_rename_group),
        message = if (n.from == null && n.into == null) stringResource(Res.string.inbox_new_group_detail) else null,
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(
                stringResource(if (n.from == null) Res.string.inbox_create else Res.string.inbox_save),
                onClick = { onSave(n.from, typed, n.into) },
                size = ButtonSize.Small,
                enabled = refusal == null,
            )
        },
    ) {
        TextField(name, placeholder = stringResource(Res.string.inbox_group_name), error = error)
    }
}
