package dev.hermeskotlin.ui.gitreview4

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gitreview4.GitAction
import dev.hermeskotlin.core.gitreview4.GitBranch as GitBranchInfo
import dev.hermeskotlin.core.gitreview4.GitNotice
import dev.hermeskotlin.core.gitreview4.GitPushTarget
import dev.hermeskotlin.core.gitreview4.GitReviewFile
import dev.hermeskotlin.core.gitreview4.GitReviewModel
import dev.hermeskotlin.core.gitreview4.GitReviewPhase
import dev.hermeskotlin.core.gitreview4.GitReviewState
import dev.hermeskotlin.core.gitreview4.GitStatus
import dev.hermeskotlin.core.gitreview4.GitWorktree
import dev.hermeskotlin.core.gitreview4.commitPlan
import dev.hermeskotlin.core.gitreview4.discardPlan
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.FolderGit2
import dev.hermeskotlin.designsystem.icons.FolderX
import dev.hermeskotlin.designsystem.icons.GitBranch
import dev.hermeskotlin.designsystem.icons.GitPullRequest
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Minus
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.tintSilver
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetGroup
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.components.PageBack
import dev.hermeskotlin.ui.components.PageTitle
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.workspace.DangerWords
import dev.hermeskotlin.ui.workspace.LineWord
import dev.hermeskotlin.ui.workspace.PartName
import dev.hermeskotlin.ui.workspace.WordKey
import dev.hermeskotlin.ui.workspace.WordLine
import dev.hermeskotlin.ui.workspace.rowPress
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The sheet's three lists. */
internal enum class GitReviewTab { Changes, Branches, Worktrees }

/**
 * A question the sheet asks before something that reaches a remote, moves the folder or throws work away: the action runs
 * only from the dialog's own key. Ticking a file and committing take nothing away, so they ask nothing.
 */
internal sealed interface GitAsk {
    data class Discard(val file: String?) : GitAsk
    data class Push(val target: GitPushTarget.Known) : GitAsk
    data class PullRequest(val target: GitPushTarget.Known) : GitAsk
    data class Switch(val branch: String) : GitAsk
    data object AddWorktree : GitAsk
    data class RemoveWorktree(val path: String) : GitAsk
}

/** What the one lit key under the changes does next. */
internal enum class GitNext { Commit, Push, PullRequest, Nothing }

/** Whether a pull request can be opened from the branch checked out: `gh` is signed in, there is none yet, and it isn't the default branch. */
internal fun gitCanOpenPullRequest(state: GitReviewState): Boolean {
    val status = state.status ?: return false
    val open = state.ship?.pr?.takeIf { it.url.isNotBlank() && it.state.equals("OPEN", ignoreCase = true) }
    return state.pushTarget is GitPushTarget.Known && state.ship?.ghReady == true && open == null && !status.branch.isNullOrBlank() && status.branch != status.defaultBranch
}

/** Changes are committed first, then what is committed is pushed, then a pull request takes it on. */
internal fun gitNext(state: GitReviewState): GitNext {
    val status = state.status ?: return GitNext.Nothing
    if (status.changed > 0) return GitNext.Commit
    val target = state.pushTarget as? GitPushTarget.Known ?: return GitNext.Nothing
    return when {
        status.ahead > 0 || target.upstream == null -> GitNext.Push
        gitCanOpenPullRequest(state) -> GitNext.PullRequest
        else -> GitNext.Nothing
    }
}

/** The Git review sheet, driven by [model]. */
@Composable
internal fun GitReviewSheet(visible: Boolean, model: GitReviewModel, onOpenUrl: (String) -> Unit, onDismiss: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    GitReviewSheetView(
        visible = visible,
        state = state,
        onAction = model::run,
        onDiff = model::loadDiff,
        onTab = { tab ->
            if (tab == GitReviewTab.Branches) model.loadBranches()
            if (tab == GitReviewTab.Worktrees) model.loadWorktrees()
        },
        onRefresh = { model.refresh() },
        onDismissMessages = model::dismissMessages,
        onOpenUrl = onOpenUrl,
        onDismiss = onDismiss,
    )
}

/**
 * The sheet apart from its model, so snapshots draw it from invented data: the branch and how it stands as one sentence,
 * then its changes to tick for the next commit, the branches or the worktrees. A file opens on a page of its own inside
 * the sheet, where Back returns to the list. While the repository is read again what was read stays, only at rest.
 */
