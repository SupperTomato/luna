package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.phone.access.PhoneApprovalSpan
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskDialog
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskSaid
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.approvals3.AskWords
import dev.hermeskotlin.ui.approvals3.rememberAsked
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A phone tool asking before it changes something, while Luna is open: the same question as its notification,
 * answered here instead. [allow] runs from the tap, as Android wants for starting an alarm, a link or the share sheet.
 */
class PhoneQuestion(
    val key: String,
    val title: String,
    val what: String,
    val allow: () -> Unit,
    val deny: () -> Unit,
    /** Allow, and the tool's next changes too for a while (none for an action that always asks). */
    val allowFor: ((PhoneApprovalSpan) -> Unit)? = null,
)

/** [question] on the pane everything is asked on; Back or a tap outside is Deny, like swiping the notification away. */
@Composable
fun PhoneQuestionDialog(question: PhoneQuestion?) {
    val q = rememberAsked(question) ?: return
    AskDialog(
        visible = question != null,
        onDismissRequest = q.deny,
        title = q.title,
        foot = {
            val allowFor = q.allowFor
            AskAnswers(words = { if (allowFor == null) DenyWord(q) }) {
                AskKey(stringResource(Res.string.common_allow), onClick = q.allow)
            }
            if (allowFor != null) {
                Text(
                    stringResource(Res.string.p3access_allow_for),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textTertiary],
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                )
                AskWords {
                    AskWord(stringResource(Res.string.p3access_span_10_min), onClick = { allowFor(PhoneApprovalSpan.TenMinutes) })
                    AskWord(stringResource(Res.string.p3access_span_hour), onClick = { allowFor(PhoneApprovalSpan.Hour) })
                    AskWord(stringResource(Res.string.p3access_span_revoked), onClick = { allowFor(PhoneApprovalSpan.UntilRevoked) })
                }
                DenyWord(q, Modifier.fillMaxWidth())
            }
        },
    ) {
        AskSaid(q.what)
    }
}

@Composable
private fun DenyWord(question: PhoneQuestion, modifier: Modifier = Modifier) {
    AskWord(stringResource(Res.string.common_deny), onClick = question.deny, modifier = modifier, color = Theme[colors][danger])
}
