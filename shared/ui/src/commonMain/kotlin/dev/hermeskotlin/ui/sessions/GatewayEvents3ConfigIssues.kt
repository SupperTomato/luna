package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.GevConfigIssue
import dev.hermeskotlin.core.admin.GevHostApi
import dev.hermeskotlin.core.admin.gevWorstFirst
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminSheetKey
import dev.hermeskotlin.ui.admin.AdminSheetWords
import dev.hermeskotlin.ui.admin.LunaHermesCard
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.gev_config_issue_error
import dev.hermeskotlin.ui.resources.gev_config_issue_warning
import dev.hermeskotlin.ui.resources.gev_config_issues_sheet
import dev.hermeskotlin.ui.resources.gev_config_issues_sheet_detail
import dev.hermeskotlin.ui.resources.moon_skills_config_problems
import dev.hermeskotlin.ui.resources.sessions_config_edit_yaml
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The gateway and profile the open Config page is for, so the problems it names are theirs; null in previews. */
internal val LocalGevConfigTarget = staticCompositionLocalOf<GevConfigTarget?> { null }

internal data class GevConfigTarget(val url: GatewayUrl, val profile: String?)

/** The [GevConfigTarget] of a saved gateway's address; null when it can't be read as one. */
internal fun gevConfigTarget(url: String, profile: String?): GevConfigTarget? = GatewayUrl.parseOrNull(url)?.let { GevConfigTarget(it, profile) }

/**
 * What Hermes found wrong in its config.yaml (`/api/config/issues`, the warnings it prints at launch where no app sees
 * them), the worst first. Read once as the page's front comes up, so on the way back from the file what was put right
 * there is gone. Nothing on a gateway without the route.
 */
@Composable
internal fun rememberGevConfigIssues(): List<GevConfigIssue> {
    val target = LocalGevConfigTarget.current ?: return emptyList()
    val api = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<GevHostApi>() }.getOrNull() } ?: return emptyList()
    var issues by remember(target) { mutableStateOf(emptyList<GevConfigIssue>()) }
    LaunchedEffect(target) {
        val answer = api.configIssues(target.url, target.profile)
        if (answer is ApiResult.Success) issues = answer.value.issues.filter { it.message.isNotBlank() }.gevWorstFirst()
    }
    return issues
}

/**
 * That Hermes found problems in its config: the one thing on the page that waits for the user, so it has a pane of its
 * own, with the first of them said on it. It opens the list, each with how much it matters, what is wrong and what to do
 * about it, and from there the file ([onEdit]).
 */
@Composable
internal fun GevConfigIssuesPane(found: List<GevConfigIssue>, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    if (found.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val words = Theme[typography][section]
    LunaHermesCard(modifier) {
        Row(
            Modifier.fillMaxWidth().handCursor().clickable(role = Role.Button) { open = true }.padding(horizontal = LunaRowInset, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        ) {
            // In the middle of the first line, however many there are.
            Box(Modifier.size(LunaMarkColumn, with(LocalDensity.current) { words.lineHeight.toDp() }), contentAlignment = Alignment.Center) {
                PhaseMark(1f, size = 14.dp, tone = PhaseTone.NeedsYou)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(pluralStringResource(Res.plurals.moon_skills_config_problems, found.size, found.size), style = words, color = Theme[colors][text])
                Text(found.first().message, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    AdminSheet(
        found.takeIf { open }, onDismiss = { open = false },
        keys = {
            AdminSheetKey(
                stringResource(Res.string.sessions_config_edit_yaml),
                onClick = {
                    open = false
                    onEdit()
                },
            )
        },
    ) { issues ->
        LunaSheetTitle(stringResource(Res.string.gev_config_issues_sheet))
        AdminSheetWords(stringResource(Res.string.gev_config_issues_sheet_detail))
        issues.forEach { GevConfigIssueWords(it) }
    }
}

@Composable
private fun GevConfigIssueWords(issue: GevConfigIssue) {
    Column(Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 22.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            stringResource(if (issue.error) Res.string.gev_config_issue_error else Res.string.gev_config_issue_warning),
            style = Theme[typography][label], color = Theme[colors][if (issue.error) danger else eclipse],
        )
        CopyableOnDesktop { Text(issue.message, style = Theme[typography][body], color = Theme[colors][text]) }
        issue.hint?.takeIf { it.isNotBlank() }?.let { hint ->
            CopyableOnDesktop { Text(hint, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
        }
    }
}
