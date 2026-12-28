package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.phone.tools3.PhoneActionTiles
import dev.hermeskotlin.core.replycards.ReplyChoices
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Whether the newest reply's offered answers show as reply choices: it's finished, nothing ran since, the agent's own
 * question card isn't open, and the reply has no phone-action tiles (those are its buttons then).
 */
internal fun replyChoicesShown(
    on: Boolean,
    last: Boolean,
    streaming: Boolean,
    host: ReplyCardsHost?,
    hasTiles: Boolean,
): Boolean = on && last && !streaming && host != null && host.send != null && !host.questionOpen && !host.running && !hasTiles

/** The reply's offered answers as keys under a line that says what a tap does; one sends its words as the user's message, once. */
@Composable
internal fun ReplyChoicesRow(message: ChatMessage.Assistant, last: Boolean) {
    val settings = LocalAppSettings.current
    val host = LocalReplyCardsHost.current
    val tilesOn = settings.phoneTools3.actionTiles
    val hasTiles = remember(message.text, tilesOn) { tilesOn && PhoneActionTiles.find(message.text).tiles.isNotEmpty() }
    if (!replyChoicesShown(settings.replyCards.replyChoices, last, message.streaming, host, hasTiles)) return
    val offer = remember(message.text) { runCatching { ReplyChoices.parse(message.text) }.getOrNull() } ?: return
    var sent by rememberSaveable(message.key) { mutableStateOf(false) }
    if (sent) return
    val send = host?.send ?: return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CardQuiet(stringResource(Res.string.rcards_choices_hint), color = Theme[colors][textTertiary])
        CardKeys {
            offer.choices.forEach { choice ->
                ReplyChoiceButton(choice.text) {
                    sent = true
                    send(choice.text)
                }
            }
        }
    }
}

/** One answer: the exact words a tap sends, however long, on a soft key. */
@Composable
internal fun ReplyChoiceButton(words: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = MinTouchTarget)
            .cardSoftKey(RoundedCornerShape(Theme[radii][radiusMedium]), onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        CardWords(words)
    }
}
