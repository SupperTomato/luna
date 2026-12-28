package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.inbox.Follow
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.bots.RadioMark
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.readableScheduleText
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

/** Whose reports are being chosen for: one [job]'s, or with none every job's at once. */
private data class FollowTarget(val job: CronJob?)

/**
 * What holds for every job on one pane, then the jobs on another, each a line that says what its reports do here and
 * opens the three things they can do.
 */
@Composable
internal fun FollowView(state: InboxUiState, viewModel: InboxActions) {
    LunaPageHead(
        stringResource(Res.string.inbox_follow_title),
        onBack = viewModel::closeJobs,
        subtitle = stringResource(if (isDesktop) Res.string.inbox_follow_subtitle_computer else Res.string.inbox_follow_subtitle_phone),
        large = false,
    )
    val jobs = state.jobs
    if (state.jobsLoading && jobs.isEmpty()) {
        LunaFeedSkeleton(cards = 1, rows = 5)
        return
    }
    // A save replaces all this phone follows on the gateway, so nothing changes until that has been read.
    val enabled = state.canEditFollowing
    val idle = if (enabled) Modifier else Modifier.alpha(0.45f).semantics { disabled() }
    var choosing by remember { mutableStateOf<FollowTarget?>(null) }
    Box(Modifier.fillMaxSize().verticalScrollWithBar().padding(lunaFeedPadding())) {
        LunaStack {
            // What this phone follows couldn't be read (or a save's outcome is unknown): the page waits, with a retry.
            state.followingError?.let { LunaFeedNotice(it.text(), stringResource(Res.string.inbox_try_again), onAction = viewModel::chooseJobs) }
            LunaGroup(null) {
                LunaValueRow(
                    stringResource(Res.string.inbox_all_jobs), stringResource(Res.string.inbox_all_jobs_detail), followWords(state.following.default),
                    onClick = { if (enabled) choosing = FollowTarget(null) }, idle,
                )
                Divider()
                SwitchRow(
                    stringResource(Res.string.inbox_failures), stringResource(Res.string.inbox_failures_detail),
                    checked = state.following.failures, onCheckedChange = viewModel::setFailures, enabled = enabled,
                )
            }
            if (jobs.isNotEmpty()) LunaGroup(stringResource(Res.string.inbox_jobs)) {
                for (job in jobs) {
                    LunaValueRow(job.displayName, job.runsWhen(), followWords(state.following.of(job.id)), onClick = { if (enabled) choosing = FollowTarget(job) }, idle)
                    Divider()
                }
            }
        }
    }
    FollowSheet(choosing, state, onDismiss = { choosing = null }) { job, follow ->
        if (job == null) viewModel.setAll(follow) else viewModel.setFollow(job, follow)
        // Which of the reports notify is there to choose next; there is nothing more to say about the others.
        if (job == null || follow != Follow.Notify) choosing = null
    }
}

/**
 * What a job's reports can do on this phone, one of three; under Notify, which of them do (Notify3CronPattern.kt). With no
 * job it is chosen for all of them: a job set differently afterwards keeps its own until this is changed again.
 */
@Composable
private fun FollowSheet(target: FollowTarget?, state: InboxUiState, onDismiss: () -> Unit, onPick: (CronJob?, Follow) -> Unit) {
    // Kept while the sheet slides away, so it doesn't empty as it goes.
    var shown by remember { mutableStateOf(target) }
    if (target != null) shown = target
    BottomSheet(visible = target != null, onDismiss = onDismiss) {
        val job = (shown ?: return@BottomSheet).job
        val current = if (job == null) state.following.default else state.following.of(job.id)
        SheetHeader(job?.displayName ?: stringResource(Res.string.inbox_all_jobs), job?.runsWhen())
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar().padding(horizontal = LunaFeedEdge)) {
            Column(Modifier.selectableGroup()) {
                for (follow in Follow.entries) FollowOption(follow, ofAll = job == null, selected = follow == current, enabled = state.canEditFollowing, onPick = { onPick(job, follow) })
            }
            if (job != null && current == Follow.Notify) Notify3CronPatternRow(job)
        }
    }
}

/** One of the three, with what it means for a single job's reports; the sheet of all jobs has said that already. */
@Composable
private fun FollowOption(follow: Follow, ofAll: Boolean, selected: Boolean, enabled: Boolean, onPick: () -> Unit) {
    val name = if (!ofAll) followWords(follow) else stringResource(
        when (follow) {
            Follow.Off -> Res.string.inbox_all_off
            Follow.Quiet -> Res.string.inbox_all_in_inbox
            Follow.Notify -> Res.string.inbox_all_notify
        },
    )
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor(enabled)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onPick)
            .heightIn(min = 52.dp)
            .padding(horizontal = LunaFeedInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioMark(selected)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(name, style = lunaRowWords, color = Theme[colors][text])
            if (!ofAll) {
                val means = when (follow) {
                    Follow.Off -> Res.string.moon_feed_follow_off_detail
                    Follow.Quiet -> Res.string.moon_feed_follow_inbox_detail
                    Follow.Notify -> Res.string.moon_feed_follow_notify_detail
                }
                Text(stringResource(means), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
    }
}

/** What a job's reports do here, in a word. */
@Composable
private fun followWords(follow: Follow): String = stringResource(
    when (follow) {
        Follow.Off -> Res.string.inbox_follow_off
        Follow.Quiet -> Res.string.inbox_title
        Follow.Notify -> Res.string.inbox_follow_notify
    },
)

/** When a job runs, in words, if the gateway says so. */
@Composable
private fun CronJob.runsWhen(): String? = scheduleDisplay.takeIf { it.isNotBlank() && it != "?" }?.let { readableScheduleText(it) }