@Composable
internal fun GitReviewSheetView(
    visible: Boolean,
    state: GitReviewState,
    onAction: (GitAction) -> Unit,
    onDiff: (String, Boolean) -> Unit,
    onTab: (GitReviewTab) -> Unit,
    onRefresh: () -> Unit,
    onDismissMessages: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
    initialTab: GitReviewTab = GitReviewTab.Changes,
    initialFile: String? = null,
    initialAsk: GitAsk? = null,
    initialMessage: String = "",
) {
    var tab by remember { mutableStateOf(initialTab) }
    var open by remember { mutableStateOf(initialFile) }
    var ask by remember { mutableStateOf(initialAsk) }
    val message = rememberTextFieldState(initialMessage)
    // The words go with the commit they were for; one that failed leaves them to try again.
    LaunchedEffect(state.notice) { if (state.notice == GitNotice.Committed) message.clearText() }
    val status = state.status?.takeIf { state.phase == GitReviewPhase.Ready || state.phase == GitReviewPhase.Loading }
    val file = state.files?.firstOrNull { it.path == open }?.takeIf { status != null }
    // Thrown away or committed, a file has no page any more.
    LaunchedEffect(state.files, open) { if (state.files != null && file == null) open = null }
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compact = windowHeight < 520.dp
    LunaChatSheet(visible = visible, onDismiss = onDismiss, onEscape = if (file != null) ({ open = null }) else null, popoverPage = file != null) {
        if (status != null && file != null) {
            if (!isDesktop) PlatformBackHandler(enabled = visible) { open = null }
            GitFilePage(state, status, file, compact, onBack = { open = null }, onAction = onAction, onDiff = onDiff, onAsk = { ask = it })
            return@LunaChatSheet
        }
        GitHead(state, onRefresh)
        if (status == null) {
            GitNoRepository(state, onRefresh)
            return@LunaChatSheet
        }
        val lists = @Composable {
            WordLine(
                GitReviewTab.entries.map { LineWord(it.name, gitReviewTabLabel(it), gitReviewTabCount(it, state)) },
                picked = tab.name,
                onPick = { name -> GitReviewTab.valueOf(name).let { tab = it; onTab(it) } },
            )
        }
        val page = @Composable {
            when (tab) {
                GitReviewTab.Changes -> GitChanges(state, status, onOpen = { open = it }, onAction = onAction, onAsk = { ask = it }, onOpenUrl = onOpenUrl)
                GitReviewTab.Branches -> GitBranches(state, onAsk = { ask = it })
                GitReviewTab.Worktrees -> GitWorktrees(state, onAsk = { ask = it })
            }
        }
        val foot = @Composable { GitFoot(state, status, tab, message, compact, onAction, onAsk = { ask = it }) }
        // A tall screen keeps the lists' names and the key in place while the rest scrolls; a cover screen scrolls it all.
        if (compact) {
            Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
                lists()
                page()
                foot()
            }
        } else {
            lists()
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar()) { page() }
            foot()
        }
    }
    // A dialog left open goes with the sheet.
    val asks = visible && (state.phase == GitReviewPhase.Ready || state.phase == GitReviewPhase.Loading && status != null)
    LaunchedEffect(asks) { if (!asks) ask = null }
    if (asks) GitReviewDialogs(state, ask, compact, onClose = { ask = null }, onAction = onAction, onDismissMessages = onDismissMessages)
}

/** Whether a key may start something: nothing else is running, and what is shown isn't being read again. */
private val GitReviewState.idle: Boolean get() = busy == null && phase == GitReviewPhase.Ready

@Composable
private fun gitReviewTabLabel(tab: GitReviewTab): String = stringResource(
    when (tab) {
        GitReviewTab.Changes -> Res.string.port4_gitreview4_tab_changes
        GitReviewTab.Branches -> Res.string.port4_gitreview4_tab_branches
        GitReviewTab.Worktrees -> Res.string.port4_gitreview4_tab_worktrees
    },
)

/** How many a list holds, once it's read and there is anything in it. */
private fun gitReviewTabCount(tab: GitReviewTab, state: GitReviewState): Int? = when (tab) {
    GitReviewTab.Changes -> state.status?.changed
    GitReviewTab.Branches -> state.branches?.size
    GitReviewTab.Worktrees -> state.worktrees?.size
}?.takeIf { it > 0 }

