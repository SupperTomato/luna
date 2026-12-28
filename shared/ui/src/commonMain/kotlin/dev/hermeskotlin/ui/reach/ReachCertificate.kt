package dev.hermeskotlin.ui.reach

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.reach.ReachCertificateInfo
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskCommand
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.bedside.bedsideTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import org.jetbrains.compose.resources.stringResource

/**
 * A certificate shown before it's trusted: who it's for and from, when it ends, and its fingerprint to compare with
 * the server's. When another one was trusted here before ([previous]), it says so plainly: that is a replaced
 * certificate, or someone in between, and only the user can tell which, so the key to trust it isn't lit then. Nor is it
 * where the page has a lit key of its own ([lit]). [words] are the other ways on, under the key.
 */
@Composable
internal fun ReachCertificateCard(
    info: ReachCertificateInfo,
    previous: String?,
    onTrust: () -> Unit,
    lit: Boolean = true,
    words: (@Composable () -> Unit)? = null,
) {
    val changed = previous != null && previous != info.pin
    val small = Theme[typography][bodySmall]
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (changed) Text(stringResource(Res.string.reach_cert_changed_warning), style = small, color = Theme[colors][eclipse])
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.reach_cert_subject, info.subject), style = small, color = Theme[colors][text])
            Text(
                stringResource(if (info.selfSigned) Res.string.reach_cert_self_signed else Res.string.reach_cert_issuer, info.issuer),
                style = small,
                color = Theme[colors][text],
            )
            Text(stringResource(Res.string.reach_cert_expires, bedsideTime(info.notAfterMillis).date), style = small, color = Theme[colors][textSecondary])
        }
        AskCommand(stringResource(Res.string.reach_cert_fingerprint, info.fingerprint))
        if (previous == info.pin) {
            Text(stringResource(Res.string.reach_cert_already), style = small, color = Theme[colors][textSecondary])
            if (words != null) ReachWords(words)
        } else {
            AskAnswers(words = { words?.invoke() }) {
                AskKey(
                    stringResource(Res.string.reach_cert_trust),
                    onClick = onTrust,
                    variant = if (lit && !changed) ButtonVariant.Primary else ButtonVariant.Secondary,
                )
            }
        }
    }
}

/**
 * The certificate at an address on a pane of its own, as it is what keeps the app from getting through: [info] once it
 * was [looked] at, or that none could be read there. The rest as in [ReachCertificateCard].
 */
@Composable
internal fun ReachCertificatePane(
    looked: Boolean,
    info: ReachCertificateInfo?,
    previous: String?,
    onTrust: () -> Unit,
    lit: Boolean = true,
    words: (@Composable () -> Unit)? = null,
) {
    Surface(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = LunaRowInset, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (info != null) {
                ReachCertificateCard(info, previous, onTrust, lit, words)
            } else {
                Text(
                    stringResource(if (looked) Res.string.reach_cert_none else Res.string.reach_checking),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][if (looked) danger else textSecondary],
                )
                if (words != null) ReachWords(words)
            }
        }
    }
}

/** An answer in plain words with no key over it: it starts on the margin of the words round it, its room for a press beyond that. */
@Composable
internal fun ReachWords(words: @Composable () -> Unit) {
    Box(Modifier.offset(x = (-8).dp)) { words() }
}
