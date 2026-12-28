package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.inbox.ChipMode
import dev.hermeskotlin.core.inbox.InboxLayout
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.CheckCheck
import dev.hermeskotlin.designsystem.icons.CircleCheck
import dev.hermeskotlin.designsystem.icons.FolderTree
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.ScrollText
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.ChatFilterGroup
import org.jetbrains.compose.resources.stringResource

/** The one key over the Inbox's list, to all there is to choose about it; in the page's light while the list is [narrowed]. [place] learns where it is. */
@Composable
internal fun InboxOptionsKey(narrowed: Boolean, place: Array<Rect?>, onClick: () -> Unit) = IconButton(
    Glyphs.SlidersHorizontal,
    contentDescription = stringResource(Res.string.obsidian_activity_inbox_options),
    onClick = onClick,
    tint = Theme[colors][if (narrowed) accentText else textSecondary],
    modifier = Modifier.onGloballyPositioned { place[0] = it.boundsInWindow() },
)

/**
 * Everything about the Inbox's list on one sheet: which reports show and whose, how they are sorted, what can be done
 * with all or several of them, and the Inbox's other pages by name. A choice applies as it is tapped and leaves the sheet
 * open for the next; anything else closes it. [onSelect] starts picking several, null where there are no reports to pick.
 */
@Composable
internal fun InboxOptions(
    visible: Boolean,
    anchor: Rect?,
    state: InboxUiState,
    viewModel: InboxActions,
    onDismiss: () -> Unit,
    onRename: (JobChip) -> Unit,
    onSelect: (() -> Unit)?,
) {
    val folders = state.groups.layout == InboxLayout.Folders
    val inFolder = folders && state.shownFilter != InboxFilter.All
    fun act(go: () -> Unit): () -> Unit = { onDismiss(); go() }
    BottomSheet(visible, onDismiss, anchor = anchor) {
        SheetHeader(stringResource(Res.string.obsidian_activity_inbox_options))
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            if (!inFolder) Column(Modifier.fillMaxWidth().padding(horizontal = SheetGutter)) {
                // The folders are the way in on their own layout; the one list is narrowed here.
                if (!folders) InboxFilters(state, onSelect = viewModel::setFilter, onRename)
                Push4InboxBotRow(state, viewModel::setBotFilter)
                InboxLayoutChoice(state.groups.layout, viewModel::setLayout)
                InboxSplitChoice(state, viewModel::setChipMode)
                Spacer(Modifier.height(14.dp))
            }
            if (state.shown.any(state::isUnread)) {
                val all = state.shownFilter == InboxFilter.All && state.shownBot == null
                SheetAction(stringResource(if (all) Res.string.inbox_mark_all_read else Res.string.mobile85_mark_shown_read), Glyphs.CheckCheck, act(viewModel::markAllRead))
            }
            if (onSelect != null) SheetAction(stringResource(Res.string.moon_feed_select_several), Glyphs.ListChecks, act(onSelect))
            SheetAction(stringResource(Res.string.inbox_choose_jobs), Glyphs.CircleCheck, act(viewModel::chooseJobs))
            SheetAction(stringResource(Res.string.inbox_folders_and_groups), Glyphs.FolderTree, act(viewModel::openGroups))
            // push4: the push log, while it is kept (Push4InboxLog.kt).
            if (LocalAppSettings.current.push4.pushLog && !isDesktop) {
                SheetAction(stringResource(Res.string.port4_push4_log_title), Glyphs.ScrollText, act(viewModel::openPushLog))
            }
        }
    }
}

/**
 * What the one list shows: every report, one job's or one group's, or the failed ones. There once there is more than one
 * to tell apart, or a failure. A job's key renames the job on a long press; a group is renamed on the groups page.
 */
@Composable
private fun InboxFilters(state: InboxUiState, onSelect: (InboxFilter) -> Unit, onRename: (JobChip) -> Unit) {
    // By group once there are groups to split by; by job otherwise, and always when the user picked jobs.
    val byGroup = state.groups.mode == ChipMode.Groups && state.groupChips.isNotEmpty()
    val chips: List<Triple<InboxFilter, String, Int>> =
        if (byGroup) state.groupChips.map { Triple(it.filter, it.label, it.unread) } else state.chips.map { Triple(it.filter, it.label, it.unread) }
    val failed = state.failed
    val selected = state.shownFilter
    if (!showsChips(chips.size, failed, selected)) return
    ChatFilterGroup(stringResource(Res.string.port4_chatlist4_filter_show), first = true) {
        Chip(stringResource(Res.string.inbox_all), selected = selected == InboxFilter.All, onClick = { onSelect(InboxFilter.All) }, count = state.unread.takeIf { it > 0 })
        val rename = stringResource(Res.string.inbox_rename)
        for ((filter, label, unread) in chips) {
            val job = (filter as? InboxFilter.Job)?.let { f -> state.chips.firstOrNull { it.filter == f } }
            Chip(
                folderLabel(filter, label),
                selected = selected == filter,
                onClick = { onSelect(filter) },
                count = unread.takeIf { it > 0 },
                onLongClick = job?.let { { onRename(it) } },
                onLongClickLabel = job?.let { rename },
            )
        }
        if (failed > 0) {
            Chip(
                stringResource(Res.string.inbox_failed), selected = selected == InboxFilter.Failed, onClick = { onSelect(InboxFilter.Failed) },
                count = failed, countColor = Theme[colors][danger],
            )
        }
    }
}

/** What the Inbox opens on: a folder for each job or group, or every report in one list. */
@Composable
private fun InboxLayoutChoice(layout: InboxLayout, onPick: (InboxLayout) -> Unit) {
    ChatFilterGroup(stringResource(Res.string.inbox_opens_on)) {
        for (option in InboxLayout.entries) {
            Chip(
                stringResource(if (option == InboxLayout.Folders) Res.string.inbox_layout_folders else Res.string.inbox_layout_one_list),
                selected = option == layout,
                onClick = { onPick(option) },
            )
        }
    }
}

/** What the folders, or the one list's filters, are made of: each job, or the user's own groups of them. */
@Composable
internal fun InboxSplitChoice(state: InboxUiState, onPick: (ChipMode) -> Unit) {
    ChatFilterGroup(stringResource(if (state.groups.layout == InboxLayout.Folders) Res.string.inbox_folders_are else Res.string.moon_feed_filters_are)) {
        for (option in ChipMode.entries) {
            Chip(
                stringResource(if (option == ChipMode.Jobs) Res.string.inbox_mode_each_job else Res.string.inbox_mode_my_groups),
                selected = option == state.groups.mode,
                onClick = { onPick(option) },
            )
        }
    }
}
