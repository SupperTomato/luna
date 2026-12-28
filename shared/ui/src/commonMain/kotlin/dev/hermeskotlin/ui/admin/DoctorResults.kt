package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.CliExecResult
import dev.hermeskotlin.core.admin.DoctorArea
import dev.hermeskotlin.core.admin.DoctorCheck
import dev.hermeskotlin.core.admin.DoctorOutput
import dev.hermeskotlin.core.admin.DoctorRemedy
import dev.hermeskotlin.core.admin.DoctorReport
import dev.hermeskotlin.core.admin.DoctorStatus
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val DoctorArea.title: StringResource
    get() = when (this) {
        DoctorArea.ModelKeys -> Res.string.gwa3_doctor_area_model
        DoctorArea.Tools -> Res.string.gwa3_doctor_area_tools
        DoctorArea.Browser -> Res.string.gwa3_doctor_area_browser
        DoctorArea.Computer -> Res.string.gwa3_doctor_area_computer
        DoctorArea.Gateway -> Res.string.gwa3_doctor_area_gateway
        DoctorArea.Security -> Res.string.gwa3_doctor_area_security
        DoctorArea.Data -> Res.string.gwa3_doctor_area_data
    }

/** What doctor wants looked at, each with the area it is in: failures before warnings, and either in the areas' order. */
internal fun doctorFindings(report: DoctorReport): List<Pair<DoctorArea, DoctorCheck>> =
    DoctorOutput.group(report)
        .flatMap { group -> group.checks.map { group.area to it } }
        .filter { (_, check) -> check.status != DoctorStatus.Ok }
        .sortedByDescending { (_, check) -> check.status }

/**
 * What a finished doctor run found, under its row: first what wants looking at, a sentence each with its fix as one key
 * where one is known (a page here, a `hermes …` command to run after asking, or the command to copy for someone at the
 * machine), then what is fine and the whole log, both folded. Output that isn't doctor's shows as the plain log.
 */