/** The branch and how it stands in one sentence, the folder it's checked out in, where a push goes, and a way to read it again. */
@Composable
private fun GitHead(state: GitReviewState, onRefresh: () -> Unit) {
    val known = state.status != null
    Row(Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetCardEdge, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PageTitle(
                state.status?.let { gitSentence(it) } ?: stringResource(Res.string.port4_gitreview4_title),
                Theme[typography][if (LocalDesktopLayout.current) heading else title], maxLines = 3,
            )
            state.folder?.let {
                CopyableOnDesktop { Text(it, style = Theme[typography][code], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.MiddleEllipsis) }
            }
            (state.pushTarget as? GitPushTarget.Known)?.let {
                Text(
                    stringResource(Res.string.moon_workspace_git_pushes_to, it.remote, it.url.substringAfter("://")),
                    style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        when {
            state.phase == GitReviewPhase.Ready -> IconButton(Glyphs.RefreshCw, stringResource(Res.string.port4_gitreview4_refresh), onRefresh, enabled = state.busy == null)
            state.phase == GitReviewPhase.Loading && known -> Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
        }
    }
}

/** "fix/blank-lines, 4 files changed, 2 ahead". */
@Composable
private fun gitSentence(status: GitStatus): String = listOfNotNull(
    status.branch ?: stringResource(Res.string.port4_gitreview4_detached),
    if (status.changed > 0) pluralStringResource(Res.plurals.moon_workspace_git_changed, status.changed, status.changed) else stringResource(Res.string.moon_workspace_git_unchanged),
    status.ahead.takeIf { it > 0 }?.let { stringResource(Res.string.moon_workspace_git_ahead, it) },
    status.behind.takeIf { it > 0 }?.let { stringResource(Res.string.moon_workspace_git_behind, it) },
).joinToString(", ")

/** What the sheet says where there is no repository to show: it's on its way, there is none, or it couldn't be read. */
@Composable
private fun GitNoRepository(state: GitReviewState, onRetry: () -> Unit) {
    when (val phase = state.phase) {
        GitReviewPhase.NoFolder -> LunaSheetEmpty(
            Glyphs.FolderX,
            stringResource(Res.string.port4_gitreview4_no_folder),
            body = stringResource(Res.string.port4_gitreview4_no_folder_body),
            tint = Theme[colors][tintSilver],
        )
        GitReviewPhase.NoRoutes -> LunaSheetEmpty(
            Glyphs.CloudOff,
            stringResource(Res.string.port4_gitreview4_no_routes),
            body = stringResource(Res.string.port4_gitreview4_no_routes_body),
            tint = Theme[colors][tintSilver],
        )
        GitReviewPhase.NotRepo -> LunaSheetEmpty(
            Glyphs.FolderGit2,
            stringResource(Res.string.port4_gitreview4_not_repo),
            body = stringResource(Res.string.port4_gitreview4_not_repo_body, state.folder.orEmpty()),
            tint = Theme[colors][tintSilver],
        )
        is GitReviewPhase.Failed -> LunaSheetEmpty(
            Glyphs.CloudOff,
            stringResource(Res.string.port4_gitreview4_failed),
            body = phase.message.ifBlank { null },
            error = true,
            action = { Button(stringResource(Res.string.app_try_again), onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw) },
        )
        GitReviewPhase.Loading, GitReviewPhase.Ready -> LunaSheetSkeleton(rows = 3, modifier = Modifier.padding(bottom = 8.dp))
    }
}

/** The branch's pull request, the changed files to tick for the next commit, and at their end what throws them all away. */
@Composable
private fun GitChanges(
    state: GitReviewState,
    status: GitStatus,
    onOpen: (String) -> Unit,
    onAction: (GitAction) -> Unit,
    onAsk: (GitAsk) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val pr = state.ship?.pr?.takeIf { it.url.isNotBlank() && it.number != null }
    if (pr != null) {
        LunaSheetCard {
            LunaSheetRow(
                stringResource(Res.string.port4_gitreview4_pr_open, pr.number ?: 0),
                subtitle = pr.url.substringAfter("://"),
                icon = Glyphs.GitPullRequest,
                titleMaxLines = 2,
                onClick = { onOpenUrl(pr.url) },
            )
        }
    }
    val files = state.files
    when {
        files == null -> LunaSheetSkeleton(rows = 3)
        files.isEmpty() -> LunaSheetEmpty(
            Glyphs.FolderGit2,
            stringResource(Res.string.port4_gitreview4_clean),
            body = stringResource(Res.string.port4_gitreview4_clean_body),
            tint = Theme[colors][tintSilver],
        )
        else -> {
            val more = status.unstaged > 0 || status.untracked > 0
            PartName(stringResource(Res.string.moon_workspace_git_staged_of, status.staged, status.changed), Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 4.dp)) {
                if (more) WordKey(stringResource(Res.string.port4_gitreview4_stage_all), { onAction(GitAction.Stage(null)) }, enabled = state.idle)
                else WordKey(stringResource(Res.string.port4_gitreview4_unstage_all), { onAction(GitAction.Unstage(null)) }, enabled = state.idle)
            }
            LunaSheetCard {
                files.forEach { file ->
                    val unstaged = gitHasUnstaged(status, file)
                    GitFileRow(
                        file, unstaged,
                        idle = state.idle,
                        busy = state.busy == GitAction.Stage(file.path) || state.busy == GitAction.Unstage(file.path),
                        // Ticked in part, the rest of it goes in too.
                        onTick = { onAction(if (unstaged) GitAction.Stage(file.path) else GitAction.Unstage(file.path)) },
                        onOpen = { onOpen(file.path) },
                    )
                }
            }
            Row(Modifier.padding(horizontal = LunaSheetEdge), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                if (more && status.staged > 0) WordKey(stringResource(Res.string.port4_gitreview4_unstage_all), { onAction(GitAction.Unstage(null)) }, enabled = state.idle)
                DangerWords(stringResource(Res.string.port4_gitreview4_discard_all), { onAsk(GitAsk.Discard(null)) }, enabled = state.idle && !discardPlan(files).empty)
            }
        }
    }
    GitWhyNotPushed(state)
}

/** Whether [file] has changes that aren't in the next commit. The status knows of files changed on both sides; the list alone doesn't. */
internal fun gitHasUnstaged(status: GitStatus, file: GitReviewFile): Boolean = status.files.firstOrNull { it.path == file.path }?.unstaged ?: !file.staged

/** [path] as the folder it's in (empty at the repository's root) and its own name. A new folder keeps the slash that says it is one. */
internal fun gitPathParts(path: String): Pair<String, String> {
    val cut = path.trimEnd('/').lastIndexOf('/')
    return if (cut < 0) "" to path else path.take(cut) to path.substring(cut + 1)
}

/** Why a push or a pull request can't happen from here, where one can't. */
@Composable
private fun GitWhyNotPushed(state: GitReviewState) {
    val words = when (val target = state.pushTarget) {
        GitPushTarget.NeedsPatch -> stringResource(Res.string.port4_gitreview4_push_needs_patch)
        GitPushTarget.Detached -> stringResource(Res.string.port4_gitreview4_push_detached)
        is GitPushTarget.NoRemote -> stringResource(Res.string.port4_gitreview4_push_no_remote, target.remote)
        is GitPushTarget.Known -> when {
            state.ship?.ghReady == false -> stringResource(Res.string.port4_gitreview4_gh_not_ready)
            gitNext(state) == GitNext.Nothing -> stringResource(Res.string.port4_gitreview4_push_nothing, target.remote)
            else -> null
        }
        null -> null
    } ?: return
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 10.dp))
}

