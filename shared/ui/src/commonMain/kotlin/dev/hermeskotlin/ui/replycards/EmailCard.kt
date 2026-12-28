package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.EmailDraft
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.ReplyFence
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mail
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Hands a draft to the device's mail apps, filled in; the app itself never sends mail. */
internal interface EmailHandoff {
    /** Gmail is installed and takes `mailto:` (Android). */
    val hasGmail: Boolean

    fun openInGmail(draft: EmailDraft)

    fun openInMailApp(draft: EmailDraft)
}

@Composable
internal expect fun rememberEmailHandoff(): EmailHandoff

/** The widest a letter's lines get: what one still reads with ease on a wide pane. */
private val LETTER_WIDTH = 640.dp

/**
 * An email the reply drafted, as the letter it is: its subject in the serif, whom it goes to, the full words, and the key
 * that opens Gmail (when installed) or the mail app with everything filled in. The user still presses Send there.
 */
@Composable
internal fun EmailCard(draft: EmailDraft, fence: ReplyFence) {
    val handoff = rememberEmailHandoff()
    FenceCardFrame(stringResource(Res.string.rcards_email), Glyphs.Mail, draft.asText(), fence.language, fence.style) {
        Column {
            val subject = stringResource(Res.string.rcards_email_subject)
            if (draft.subject.isEmpty()) {
                EmailLine(subject, "")
            } else {
                Text(
                    draft.subject,
                    style = Theme[typography][heading],
                    color = Theme[colors][text],
                    modifier = Modifier.padding(bottom = 6.dp).widthIn(max = LETTER_WIDTH).semantics { contentDescription = "$subject, ${draft.subject}" },
                )
            }
            EmailLine(stringResource(Res.string.rcards_email_to), draft.to.joinToString(", "))
            if (draft.cc.isNotEmpty()) EmailLine(stringResource(Res.string.rcards_email_cc), draft.cc.joinToString(", "))
            if (draft.bcc.isNotEmpty()) EmailLine(stringResource(Res.string.rcards_email_bcc), draft.bcc.joinToString(", "))
            if (draft.body.isNotEmpty()) CardProse(draft.body, Modifier.padding(top = 14.dp).widthIn(max = LETTER_WIDTH))
            EmailKeys(draft, handoff, Modifier.padding(top = 18.dp))
            CardQuiet(stringResource(Res.string.rcards_email_note), Modifier.padding(top = 10.dp), color = Theme[colors][textTertiary])
        }
    }
}

/** The mail app's key, lit by itself, beside or under Gmail's where that is installed. */
@Composable
private fun EmailKeys(draft: EmailDraft, handoff: EmailHandoff, modifier: Modifier) {
    val app = stringResource(Res.string.rcards_email_app)
    if (!handoff.hasGmail) {
        Button(app, onClick = { handoff.openInMailApp(draft) }, modifier = modifier.cardKey())
        return
    }
    CardKeys(modifier) {
        Button(stringResource(Res.string.rcards_email_gmail), onClick = { handoff.openInGmail(draft) })
        Button(app, onClick = { handoff.openInMailApp(draft) }, variant = ButtonVariant.Secondary)
    }
}

/** One line over the letter: what it names stands quiet before what it is, a dash where the draft leaves it open. */
@Composable
private fun EmailLine(name: String, value: String) {
    val quiet = Theme[colors][textTertiary]
    BasicText(
        buildAnnotatedString {
            withStyle(SpanStyle(color = quiet)) { append(name) }
            append(' ')
            append(value.ifEmpty { "–" })
        },
        Modifier.padding(vertical = 1.dp),
        Theme[typography][bodySmall].copy(color = Theme[colors][text]),
    )
}
