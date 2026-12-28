package dev.hermeskotlin.ui.skilltools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.capabilities.HubFinding
import dev.hermeskotlin.core.capabilities.HubScan
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminOutcome
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/*
 * What the gateway's security scan says of a skill, wherever one is about to be installed: on its page in the hub, in the
 * question before an install, and for a zip.
 */

/** How a scan leaves a skill: it may go in, it wants a look first, or it isn't to be trusted. */
internal enum class ScanTone { Safe, Care, Danger }

/** The gateway won't install it, whatever the user answers. */
internal val HubScan.blocked: Boolean get() = policy.equals("block", ignoreCase = true)

internal fun HubScan.tone(): ScanTone = when {
    blocked || verdict.lowercase() in DISTRUSTED -> ScanTone.Danger
    verdict.equals("safe", ignoreCase = true) -> ScanTone.Safe
    else -> ScanTone.Care
}

private val DISTRUSTED = setOf("dangerous", "malicious", "blocked", "unsafe")

/**
 * The scan's verdict in one sentence, with its reason where it isn't a plain yes: in the danger's colour for a skill that
 * is refused, in the eclipse's for one that waits for the user's own look. What was counted stands quietly under it.
 */
@Composable
internal fun ScanVerdict(scan: HubScan, modifier: Modifier = Modifier) {
    val tone = scan.tone()
    if (tone == ScanTone.Safe) return AdminOutcome(stringResource(Res.string.moon_skills_scan_safe), running = false, failed = false, modifier = modifier)
    val reason = scan.policyReason.ifBlank { scan.summary }.trim()
    val words = when {
        scan.blocked -> if (reason.isEmpty()) stringResource(Res.string.sessions_hub_blocked_by_scan) else stringResource(Res.string.st3_import_zip_blocked, reason)
        reason.isEmpty() -> stringResource(Res.string.moon_skills_scan_care)
        else -> stringResource(Res.string.moon_skills_scan_care_why, reason)
    }
    Column(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        CopyableOnDesktop { Text(words, style = Theme[typography][body], color = Theme[colors][if (tone == ScanTone.Danger) danger else eclipse]) }
        val counted = scan.summary.trim()
        if (counted.isNotEmpty() && counted != reason) Text(counted, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

/** What the scan found, one under another: what the skill does there, how much it matters, and the line it stands in. */
@Composable
internal fun ScanFindings(findings: List<HubFinding>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        findings.forEach { FindingLines(it) }
    }
}

@Composable
private fun FindingLines(finding: HubFinding) {
    val severity = finding.severity.trim().lowercase()
    val (weight, ink) = when (severity) {
        "critical", "severe", "high" -> stringResource(Res.string.moon_skills_finding_high) to Theme[colors][danger]
        "medium", "moderate", "warn", "warning" -> stringResource(Res.string.moon_skills_finding_medium) to Theme[colors][eclipse]
        "low", "info", "minor" -> stringResource(Res.string.moon_skills_finding_low) to Theme[colors][textTertiary]
        else -> severity.replaceFirstChar { it.uppercase() } to Theme[colors][textTertiary]
    }
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (finding.description.isNotBlank()) Text(finding.description.trim(), style = Theme[typography][bodySmall], color = Theme[colors][text])
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (weight.isNotEmpty()) Text(weight, style = Theme[typography][bodySmall], color = ink)
            if (finding.file.isNotBlank()) {
                val place = if (finding.line > 0) "${finding.file}:${finding.line}" else finding.file
                CopyableOnDesktop { Text(place, style = Theme[typography][code], color = Theme[colors][textSecondary]) }
            }
        }
    }
}