/** A changed file: a tick that puts it in the next commit or takes it out, its name with its folder after it, and what changed in words. A tap reads it. */
@Composable
private fun GitFileRow(file: GitReviewFile, unstaged: Boolean, idle: Boolean, busy: Boolean, onTick: () -> Unit, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val (folder, name) = remember(file.path) { gitPathParts(file.path) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(shape)
            .handCursor()
            .clickable(interactionSource = null, indication = rowPress(shape), role = Role.Button, onClick = onOpen)
            .padding(end = LunaSheetRowEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GitTick(
            when {
                !file.staged -> ToggleableState.Off
                unstaged -> ToggleableState.Indeterminate
                else -> ToggleableState.On
            },
            stringResource(Res.string.moon_workspace_git_stage_file, file.path), idle, busy, onTick,
        )
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, style = lunaRowWords, color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.MiddleEllipsis, modifier = Modifier.alignByBaseline())
                if (folder.isNotEmpty()) {
                    Text(folder, style = Theme[typography][bodySmall], color = Theme[colors][textMuted], maxLines = 1, overflow = TextOverflow.MiddleEllipsis, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
                }
            }
            GitFileWords(file, partly = file.staged && unstaged)
        }
    }
}

/** "Modified, 2 lines added, 1 line removed": what happened to a file. A conflict waits for the user, so it's in the eclipse's colour. */
@Composable
private fun GitFileWords(file: GitReviewFile, partly: Boolean) {
    val words = listOfNotNull(
        statusLabel(file.status),
        file.added.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.moon_workspace_git_lines_added, it, it) },
        file.removed.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.moon_workspace_git_lines_removed, it, it) },
        stringResource(Res.string.moon_workspace_git_partly).takeIf { partly },
    ).joinToString(", ")
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][if (file.status == "U") eclipse else textTertiary])
}

@Composable
private fun statusLabel(letter: String): String = stringResource(
    when (letter) {
        "?" -> Res.string.port4_gitreview4_status_untracked
        "A" -> Res.string.port4_gitreview4_status_added
        "D" -> Res.string.port4_gitreview4_status_deleted
        "R" -> Res.string.port4_gitreview4_status_renamed
        "U" -> Res.string.port4_gitreview4_status_conflict
        else -> Res.string.port4_gitreview4_status_modified
    },
)

