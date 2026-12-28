package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import dev.hermeskotlin.core.cron.CronAdvanced
import dev.hermeskotlin.core.cron.CronAdvancedProblem
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.cron.CronMonitorMode
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The job form's Advanced section: a pre-run script, or a script-only job with no agent, a change monitor that skips runs
 * while a script's or a page's output stays the same, the skills to load, and whether each run sees the last one's
 * output. Text fields are kept here as the form's own three are on the view model; [snapshot] is what they say now.
 */
class CronAdvancedForm {
    val script = TextFieldState()
    val skills = TextFieldState()
    val monitorScript = TextFieldState()
    val monitorUrl = TextFieldState()
    var runsAgent by mutableStateOf(true)
    var continuity by mutableStateOf(false)
    var monitorMode by mutableStateOf(CronMonitorMode.None)
    var expanded by mutableStateOf(false)

    /** Other jobs whose output joins this one's runs: kept as they were, since the form doesn't show them. */
    private var otherContext: List<String> = emptyList()

    /** What the form opened with, to send an edit only what changed. */
    var opened: CronAdvanced = CronAdvanced()
        private set

    /** Fills the form from [job], or empties it for a new one; it opens when any field is in use. */
    fun load(job: CronJob?) {
        val fields = job?.let(CronAdvanced::of) ?: CronAdvanced()
        opened = fields
        script.setTextAndPlaceCursorAtEnd(fields.script)
        skills.setTextAndPlaceCursorAtEnd(fields.skills.joinToString(", "))
        monitorScript.setTextAndPlaceCursorAtEnd(fields.monitorScript)
        monitorUrl.setTextAndPlaceCursorAtEnd(fields.monitorUrl)
        runsAgent = fields.runsAgent
        continuity = fields.continuity
        monitorMode = fields.monitorMode
        otherContext = fields.otherContext
        expanded = fields.inUse
    }

    fun snapshot(): CronAdvanced = CronAdvanced(
        script = script.text.toString().trim(),
        runsAgent = runsAgent,
        skills = CronAdvanced.parseSkills(skills.text.toString()),
        continuity = continuity,
        otherContext = otherContext,
        monitorMode = monitorMode,
        monitorScript = monitorScript.text.toString().trim(),
        monitorUrl = monitorUrl.text.toString().trim(),
    )
}

/** The words for a problem the advanced fields have, for the form's error line. */
internal fun CronAdvancedProblem.message(): StringResource = when (this) {
    CronAdvancedProblem.ScriptOnlyNeedsScript -> Res.string.af2_cron_needs_script
    CronAdvancedProblem.NeedsPrompt -> Res.string.sessions_job_needs_prompt
    CronAdvancedProblem.MonitorNeedsScript -> Res.string.af2_cron_monitor_needs_script
    CronAdvancedProblem.MonitorNeedsUrl -> Res.string.af2_cron_monitor_needs_url
}

/** The Advanced section, folded until opened (open already when the job uses any of it). What only an agent's run has goes with the agent. */
@Composable
internal fun CronAdvancedSection(form: CronAdvancedForm, enabled: Boolean) {
    JobFold(
        stringResource(Res.string.af2_cron_advanced),
        stringResource(Res.string.luna_scheduled_advanced_detail),
        open = form.expanded,
        onToggle = { form.expanded = !form.expanded },
    ) {
        JobField(
            form.script,
            label = stringResource(Res.string.af2_cron_script),
            placeholder = "check_inbox.py",
            enabled = enabled,
            hint = stringResource(if (form.runsAgent) Res.string.af2_cron_script_hint else Res.string.af2_cron_script_only_hint),
            keyboardOptions = PATH_KEYS,
        )
        JobSwitch(
            stringResource(Res.string.af2_cron_runs_agent),
            stringResource(if (form.runsAgent) Res.string.af2_cron_runs_agent_on else Res.string.af2_cron_runs_agent_off),
            checked = form.runsAgent,
            enabled = enabled,
            onChange = { form.runsAgent = it },
        )
        if (!form.runsAgent) return@JobFold

        val viaScript = stringResource(Res.string.af2_cron_monitor_script)
        val viaUrl = stringResource(Res.string.af2_cron_monitor_url)
        JobChoice(
            stringResource(Res.string.af2_cron_monitor),
            listOf(
                CronMonitorMode.None to stringResource(Res.string.af2_cron_monitor_off),
                CronMonitorMode.Script to viaScript,
                CronMonitorMode.Url to viaUrl,
            ),
            selected = form.monitorMode,
            enabled = enabled,
            onSelect = { form.monitorMode = it },
        )
        // The pick over the field is its name already.
        when (form.monitorMode) {
            CronMonitorMode.None -> Unit
            CronMonitorMode.Script -> JobField(
                form.monitorScript,
                label = viaScript,
                placeholder = "watch_prices.py",
                enabled = enabled,
                hint = stringResource(Res.string.af2_cron_monitor_hint),
                labelled = false,
                keyboardOptions = PATH_KEYS,
            )
            CronMonitorMode.Url -> JobField(
                form.monitorUrl,
                label = viaUrl,
                placeholder = "https://example.com/status",
                enabled = enabled,
                hint = stringResource(Res.string.af2_cron_monitor_hint),
                labelled = false,
                keyboardOptions = PATH_KEYS,
            )
        }
        JobField(
            form.skills,
            label = stringResource(Res.string.af2_cron_skills),
            placeholder = "competitor-news-monitor",
            enabled = enabled,
            hint = stringResource(Res.string.af2_cron_skills_hint),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        )
        JobSwitch(
            stringResource(Res.string.af2_cron_continuity),
            stringResource(Res.string.af2_cron_continuity_hint),
            checked = form.continuity,
            enabled = enabled,
            onChange = { form.continuity = it },
        )
    }
}

/** For names of files and addresses: written as they are, with the slash and the dot at hand. */
private val PATH_KEYS = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri)
