package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.skilltools.CuratorState
import dev.hermeskotlin.core.skilltools.CuratorStatus
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmSheet
import dev.hermeskotlin.ui.admin.AdminLoadError
import dev.hermeskotlin.ui.admin.AdminLoading
import dev.hermeskotlin.ui.admin.AdminNews
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.admin.AdminPage
import dev.hermeskotlin.ui.admin.AdminPageKey
import dev.hermeskotlin.ui.admin.AdminStatementLoading
import dev.hermeskotlin.ui.admin.AdminWell
import dev.hermeskotlin.ui.admin.noticeText
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.workspace.WordKey
import dev.hermeskotlin.ui.workspace.rowPress
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** How the tidying of the skills stands: what its line in the list and its page say first. */
internal enum class CuratorStands { Running, Off, Paused, Never, Tidied }

/** A pass that is [running] comes before whether more may follow, and that before what the last one did. */
internal fun curatorStands(status: CuratorStatus, running: Boolean): CuratorStands = when {
    running -> CuratorStands.Running
    status.state == CuratorState.Off -> CuratorStands.Off
    status.state == CuratorState.Paused -> CuratorStands.Paused
    status.lastRunAt == null -> CuratorStands.Never
    else -> CuratorStands.Tidied
}

/** The curator of [profile]'s skills, one and the same for its line in the list and for its page over it. */
@Composable
internal fun curatorModel(profile: String?): CuratorViewModel = koinViewModel(key = "st3-curator-${profile ?: "default"}")

/** What became of the tidying, as a sentence among the skills with its day at the other margin. A tap opens its page, which has the hour. */
@Composable
internal fun CuratorLine(state: CuratorUiState, onOpen: () -> Unit, onRetry: () -> Unit) {
    val status = state.status
    if (status == null) {
        val error = state.loadError ?: return AdminStatementLoading()
        Column(Modifier.padding(horizontal = LunaRowInset)) {
            AdminOutcome(noticeText(error), running = false, failed = true)
            WordKey(stringResource(Res.string.app_try_again), onClick = onRetry)
        }
        return
    }
    val stands = curatorStands(status, state.run?.running == true)
    val rhythm = if (stands == CuratorStands.Off || stands == CuratorStands.Paused) null else curatorRhythm(status)
    // Only beside the words that say it happened: next to any others it would seem to be when they came true.
    val day = if (stands == CuratorStands.Tidied) status.lastRunEpochSeconds?.let { dayHeading(it.toLong()) } else null
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .handCursor()
            .clickable(interactionSource = null, indication = rowPress(shape), role = Role.Button, onClick = onOpen)
            .heightIn(min = PageRowLeast)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stands.words(), style = Theme[typography][section], color = Theme[colors][text])
            if (rhythm != null) Text(rhythm, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        if (day != null) Text(day, style = Theme[typography][caption], color = Theme[colors][textTertiary])
        stands.Mark()
    }
}

/**
 * The curator's page: what it is for and how it stands, a pass at once, whether it may go on and whether it may merge
 * with the model, each asked about first, and the terms it goes by.
 */