/** A file's place in the next commit: an empty ring, a lit disc with a tick, or with a dash where only part of it goes in. It turns while the gateway stages it ([busy]). */
@Composable
private fun GitTick(state: ToggleableState, label: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Box(
        Modifier
            .width(TICK_COLUMN)
            .heightIn(min = 58.dp)
            .clip(shape)
            .handCursor(enabled)
            .triStateToggleable(state, interactionSource = null, indication = rowPress(shape), enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(start = LunaSheetRowEdge),
        contentAlignment = Alignment.CenterStart,
    ) {
        val lit = state != ToggleableState.Off
        Box(
            Modifier.size(24.dp).then(
                when {
                    busy -> Modifier
                    lit -> Modifier.background(Theme[colors][accent], CircleShape)
                    else -> Modifier.border(1.5.dp, Theme[colors][textMuted], CircleShape)
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                busy -> Spinner(Modifier.size(18.dp))
                lit -> UnstyledIcon(if (state == ToggleableState.On) Glyphs.Check else Glyphs.Minus, contentDescription = null, tint = Theme[colors][onAccent], modifier = Modifier.size(15.dp))
            }
        }
    }
}

/** A row's words start past its tick, on the line of the other lists' titles. */
private val TICK_COLUMN = 56.dp

/**
 * One file's page inside the sheet: its name, what changed in words, the diff itself in the room there is, and the key that
 * puts it in the next commit. A file changed on both sides of the index shows them one at a time, each with its own key.
 */
@Composable
private fun ColumnScope.GitFilePage(
    state: GitReviewState,
    status: GitStatus,
    file: GitReviewFile,
    compact: Boolean,
    onBack: () -> Unit,
    onAction: (GitAction) -> Unit,
    onDiff: (String, Boolean) -> Unit,
    onAsk: (GitAsk) -> Unit,
) {
    val unstaged = gitHasUnstaged(status, file) || !file.staged
    val sides = remember(file.staged, unstaged) { listOfNotNull(false.takeIf { unstaged }, true.takeIf { file.staged }) }
    var picked by remember(file.path) { mutableStateOf(sides.first()) }
    val staged = picked.takeIf { it in sides } ?: sides.first()
    val load = state.diffs[GitReviewModel.diffKey(file.path, staged)]
    // Read again too when the repository was, which lets go of the diffs it had; one that failed is tried once more.
    LaunchedEffect(file.path, staged, load == null) { if (load == null || load.error != null) onDiff(file.path, staged) }
    val (folder, name) = remember(file.path) { gitPathParts(file.path) }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = LunaSheetEdge), verticalAlignment = Alignment.CenterVertically) {
        PageBack(onBack)
        PageTitle(name, Theme[typography][heading], maxLines = 2, Modifier.weight(1f).padding(start = 2.dp))
    }
    Column(Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (folder.isNotEmpty() && !compact) Text(folder, style = Theme[typography][code], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        GitFileWords(file, partly = sides.size > 1)
    }
    if (sides.size > 1) {
        WordLine(
            sides.map { LineWord(it.toString(), stringResource(if (it) Res.string.port4_gitreview4_diff_staged else Res.string.port4_gitreview4_diff_unstaged)) },
            picked = staged.toString(), onPick = { picked = it.toBoolean() },
        )
    }
    val place = Modifier.weight(1f, fill = false).padding(horizontal = LunaSheetCardEdge)
    val diff = load?.text
    val error = load?.error
    when {
        error != null -> CopyableOnDesktop { Text(error, style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = Modifier.padding(horizontal = LunaSheetEdge, vertical = 14.dp)) }
        diff == null -> LunaSheetSkeleton(rows = 3)
        diff.isBlank() -> Text(stringResource(Res.string.port4_gitreview4_diff_empty), style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.padding(horizontal = LunaSheetEdge, vertical = 14.dp))
        else -> GitDiffView(diff, file.path, place)
    }
    Column(Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GitMessages(state)
        Button(
            stringResource(if (staged) Res.string.port4_gitreview4_unstage else Res.string.port4_gitreview4_stage),
            onClick = { onAction(if (staged) GitAction.Unstage(file.path) else GitAction.Stage(file.path)) },
            modifier = Modifier.fillMaxWidth(),
            variant = if (staged) ButtonVariant.Secondary else ButtonVariant.Primary,
            size = if (compact) ButtonSize.Small else ButtonSize.Large,
            enabled = state.idle,
            loading = state.busy == GitAction.Stage(file.path) || state.busy == GitAction.Unstage(file.path),
        )
        // A new file that is staged was never committed: the gateway can't throw it away until it's out of the index.
        if (file.status == "A") Text(stringResource(Res.string.port4_gitreview4_staged_new_note), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        else DangerWords(stringResource(Res.string.port4_gitreview4_discard), { onAsk(GitAsk.Discard(file.path)) }, enabled = state.idle)
    }
}

@Composable
private fun GitBranches(state: GitReviewState, onAsk: (GitAsk) -> Unit) {
    val branches = state.branches ?: return LunaSheetSkeleton(rows = 3)
    if (branches.isEmpty()) {
        LunaSheetEmpty(Glyphs.GitBranch, stringResource(Res.string.port4_gitreview4_branches_empty), tint = Theme[colors][tintSilver])
        return
    }
    val current = state.status?.branch
    val (remote, local) = branches.partition { it.isRemote }
    GitBranchGroup(stringResource(Res.string.port4_gitreview4_branches_local), local, current, state.idle, onAsk)
    GitBranchGroup(stringResource(Res.string.port4_gitreview4_branches_remote), remote, current, false, onAsk)
}

/** Branches by name, the one checked out here with a full moon, one checked out in another worktree with half of one. A tap asks to switch. */
@Composable
private fun GitBranchGroup(words: String, branches: List<GitBranchInfo>, current: String?, idle: Boolean, onAsk: (GitAsk) -> Unit) {
    if (branches.isEmpty()) return
    LunaSheetGroup(words, count = branches.size) {
        branches.forEach { branch ->
            val here = branch.name == current && !branch.isRemote
            val elsewhere = branch.checkedOut && !here && branch.worktreePath != null
            // A branch checked out in another worktree can't be switched to here; a remote one isn't a local branch.
            val switchable = idle && !here && !branch.isRemote && !branch.checkedOut
            LunaSheetRow(
                branch.name,
                subtitle = listOfNotNull(
                    stringResource(Res.string.port4_gitreview4_current_tag).takeIf { here },
                    stringResource(Res.string.port4_gitreview4_default_tag).takeIf { branch.isDefault },
                    stringResource(Res.string.port4_gitreview4_remote_branch).takeIf { branch.isRemote },
                    if (elsewhere) stringResource(Res.string.port4_gitreview4_in_worktree, branch.worktreePath.orEmpty()) else null,
                ).joinToString(", ").ifEmpty { null },
                titleMaxLines = 2,
                subtitleMaxLines = 2,
                onClick = if (switchable) ({ onAsk(GitAsk.Switch(branch.name)) }) else null,
                leading = { GitMoon(if (here) 1f else if (elsewhere) 0.5f else 0f, lit = here) },
            )
        }
    }
}

/** The mark of a branch or a worktree, in the column the other rows have theirs in. */
@Composable
private fun GitMoon(amount: Float, lit: Boolean) {
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { PhaseMark(amount, size = 14.dp, tone = if (lit) PhaseTone.Lit else PhaseTone.Quiet) }
}

@Composable
private fun GitWorktrees(state: GitReviewState, onAsk: (GitAsk) -> Unit) {
    val trees = state.worktrees ?: return LunaSheetSkeleton(rows = 2)
    LunaSheetCard { trees.forEach { GitWorktreeRow(it, state.idle, onAsk) } }
}

@Composable
private fun GitWorktreeRow(tree: GitWorktree, idle: Boolean, onAsk: (GitAsk) -> Unit) {
    val branch = if (tree.detached) stringResource(Res.string.port4_gitreview4_worktree_detached) else tree.branch.orEmpty()
    val kind = when {
        tree.isMain -> stringResource(Res.string.port4_gitreview4_worktree_main)
        tree.locked -> stringResource(Res.string.port4_gitreview4_worktree_locked)
        else -> null
    }
    LunaSheetRow(
        tree.path.trimEnd('/').substringAfterLast('/').ifEmpty { tree.path },
        subtitle = listOf(listOfNotNull(branch.ifBlank { null }, kind).joinToString(", "), tree.path).filter { it.isNotBlank() }.joinToString("\n"),
        titleMaxLines = 2,
        subtitleMaxLines = 3,
        leading = { GitMoon(if (tree.isMain) 1f else 0f, lit = tree.isMain) },
        // The main folder and a locked one can't be removed.
        trailing = if (kind == null) {
            { DangerWords(stringResource(Res.string.port4_gitreview4_remove), { onAsk(GitAsk.RemoveWorktree(tree.path)) }, enabled = idle) }
        } else null,
    )
}

/**
 * What the list shown leads to, under it: for the changes, the words the next commit goes by and one lit key that says what
 * it will do ([gitNext]), with the other ways on quietly beneath; for the worktrees, a new one. How the last action went
 * stands over it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GitFoot(
    state: GitReviewState,
    status: GitStatus,
    tab: GitReviewTab,
    message: TextFieldState,
    compact: Boolean,
    onAction: (GitAction) -> Unit,
    onAsk: (GitAsk) -> Unit,
) {
    val size = if (compact) ButtonSize.Medium else ButtonSize.Large
    val wide = Modifier.fillMaxWidth()
    Column(Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GitMessages(state)
        if (tab == GitReviewTab.Worktrees) {
            Button(stringResource(Res.string.port4_gitreview4_new_worktree), { onAsk(GitAsk.AddWorktree) }, wide, size = size, enabled = state.idle, loading = state.busy is GitAction.AddWorktree)
        }
        if (tab != GitReviewTab.Changes) return@Column
        val target = state.pushTarget as? GitPushTarget.Known
        val next = gitNext(state)
        val push = { target?.let { onAsk(GitAsk.Push(it)) } ?: Unit }
        val pull = { target?.let { onAsk(GitAsk.PullRequest(it)) } ?: Unit }
        when (next) {
            GitNext.Commit -> {
                val plan = remember(status) { status.commitPlan() }
                val clash = status.conflicted > 0
                TextField(
                    message,
                    modifier = wide,
                    label = stringResource(Res.string.moon_workspace_git_what_changed),
                    placeholder = stringResource(Res.string.port4_gitreview4_commit_hint),
                    supportingText = stringResource(
                        when {
                            clash -> Res.string.moon_workspace_git_conflicts
                            plan.stagesEverything -> Res.string.port4_gitreview4_commit_everything
                            else -> Res.string.port4_gitreview4_commit_staged
                        },
                    ),
                    singleLine = false,
                    maxLines = if (compact) 2 else 4,
                )
                Button(
                    pluralStringResource(Res.plurals.port4_gitreview4_commit_count, plan.count, plan.count),
                    onClick = { onAction(GitAction.Commit(message.text.toString().trim())) },
                    modifier = wide, size = size, enabled = state.idle && !clash && message.text.isNotBlank(), loading = state.busy is GitAction.Commit,
                )
            }
            GitNext.Push -> Button(stringResource(Res.string.port4_gitreview4_push_button, target?.remote.orEmpty()), push, wide, size = size, enabled = state.idle, loading = state.busy is GitAction.Push)
            GitNext.PullRequest -> Button(stringResource(Res.string.port4_gitreview4_create_pr), pull, wide, size = size, enabled = state.idle, loading = state.busy is GitAction.CreatePullRequest)
            GitNext.Nothing -> Unit
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            if (next != GitNext.Push) {
                WordKey(stringResource(Res.string.port4_gitreview4_push), push, enabled = state.idle && target != null, loading = state.busy is GitAction.Push)
            }
            if (next != GitNext.PullRequest) {
                WordKey(stringResource(Res.string.port4_gitreview4_create_pr), pull, enabled = state.idle && gitCanOpenPullRequest(state), loading = state.busy is GitAction.CreatePullRequest)
            }
        }
    }
}

/** How the last action went, read aloud when it comes: Git's own words when it failed, else what is done. */
@Composable
private fun GitMessages(state: GitReviewState) {
    val error = state.error?.takeIf { it.isNotBlank() && state.refusedRemoval == null }
    val done = when (val notice = state.notice) {
        GitNotice.Committed -> stringResource(Res.string.port4_gitreview4_notice_committed)
        is GitNotice.Pushed -> stringResource(Res.string.port4_gitreview4_notice_pushed, notice.remote)
        is GitNotice.PullRequestOpened -> stringResource(Res.string.port4_gitreview4_notice_pr) + if (notice.url.isNotBlank()) " " + notice.url else ""
        is GitNotice.Switched -> stringResource(Res.string.port4_gitreview4_notice_switched, notice.branch)
        is GitNotice.WorktreeAdded -> stringResource(Res.string.port4_gitreview4_notice_wt_added, notice.path)
        GitNotice.WorktreeRemoved -> stringResource(Res.string.port4_gitreview4_notice_wt_removed)
        null -> null
    }
    if (error == null && done == null) return
    CopyableOnDesktop {
        Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (error != null) Text(error, style = Theme[typography][bodySmall], color = Theme[colors][danger], maxLines = 6, overflow = TextOverflow.Ellipsis)
            if (done != null) Text(done, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
    }
}

/** Every confirm dialog, and the two questions the gateway's answer raises (low disk, a refused worktree removal). */
@Composable
private fun GitReviewDialogs(
    state: GitReviewState,
    ask: GitAsk?,
    compact: Boolean,
    onClose: () -> Unit,
    onAction: (GitAction) -> Unit,
    onDismissMessages: () -> Unit,
) {
    val files = state.files.orEmpty()
    fun go(action: GitAction) {
        onClose()
        onAction(action)
    }
    when (ask) {
        is GitAsk.Discard -> DiscardDialog(files, ask.file, compact, onClose) { go(GitAction.Discard(ask.file)) }
        is GitAsk.Push -> Confirm(
            title = stringResource(Res.string.port4_gitreview4_push_title),
            message = stringResource(if (ask.target.upstream != null) Res.string.port4_gitreview4_push_body_upstream else Res.string.port4_gitreview4_push_body_new),
            confirm = stringResource(Res.string.port4_gitreview4_push_button, ask.target.remote),
            compact = compact, onClose = onClose, onConfirm = { go(GitAction.Push(ask.target)) },
        ) {
            Destination(ask.target, upstream = ask.target.upstream ?: "${ask.target.remote}/${ask.target.branch}", newUpstream = ask.target.upstream == null)
        }
        is GitAsk.PullRequest -> Confirm(
            title = stringResource(Res.string.port4_gitreview4_pr_title),
            message = stringResource(Res.string.port4_gitreview4_pr_body),
            confirm = stringResource(Res.string.port4_gitreview4_create_pr),
            compact = compact, onClose = onClose, onConfirm = { go(GitAction.CreatePullRequest(ask.target)) },
        ) {
            Destination(ask.target)
        }
        is GitAsk.Switch -> Confirm(
            title = stringResource(Res.string.port4_gitreview4_switch_title, ask.branch),
            message = stringResource(Res.string.port4_gitreview4_switch_body),
            confirm = stringResource(Res.string.port4_gitreview4_switch_button),
            compact = compact, onClose = onClose, onConfirm = { go(GitAction.SwitchBranch(ask.branch)) },
        )
        GitAsk.AddWorktree -> AddWorktreeDialog(compact, onClose) { name -> go(GitAction.AddWorktree(name)) }
        is GitAsk.RemoveWorktree -> Confirm(
            title = stringResource(Res.string.port4_gitreview4_remove_title, ask.path.trimEnd('/').substringAfterLast('/')),
            message = stringResource(Res.string.port4_gitreview4_remove_body),
            confirm = stringResource(Res.string.port4_gitreview4_remove_button),
            compact = compact, onClose = onClose, danger = true, onConfirm = { go(GitAction.RemoveWorktree(ask.path, force = false)) },
        ) {
            PathLine(ask.path)
        }
        null -> Unit
    }
    state.lowDiskWorktree?.let { refused ->
        Confirm(
            title = stringResource(Res.string.port4_gitreview4_lowdisk_title),
            message = stringResource(Res.string.port4_gitreview4_lowdisk_body),
            confirm = stringResource(Res.string.port4_gitreview4_lowdisk_button),
            compact = compact, onClose = onDismissMessages,
            onConfirm = { onDismissMessages(); onAction(refused.copy(ignoreDiskSpace = true)) },
        )
    }
    state.refusedRemoval?.let { refused ->
        Confirm(
            title = stringResource(Res.string.port4_gitreview4_force_title),
            message = stringResource(Res.string.port4_gitreview4_force_git_says),
            confirm = stringResource(Res.string.port4_gitreview4_force_button),
            compact = compact, onClose = onDismissMessages, danger = true,
            warning = stringResource(Res.string.port4_gitreview4_undo_never),
            onConfirm = { onDismissMessages(); onAction(refused.copy(force = true)) },
        ) {
            Text(
                state.error.orEmpty(),
                style = Theme[typography][code], color = Theme[colors][textSecondary], maxLines = 4, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().background(Theme[colors][well], RoundedCornerShape(Theme[radii][radiusMedium])).padding(horizontal = 14.dp, vertical = 10.dp),
            )
            DangerLine(stringResource(Res.string.port4_gitreview4_force_lost))
        }
    }
}

/**
 * Git review's confirm dialog: [warning] first, in the danger's words, when the action can't be undone, then [message] and
 * what it is about ([content]), and Cancel and [confirm] as two keys of one size.
 */
@Composable
private fun Confirm(
    title: String,
    message: String?,
    confirm: String,
    compact: Boolean,
    onClose: () -> Unit,
    onConfirm: () -> Unit,
    danger: Boolean = false,
    enabled: Boolean = true,
    warning: String? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val size = if (compact) ButtonSize.Small else ButtonSize.Medium
    Dialog(
        visible = true,
        onDismissRequest = onClose,
        title = title,
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onClose, variant = ButtonVariant.Secondary, size = size, modifier = Modifier.weight(1f))
            Button(confirm, onClick = onConfirm, variant = if (danger) ButtonVariant.Danger else ButtonVariant.Primary, size = size, enabled = enabled, modifier = Modifier.weight(1f))
        },
        content = {
            Column(Modifier.weight(1f, fill = false).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp)) {
                if (warning != null) DangerLine(warning)
                if (message != null) DialogNote(message)
                content()
            }
        },
    )
}