@Composable
internal fun DoctorResults(
    action: FollowedAction,
    remedyRun: Pair<String, CliExecResult>?,
    busy: String?,
    confirm: AdminConfirmState,
    canRunHermes: Boolean,
    onRunHermes: (List<String>) -> Unit,
    onOpen: (AdminSection) -> Unit,
) {
    val lines = action.status?.lines.orEmpty()
    val report = remember(lines) { DoctorOutput.parse(lines) }
    if (!report.readable) return AdminActionOutcome(action)
    val findings = remember(report) { doctorFindings(report) }
    Column(Modifier.padding(bottom = 8.dp)) {
        AdminOutcome(
            if (findings.isEmpty()) stringResource(Res.string.gwa3_doctor_all_ok) else pluralStringResource(Res.plurals.moon_admin_doctor_findings, findings.size, findings.size),
            running = false, failed = report.failures > 0,
            modifier = Modifier.padding(start = AdminIconWords, end = LunaHermesInset, top = 2.dp, bottom = 8.dp),
        )
        for ((area, check) in findings) DoctorFinding(area, check, busy, confirm, canRunHermes, onRunHermes, onOpen)
        if (report.issues.isNotEmpty() && canRunHermes) {
            val fix = stringResource(Res.string.gwa3_doctor_fix)
            val ask = AdminAsk(fix, stringResource(Res.string.gwa3_doctor_fix_detail), fix) { onRunHermes(listOf("doctor", "--fix")) }
            Column(Modifier.padding(start = AdminIconWords - LunaHermesInset, top = 6.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminHint(stringResource(Res.string.gwa3_doctor_fix_hint))
                Button(
                    fix, onClick = { confirm.ask(ask) }, modifier = Modifier.padding(start = LunaHermesInset),
                    variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Glyphs.Play, enabled = busy == null, loading = busy == "remedy",
                )
            }
        }
        remedyRun?.let { (line, result) -> DoctorFixOutcome(line, result) }
        val fine = report.checks.size - findings.size
        if (fine > 0) {
            AdminFold(pluralStringResource(Res.plurals.moon_admin_doctor_fine, fine, fine), start = AdminIconWords) {
                Column(Modifier.padding(start = AdminIconWords, end = LunaHermesInset, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (group in DoctorOutput.group(report)) {
                        val passed = group.checks.filter { it.status == DoctorStatus.Ok }
                        if (passed.isEmpty()) continue
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(group.area.title), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                            Text(passed.joinToString("\n") { listOf(it.text, it.detail).filter(String::isNotBlank).joinToString(" ") }, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                        }
                    }
                }
            }
        }
        AdminPrinted(lines, start = AdminIconWords)
    }
}

/** One thing doctor found: its sign in the marks' column, what it says, where, and the one key that puts it right. */
@Composable
private fun DoctorFinding(
    area: DoctorArea,
    check: DoctorCheck,
    busy: String?,
    confirm: AdminConfirmState,
    canRunHermes: Boolean,
    onRunHermes: (List<String>) -> Unit,
    onOpen: (AdminSection) -> Unit,
) {
    val remedy = remember(check) { DoctorOutput.remedy(check) }
    Column(Modifier.padding(vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LunaHermesFittedRow(
            Modifier.padding(horizontal = LunaHermesInset),
            lead = {
                Box(Modifier.padding(end = 4.dp).size(LunaMarkColumn), contentAlignment = Alignment.Center) {
                    if (check.status == DoctorStatus.Fail) {
                        UnstyledIcon(Glyphs.CircleAlert, contentDescription = stringResource(Res.string.moon_admin_failed), tint = Theme[colors][danger], modifier = Modifier.size(18.dp))
                    } else {
                        PhaseMark(1f, size = 12.dp, tone = PhaseTone.NeedsYou, contentDescription = stringResource(Res.string.moon_admin_warning))
                    }
                }
            },
        ) {
            Text(check.text, style = lunaRowWords, color = Theme[colors][text])
            (listOf(check.detail) + check.info).filter { it.isNotBlank() }.joinToString("\n").takeIf { it.isNotEmpty() }?.let { why ->
                CopyableOnDesktop { Text(why, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
            }
            Text(
                listOfNotNull(stringResource(area.title), if (remedy is DoctorRemedy.AtTheHost) stringResource(Res.string.gwa3_doctor_at_host) else null).joinToString(". "),
                style = Theme[typography][bodySmall], color = Theme[colors][textTertiary],
            )
        }
        when (remedy) {
            is DoctorRemedy.SetKey -> DoctorFixKey(
                remedy.envVar?.let { stringResource(Res.string.gwa3_doctor_set_key, it) } ?: stringResource(Res.string.gwa3_doctor_open_keys),
                onClick = { onOpen(AdminSection.Keys) },
            )
            DoctorRemedy.McpServers -> DoctorFixKey(stringResource(Res.string.gwa3_doctor_open_mcp), onClick = { onOpen(AdminSection.Mcp) })
            is DoctorRemedy.RunHermes -> if (canRunHermes) {
                val title = stringResource(Res.string.gwa3_doctor_run, remedy.line)
                val ask = AdminAsk(title, stringResource(Res.string.gwa3_doctor_run_detail, remedy.line), stringResource(Res.string.gwa3_run)) { onRunHermes(remedy.argv) }
                LunaHermesActions(Modifier.padding(start = AdminIconWords, end = AdminRowEnd)) {
                    Button(title, onClick = { confirm.ask(ask) }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, enabled = busy == null)
                    // For someone who would rather type it there.
                    AdminCopyGlyph(remedy.line)
                }
            } else {
                AdminCodeLine(remedy.line, Modifier.padding(start = AdminIconWords - LunaHermesInset))
            }
            is DoctorRemedy.AtTheHost -> remedy.command?.let { AdminCodeLine(it, Modifier.padding(start = AdminIconWords - LunaHermesInset)) }
            null -> Unit
        }
    }
}

@Composable
private fun DoctorFixKey(words: String, onClick: () -> Unit) =
    Button(words, onClick, Modifier.padding(start = AdminIconWords, end = LunaHermesInset), variant = ButtonVariant.Secondary, size = ButtonSize.Small)

/** How the last fix went: its command, in a sentence, with what it printed. */
@Composable
private fun DoctorFixOutcome(line: String, result: CliExecResult) {
    val failed = result.blocked || result.code != 0
    AdminOutcome(
        listOfNotNull(
            line,
            when {
                result.blocked -> result.hint
                failed -> stringResource(Res.string.gwadmin_action_failed, result.code.toString())
                else -> stringResource(Res.string.gwadmin_action_done)
            },
        ).joinToString(". "),
        running = false, failed = failed,
        modifier = Modifier.padding(start = AdminIconWords, end = LunaHermesInset, top = 4.dp, bottom = 6.dp),
    )
    if (!result.blocked) AdminPrinted(result.output.lines().takeLast(80), start = AdminIconWords, openAtFirst = failed)
}
