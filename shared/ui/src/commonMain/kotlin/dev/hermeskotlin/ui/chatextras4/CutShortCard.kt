package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chatextras4.CutShort
import dev.hermeskotlin.core.chatextras4.CutShorts
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

/**
 * Under the newest reply, when its turn was cut short (the reply hit its length limit, or the agent ran out of steps):
 * what happened, a hint at the setting that would give it room, and Continue, which sends `continue` in this chat on a
 * tap. Nothing shows for any other reply. [onContinue] null hides the button (not connected).
 */
@Composable
fun ChatExtras4CutShortCard(message: ChatMessage.Assistant, last: Boolean, onContinue: (() -> Unit)?) {
    if (!last) return
    val kind = remember(message.key, message.failureCode, message.error, message.outcome, message.streaming) {
        runCatching { CutShorts.of(message) }.getOrNull()
    } ?: return
    CutShortCardView(kind, onContinue)
}

/**
 * The end of a reply that isn't one, set as the receipts are: a copper moon that isn't full, as the rest waits for the
 * user, then the words with Continue under them. A soft key, as it's a way on beside the reply and not the page's one key.
 */
@Composable
internal fun CutShortCardView(kind: CutShort, onContinue: (() -> Unit)?) {
    val truncated = kind == CutShort.Truncated
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(LunaMarkGap)) {
        Box(Modifier.size(LunaMarkColumn), contentAlignment = Alignment.Center) {
            PhaseMark(if (truncated) 0.75f else 0.5f, size = 18.dp, tone = PhaseTone.NeedsYou)
        }
        Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(if (truncated) Res.string.cx4_cut_truncated_title else Res.string.cx4_cut_steps_title),
                style = lunaRowWords,
                color = Theme[colors][textColor],
            )
            Text(
                stringResource(if (truncated) Res.string.cx4_cut_truncated_hint else Res.string.cx4_cut_steps_hint),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
            )
            if (onContinue != null) {
                Button(
                    stringResource(Res.string.cx4_cut_continue),
                    onClick = onContinue,
                    modifier = Modifier.padding(top = 4.dp).heightIn(min = MinTouchTarget),
                    variant = ButtonVariant.Secondary,
                    size = ButtonSize.Small,
                )
            }
        }
    }
}

/** Continue: `continue` as a prompt of its own, leaving the composer alone. */
internal const val CHATEXTRAS4_CONTINUE = CutShorts.CONTINUE_PROMPT
