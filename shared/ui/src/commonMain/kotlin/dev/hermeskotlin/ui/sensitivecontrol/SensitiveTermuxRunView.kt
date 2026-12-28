package dev.hermeskotlin.ui.sensitivecontrol

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskCommand
import dev.hermeskotlin.ui.approvals3.AskDialog
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskSaid
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The code block action while Settings › Phone › Sensitive powers › Run in Termux is on (phone only), for the design
 * system's LocalCodeBlockAction; null otherwise, so code blocks stay as they were.
 */
fun sensitiveTermuxCodeAction(on: Boolean): (@Composable (String, String?) -> Unit)? = if (on && !isDesktop) SENSITIVE_TERMUX_ACTION else null

private val SENSITIVE_TERMUX_ACTION: @Composable (String, String?) -> Unit = { code, language -> SensitiveTermuxRun(code, language) }

/**
 * "Run in Termux on this phone" in a code block's header, for blocks Termux can run: the tap opens a dialog with the
 * exact code, and only its Run hands it to Termux, in a visible session. Nothing runs from a reply on its own, and
 * nothing comes back into the chat.
 */
@Composable
private fun SensitiveTermuxRun(code: String, language: String?) {
    // Read once per block; an odd block leaves the header as it was.
    val command = remember(code, language) { runCatching { sensitiveTermuxCommand(code, language) }.getOrNull() } ?: return
    var open by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.sc_termux_run)
    val tint = Theme[colors][textTertiary]
    // Quiet words, as the header's own Copy beside it is.
    Row(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(Theme[radii][radiusSmall])).handCursor()
            .clickable(role = Role.Button, onClickLabel = label) { open = true }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(Glyphs.Play, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Text(label, style = Theme[typography][caption], color = tint)
    }
    // Composed only once opened: every code block of every reply has this action.
    if (open) SensitiveTermuxDialog(command, onDismiss = { open = false })
}

/** The question before code from a reply runs on this phone: where it runs, the exact code, whole, and the one key. */
@Composable
private fun SensitiveTermuxDialog(command: SensitiveTermuxCommand, onDismiss: () -> Unit) {
    val runner = rememberSensitiveTermuxRunner()
    var failed by remember { mutableStateOf<SensitiveTermuxFailure?>(null) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val copy = { scope.launch { runCatching { clipboard.setClipEntry(plainTextClipEntry(command.code)) } }; Unit }
    AskDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.sc_termux_title),
        foot = {
            failed?.let { why ->
                val said = when (why) {
                    SensitiveTermuxFailure.Missing -> stringResource(Res.string.sc_termux_missing)
                    SensitiveTermuxFailure.NotAllowed -> stringResource(Res.string.sc_termux_not_allowed)
                    SensitiveTermuxFailure.Refused -> stringResource(Res.string.sc_termux_refused)
                }
                Text(said, style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = Modifier.padding(bottom = 10.dp))
            }
            AskAnswers(words = { AskWord(stringResource(Res.string.sc_cancel), onClick = onDismiss) }) {
                when {
                    runner == null || !runner.installed -> AskKey(stringResource(Res.string.sc_copy), onClick = { copy(); onDismiss() })
                    !runner.allowed -> AskKey(stringResource(Res.string.sc_termux_allow), onClick = { runner.ask() })
                    else -> AskKey(stringResource(Res.string.sc_termux_run_button), onClick = {
                        val why = runner.run(command)
                        if (why == null) onDismiss() else failed = why
                    })
                }
            }
        },
    ) {
        AskSaid(
            when {
                runner == null || !runner.installed -> stringResource(Res.string.sc_termux_missing)
                !runner.allowed -> stringResource(Res.string.sc_termux_not_allowed)
                else -> stringResource(Res.string.sc_termux_confirm)
            },
        )
        AskCommand(command.code)
        Text(stringResource(Res.string.sc_termux_where), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}
