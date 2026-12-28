package dev.hermeskotlin.ui.composer4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.composer3.displayFor
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.BareKey
import dev.hermeskotlin.ui.chat.WordKey
import dev.hermeskotlin.ui.composer3.LocalComposer3Chat
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Text size per chat (composer4, R4-1-24): a chat can have its own text size on top of the app's (Settings › Text size),
 * kept with the chat's other display choices on this device (Composer3ChatDisplay.textScale) and reset in one tap. It
 * sizes the chat's messages; the bars and the composer keep the app's size. Redde's per-conversation text size
 * (goosehouse-llc/redde, FSL-1.1-MIT) gave the idea; written afresh.
 */

/** The sizes a chat can take, times the app's. 100% is no size of its own. */
val COMPOSER4_TEXT_SCALES: List<Float> = listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f, 1.75f)

/**
 * The next size up or down from [current] (null: the app's, 100%), or null where that lands on 100%, so the chat
 * follows the app again. A stored size between steps moves to the nearest step that way; at either end it stays.
 */
fun composer4StepTextScale(current: Float?, up: Boolean): Float? {
    val now = current ?: 1f
    val next = if (up) {
        COMPOSER4_TEXT_SCALES.firstOrNull { it > now + 0.001f } ?: COMPOSER4_TEXT_SCALES.last()
    } else {
        COMPOSER4_TEXT_SCALES.lastOrNull { it < now - 0.001f } ?: COMPOSER4_TEXT_SCALES.first()
    }
    return next.takeUnless { abs(it - 1f) < 0.001f }
}

/** A stored size made safe to draw: a garbled value from an old or edited backup can't blow the text up. */
fun composer4SafeTextScale(scale: Float?): Float? =
    scale?.takeIf { it.isFinite() }?.coerceIn(COMPOSER4_TEXT_SCALES.first(), COMPOSER4_TEXT_SCALES.last())?.takeUnless { abs(it - 1f) < 0.001f }

/** [scale] as the row shows it: 115%. */
fun composer4TextScaleLabel(scale: Float?): String = "${((scale ?: 1f) * 100).roundToInt()}%"

/** The chat's messages drawn at its own text size, where it has one; nothing to provide otherwise. */
@Composable
fun composer4TextSizeLocals(): Array<ProvidedValue<*>> {
    val chat = LocalComposer3Chat.current ?: return emptyArray()
    val scale = composer4SafeTextScale(LocalAppSettings.current.composer3.displayFor(chat.key).textScale) ?: return emptyArray()
    val density = LocalDensity.current
    val scaled = remember(density, scale) { Density(density.density, density.fontScale * scale) }
    return arrayOf(LocalDensity provides scaled)
}

/**
 * The Chat display sheet's Text size, on the pane of its reading settings: the size at the row's end, where the rows after
 * it have their values, then Reset, back to the app's own, and a small letter and a large one to step by.
 */
@Composable
fun Composer4TextSizeRow(scale: Float?, onChange: (Float?) -> Unit) {
    val shown = composer4SafeTextScale(scale)
    val size = composer4TextScaleLabel(shown)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(
            Modifier.padding(horizontal = LunaRowInset).semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(Res.string.composer4_text_size), style = lunaRowWords, color = Theme[colors][textColor], modifier = Modifier.weight(1f).alignByBaseline())
            Text(size, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        Text(
            stringResource(Res.string.composer4_text_size_detail),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textTertiary],
            modifier = Modifier.padding(horizontal = LunaRowInset),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            // From the pane's side to the other: a key's own air puts its words on the line of the row's.
            Box(Modifier.weight(1f)) { WordKey(stringResource(Res.string.composer4_text_reset), onClick = { onChange(null) }, enabled = shown != null) }
            LetterKey(SMALL_LETTER, stringResource(Res.string.composer4_text_smaller), size, enabled = (shown ?: 1f) > COMPOSER4_TEXT_SCALES.first() + 0.001f) {
                onChange(composer4StepTextScale(shown, up = false))
            }
            LetterKey(LARGE_LETTER, stringResource(Res.string.composer4_text_larger), size, enabled = (shown ?: 1f) < COMPOSER4_TEXT_SCALES.last() - 0.001f) {
                onChange(composer4StepTextScale(shown, up = true))
            }
        }
    }
}

/**
 * A key that is the letter it makes: [letter] tall whatever the phone's own text size, so that the two are always told
 * apart. Read as [spoken] with the size the chat is at.
 */
@Composable
private fun LetterKey(letter: Dp, spoken: String, size: String, enabled: Boolean, onClick: () -> Unit) {
    BareKey(
        onClick,
        Modifier.semantics {
            contentDescription = spoken
            stateDescription = size
        },
        enabled,
    ) {
        Text(
            "A",
            style = Theme[typography][titleStyle].atMost(letter),
            color = Theme[colors][if (enabled) textColor else textMuted],
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

private val SMALL_LETTER = 17.dp
private val LARGE_LETTER = 28.dp