@Composable
internal fun CuratorPage(model: CuratorViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    AdminPage(stringResource(Res.string.st3_curator_title), onBack, onRefresh = model::refresh) {
        AdminNews(notice)
        val status = state.status
        if (status == null) {
            val error = state.loadError
            if (error != null) AdminLoadError(error, model::refresh) else AdminLoading()
            return@AdminPage
        }
        val running = state.run?.running == true
        PageSentence(curatorStands(status, running).words())
        PageParagraph(stringResource(Res.string.moon_skills_curator_what))
        val runAsk = AdminAsk(
            stringResource(Res.string.st3_curator_run),
            stringResource(if (state.consolidate == true) Res.string.st3_curator_run_ask_merge else Res.string.st3_curator_run_ask),
            stringResource(Res.string.st3_curator_run_confirm),
        ) { model.runNow() }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AdminPageKey(
                stringResource(if (running) Res.string.st3_curator_running else Res.string.st3_curator_run), onClick = { confirm.ask(runAsk) },
                enabled = status.enabled && !running && busy == null, loading = running || busy == "run", icon = Glyphs.Play,
            )
            state.run?.lines?.takeIf { it.isNotEmpty() }?.let { AdminWell(it) }
        }
        val pauseTitle = stringResource(Res.string.st3_curator_pause)
        val pauseAsk = AdminAsk(pauseTitle, stringResource(Res.string.st3_curator_pause_ask), stringResource(Res.string.st3_curator_pause_confirm)) { model.setPaused(true) }
        val resumeAsk = AdminAsk(stringResource(Res.string.st3_curator_resume), stringResource(Res.string.st3_curator_resume_ask), stringResource(Res.string.st3_curator_resume_confirm)) { model.setPaused(false) }
        val mergeTitle = stringResource(Res.string.st3_curator_merge)
        val mergeAsk = AdminAsk(mergeTitle, stringResource(Res.string.st3_curator_merge_on_ask), stringResource(Res.string.st3_curator_merge_on_confirm)) { model.setConsolidate(true) }
        val keepAsk = AdminAsk(mergeTitle, stringResource(Res.string.st3_curator_merge_off_ask), stringResource(Res.string.st3_curator_merge_off_confirm)) { model.setConsolidate(false) }
        val merging = state.consolidate
        LunaGroup(title = null) {
            SwitchRow(
                pauseTitle, stringResource(Res.string.st3_curator_pause_detail), checked = status.paused,
                onCheckedChange = { on -> confirm.ask(if (on) pauseAsk else resumeAsk) }, enabled = status.enabled && busy == null,
            )
            if (merging != null) {
                Divider()
                SwitchRow(
                    mergeTitle, stringResource(Res.string.st3_curator_merge_detail), checked = merging,
                    onCheckedChange = { on -> confirm.ask(if (on) mergeAsk else keepAsk) }, enabled = busy == null,
                )
            }
        }
        PagePart(stringResource(Res.string.moon_skills_curator_terms)) { CuratorTerms(status) }
    }
    AdminConfirmSheet(confirm)
}

@Composable
private fun CuratorStands.words(): String = stringResource(
    when (this) {
        CuratorStands.Running -> Res.string.moon_skills_curator_running
        CuratorStands.Off -> Res.string.moon_skills_curator_off
        CuratorStands.Paused -> Res.string.moon_skills_curator_paused
        CuratorStands.Never -> Res.string.moon_skills_curator_never
        CuratorStands.Tidied -> Res.string.moon_skills_curator_tidied
    },
)

@Composable
private fun CuratorStands.Mark() = when (this) {
    CuratorStands.Running -> PhaseMark(0.5f, tone = PhaseTone.Working)
    CuratorStands.Tidied -> PhaseMark(1f, tone = PhaseTone.Lit)
    CuratorStands.Off, CuratorStands.Paused, CuratorStands.Never -> PhaseMark(0f, tone = PhaseTone.Quiet)
}

/** How often it comes by, in a sentence; null where the gateway doesn't say. */
@Composable
private fun curatorRhythm(status: CuratorStatus): String? {
    val hours = status.intervalHours?.takeIf { it >= 1 } ?: return null
    val days = wholeDays(hours) ?: return pluralStringResource(Res.plurals.moon_skills_curator_hours, hours.toInt(), hours.toInt())
    return pluralStringResource(Res.plurals.moon_skills_curator_days, days, days)
}

/** [hours] in days where they come out even. */
private fun wholeDays(hours: Double): Int? = (hours / 24).takeIf { it >= 1 && it % 1.0 == 0.0 }?.toInt()

/** What the curator goes by, as far as the gateway names it. */
@Composable
private fun CuratorTerms(status: CuratorStatus) {
    Column {
        status.intervalHours?.let { hours ->
            val days = wholeDays(hours)
            PageFact(
                stringResource(Res.string.moon_skills_curator_often),
                if (days != null) pluralStringResource(Res.plurals.st3_curator_every_days, days, days) else pluralStringResource(Res.plurals.st3_curator_every_hours, hours.toInt(), hours.toInt()),
            )
        }
        val last = status.lastRunAt
        PageFact(
            stringResource(Res.string.moon_skills_curator_last),
            if (last == null) stringResource(Res.string.st3_curator_never_run) else messageTime(status.lastRunEpochSeconds, uses24HourClock()).ifEmpty { last },
        )
        status.minIdleHours?.let { PageFact(stringResource(Res.string.moon_skills_curator_quiet), stringResource(Res.string.moon_skills_hours, formatHours(it))) }
        status.staleAfterDays?.let { PageFact(stringResource(Res.string.moon_skills_curator_stale), pluralStringResource(Res.plurals.moon_skills_days, it, it)) }
        status.archiveAfterDays?.let { PageFact(stringResource(Res.string.moon_skills_curator_archive), pluralStringResource(Res.plurals.moon_skills_days, it, it)) }
    }
}

private fun formatHours(hours: Double): String = if (hours % 1.0 == 0.0) hours.toInt().toString() else ((hours * 10).toInt() / 10.0).toString()