/** Discarding one file or all of them: what goes back to the last commit, what is deleted for good, and what stays. */
@Composable
private fun DiscardDialog(files: List<GitReviewFile>, file: String?, compact: Boolean, onClose: () -> Unit, onConfirm: () -> Unit) {
    val plan = discardPlan(files, file)
    val one = plan.deleted.singleOrNull()?.takeIf { file != null }
    val undo = stringResource(Res.string.port4_gitreview4_undo_never)
    val linesLost = stringResource(Res.string.port4_gitreview4_fact_lines)
    when {
        file != null && one != null -> Confirm(
            title = stringResource(Res.string.port4_gitreview4_delete_title, file),
            message = stringResource(Res.string.port4_gitreview4_delete_body),
            confirm = stringResource(Res.string.port4_gitreview4_delete_button),
            compact = compact, onClose = onClose, danger = true, warning = undo, onConfirm = onConfirm,
        ) {
            LossLine(linesLost, plan.linesLost)
        }
        file != null -> {
            val restored = plan.restored.singleOrNull()
            Confirm(
                title = stringResource(Res.string.port4_gitreview4_discard_title, file),
                message = listOfNotNull(
                    stringResource(Res.string.port4_gitreview4_discard_body),
                    if (restored?.staged == true) stringResource(Res.string.port4_gitreview4_discard_staged_one) else null,
                    if (restored?.status == "D") stringResource(Res.string.port4_gitreview4_discard_back_one) else null,
                ).joinToString(" "),
                confirm = stringResource(Res.string.port4_gitreview4_discard_button),
                compact = compact, onClose = onClose, danger = true, warning = undo, onConfirm = onConfirm,
            ) {
                LossLine(linesLost, plan.linesLost)
            }
        }
        else -> {
            val count = plan.restored.size + plan.deleted.size
            val also = listOfNotNull(
                if (plan.restored.any { it.staged }) stringResource(Res.string.port4_gitreview4_discard_all_staged) else null,
                if (plan.restored.any { it.status == "D" }) stringResource(Res.string.port4_gitreview4_discard_all_back) else null,
            )
            Confirm(
                title = stringResource(Res.string.port4_gitreview4_discard_all_title),
                message = null,
                confirm = pluralStringResource(Res.plurals.port4_gitreview4_discard_count, count, count),
                compact = compact, onClose = onClose, danger = true, enabled = !plan.empty, warning = undo, onConfirm = onConfirm,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (plan.restored.isNotEmpty()) LossLine(stringResource(Res.string.port4_gitreview4_fact_reverted), plan.restored.size)
                    LossLine(linesLost, plan.linesLost)
                    if (plan.deleted.isNotEmpty()) LossLine(stringResource(Res.string.port4_gitreview4_fact_deleted), plan.deleted.size)
                }
                if (plan.deleted.isNotEmpty()) {
                    DialogNote(stringResource(Res.string.port4_gitreview4_discard_all_delete))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        plan.deleted.take(LISTED_FILES).forEach { PathLine(it.path) }
                        val more = plan.deleted.size - LISTED_FILES
                        if (more > 0) DialogNote(stringResource(Res.string.port4_gitreview4_more, more))
                    }
                }
                if (also.isNotEmpty()) DialogNote(also.joinToString(" "))
                if (plan.kept.isNotEmpty()) DialogNote(stringResource(Res.string.port4_gitreview4_discard_all_keep, plan.kept.size))
            }
        }
    }
}

