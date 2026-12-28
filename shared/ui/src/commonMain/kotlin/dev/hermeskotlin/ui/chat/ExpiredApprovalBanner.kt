package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ApprovalRuleStatus
import dev.hermeskotlin.core.chat.ExpiredApproval
import dev.hermeskotlin.core.settings.Approvals3Confirm
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.surfaceElevated
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.approvals3.Approvals3Confirmer
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskCommand
import dev.hermeskotlin.ui.approvals3.AskDialog
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.approvals3.approvals3Koin
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * An approval that ran out, folded to one quiet line where its pane stood. Not an answer panel: the command was refused.
 * Only a separate, explicit review can save a rule for the next one.
 */
@Composable
internal fun ExpiredApprovalBanner(
    card: ExpiredApproval,
    connected: Boolean,
    onDismiss: (ExpiredApproval) -> Unit,
    onConfirm: (ExpiredApproval) -> Unit,
) {
    val mode = LocalAppSettings.current.approvals3Phone.confirmAllow
    // Neither a review nor a phone prompt can carry over to another request, attachment or retry.
    key(card, connected, mode) {
        var reviewing by remember { mutableStateOf(false) }
        val detail = when (card.status) {
            ApprovalRuleStatus.Offered -> null
            ApprovalRuleStatus.NoRule -> Res.string.approvals85_no_rule
            ApprovalRuleStatus.Saving -> Res.string.approvals85_saving
            ApprovalRuleStatus.Saved -> Res.string.approvals85_saved
            ApprovalRuleStatus.AlreadyCovered -> Res.string.approvals85_covered
            ApprovalRuleStatus.AlreadySaved -> Res.string.approvals85_already
            ApprovalRuleStatus.Pending -> Res.string.approvals85_pending
            ApprovalRuleStatus.Unknown -> Res.string.approvals85_unknown
            ApprovalRuleStatus.NotAllowed -> Res.string.approvals85_denied
            ApprovalRuleStatus.ProfileGone -> Res.string.approvals85_gone
            ApprovalRuleStatus.NotSaved -> Res.string.approvals85_not_saved
            ApprovalRuleStatus.Unsupported -> Res.string.approvals85_unsupported
            ApprovalRuleStatus.Rejected -> Res.string.approvals85_rejected
            ApprovalRuleStatus.Unconfirmed -> Res.string.approvals85_unconfirmed
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PageCardSide, vertical = 4.dp)
                .glass(RoundedCornerShape(Theme[radii][radiusMedium]), Theme[colors][surfaceElevated])
                .padding(start = 14.dp, end = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // A dark moon: it is over. It and the × stand level with the first line.
            Box(Modifier.height(FIRST_LINE), contentAlignment = Alignment.Center) { PhaseMark(0f, size = 18.dp, tone = PhaseTone.Quiet) }
            Column(Modifier.weight(1f).padding(top = 14.dp, bottom = if (card.canSave) 0.dp else 14.dp)) {
                Text(stringResource(Res.string.approvals85_expired), style = Theme[typography][bodySmall], color = Theme[colors][textColor])
                if (detail != null) Text(stringResource(detail), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                // Back by the room its press has, so that its words start where the line's do.
                if (card.canSave) AskWord(stringResource(Res.string.approvals85_review), onClick = { reviewing = true }, modifier = Modifier.offset(x = (-8).dp), enabled = connected)
            }
            if (card.status != ApprovalRuleStatus.Saving) {
                Box(Modifier.height(FIRST_LINE), contentAlignment = Alignment.Center) {
                    IconButton(Glyphs.X, contentDescription = stringResource(Res.string.gev_dismiss), onClick = { onDismiss(card) }, iconSize = 18.dp)
                }
            }
        }
        if (reviewing && connected && card.canSave) {
            RuleReview(card, mode, onDismiss = { reviewing = false }) {
                if (reviewing) {
                    reviewing = false
                    onConfirm(card)
                }
            }
        }
    }
}

/** How tall the line is around its first line of words. */
private val FIRST_LINE = 48.dp

/** What the rule lets through and for whom, and the one key that saves it. */
@Composable
private fun RuleReview(card: ExpiredApproval, mode: Approvals3Confirm, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val title = stringResource(Res.string.approvals3_confirm_title)
    val detail = stringResource(Res.string.approvals85_auth)
    fun confirm() {
        if (checking) return
        checking = true
        scope.launch {
            // A permanent change affects more than this chat. Don't reuse a previous Allow check.
            val confirmed = try {
                mode == Approvals3Confirm.Off || approvals3Koin<Approvals3Confirmer>()?.confirm(title, detail) == true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            ensureActive()
            if (confirmed) onConfirm() else {
                failed = true
                checking = false
            }
        }
    }
    AskDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.approvals85_title),
        foot = {
            if (failed) {
                Text(
                    stringResource(Res.string.approvals85_failed),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][danger],
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            AskAnswers(words = { AskWord(stringResource(Res.string.common_cancel), onClick = onDismiss) }) {
                AskKey(stringResource(Res.string.approvals85_confirm), onClick = { confirm() }, variant = ButtonVariant.Danger, enabled = !checking)
            }
        },
    ) {
        val quiet = Theme[typography][bodySmall]
        Text(stringResource(Res.string.approvals85_impact), style = quiet, color = Theme[colors][textSecondary])
        AskCommand(card.patternKeys.joinToString("\n"))
        val profile = card.profile
        Text(
            if (profile != null) stringResource(Res.string.moon_asks_rule_scope, profile, card.gatewayHost)
            else stringResource(Res.string.moon_asks_rule_scope_launch, card.gatewayHost),
            style = quiet,
            color = Theme[colors][textSecondary],
        )
        if (card.command.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.approvals85_command), style = quiet, color = Theme[colors][textTertiary])
                AskCommand(card.command)
            }
        }
    }
}