/** How many file names a dialog lists before it only counts them. */
private const val LISTED_FILES = 3

@Composable
private fun AddWorktreeDialog(compact: Boolean, onClose: () -> Unit, onConfirm: (String?) -> Unit) {
    val field = rememberTextFieldState()
    Confirm(
        title = stringResource(Res.string.port4_gitreview4_new_worktree),
        message = stringResource(Res.string.port4_gitreview4_add_body),
        confirm = stringResource(Res.string.port4_gitreview4_add_button),
        compact = compact,
        onClose = onClose,
        onConfirm = { onConfirm(field.text.toString().trim().ifEmpty { null }) },
    ) {
        TextField(field, label = stringResource(Res.string.port4_gitreview4_add_name), modifier = Modifier.fillMaxWidth())
    }
}

/** Where a push goes: the branch, the remote, its URL and the upstream, each under its name. */
@Composable
private fun Destination(target: GitPushTarget.Known, upstream: String? = null, newUpstream: Boolean = false) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DestinationLine(stringResource(Res.string.port4_gitreview4_fact_branch), target.branch)
        DestinationLine(stringResource(Res.string.port4_gitreview4_fact_remote), target.remote)
        DestinationLine(stringResource(Res.string.port4_gitreview4_fact_url), target.url)
        if (upstream != null) {
            DestinationLine(stringResource(if (newUpstream) Res.string.port4_gitreview4_fact_new_upstream else Res.string.port4_gitreview4_fact_upstream), upstream)
        }
    }
}

@Composable
private fun DestinationLine(name: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, modifier = Modifier.width(88.dp).alignByBaseline())
        Text(value, style = Theme[typography][code], color = Theme[colors][text], maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).alignByBaseline())
    }
}

/** What is gone for good, in the danger's colour. */
@Composable
private fun DangerLine(words: String) {
    Text(words, style = Theme[typography][body].copy(fontWeight = FontWeight.Medium), color = Theme[colors][danger])
}

/** How much of something goes, its number at the line's end where the others' are. */
@Composable
private fun LossLine(name: String, count: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f).alignByBaseline())
        Text(count.toString(), style = Theme[typography][body].copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), color = Theme[colors][text], singleLine = true, modifier = Modifier.alignByBaseline())
    }
}

/** A path on one line, its last folder's name kept in view. */
@Composable
private fun PathLine(path: String) {
    Text(path, style = Theme[typography][code], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
}

@Composable
private fun DialogNote(words: String) {
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
}
