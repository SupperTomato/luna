package dev.hermeskotlin.ui.botscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.botscreen.BotScreenKey
import dev.hermeskotlin.core.botscreen.BotScreenModifier
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowLeft
import dev.hermeskotlin.designsystem.icons.ArrowRight
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.CornerDownLeft
import dev.hermeskotlin.designsystem.icons.Delete
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** One key of the bar: a named key, a sticky modifier, or Ctrl+Alt+Del; [units] is how many key widths it takes. */
internal sealed interface BotScreenBarKey {
    val units: Int get() = 1

    data class Named(val key: BotScreenKey) : BotScreenBarKey
    data class Held(val modifier: BotScreenModifier) : BotScreenBarKey
    data object CtrlAltDel : BotScreenBarKey {
        override val units: Int get() = 2
    }
}

/**
 * The keys a phone keyboard lacks, as rows that fill the width on one four-column grid (PR #321's phone controls), so
 * every key edge lines up with the row above: Esc, Tab and Ctrl+Alt+Del (two columns); the sticky Ctrl, Alt, Shift and
 * Super for the next key; the arrows; Backspace and Enter (two columns each). Every key shows at once, each a full
 * 48dp touch target.
 */
internal val BOT_SCREEN_KEY_ROWS: List<List<BotScreenBarKey>> = listOf(
    listOf(BotScreenBarKey.Named(BotScreenKey.Escape), BotScreenBarKey.Named(BotScreenKey.Tab), BotScreenBarKey.CtrlAltDel),
    BotScreenModifier.entries.map { BotScreenBarKey.Held(it) },
    listOf(
        BotScreenBarKey.Named(BotScreenKey.Left), BotScreenBarKey.Named(BotScreenKey.Up),
        BotScreenBarKey.Named(BotScreenKey.Down), BotScreenBarKey.Named(BotScreenKey.Right),
    ),
    listOf(BotScreenBarKey.Named(BotScreenKey.Backspace), BotScreenBarKey.Named(BotScreenKey.Enter)),
)

/** How many of the phone grid's four columns [key] takes: Backspace and Enter are wide keys there, as on a keyboard. */
internal fun botScreenGridUnits(key: BotScreenBarKey): Int = when ((key as? BotScreenBarKey.Named)?.key) {
    BotScreenKey.Backspace, BotScreenKey.Enter -> 2
    else -> key.units
}

/** The cover screen's one row: the modifiers first, as the keys they change come after. */
internal val BOT_SCREEN_KEY_LINE: List<BotScreenBarKey> = BOT_SCREEN_KEY_ROWS[1] + BOT_SCREEN_KEY_ROWS[0] + BOT_SCREEN_KEY_ROWS[2] + BOT_SCREEN_KEY_ROWS[3]

/** The cover screen's key width: a short label or an arrow, inside a 48dp touch target. */
private val CoverKeyWidth = 52.dp

/** How far each cover-screen page reaches: as many whole keys as fit in [width], none cut. */
internal fun botScreenWholeKeys(width: Dp, unit: Dp): Int = (width.value / unit.value).toInt().coerceAtLeast(1)

/**
 * The key bar. On a phone, one soft pane of keys in rows that fill the width, so every key shows at once; on a small
 * screen (the cover screen, a phone on its side) one bare row of whole keys, with a button that turns to the next ones, so
 * no key is ever half shown at rest. The keys are only their letters: what is pressed or held lights up.
 */
@Composable
internal fun BotScreenKeyBar(
    held: List<BotScreenModifier>,
    compact: Boolean,
    onKey: (Int) -> Unit,
    onToggle: (BotScreenModifier) -> Unit,
    onCtrlAltDel: () -> Unit,
) {
    val press: (BotScreenBarKey) -> Unit = { key ->
        when (key) {
            is BotScreenBarKey.Named -> onKey(key.key.keysym)
            is BotScreenBarKey.Held -> onToggle(key.modifier)
            BotScreenBarKey.CtrlAltDel -> onCtrlAltDel()
        }
    }
    if (compact) return BotScreenKeyLine(held, press)
    Box(Modifier.fillMaxWidth().padding(horizontal = PageCardSide, vertical = 6.dp), contentAlignment = Alignment.Center) {
        // A wide window keeps the keys a keyboard's size rather than stretching them across it.
        Surface(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(4.dp)) {
                for (row in BOT_SCREEN_KEY_ROWS) {
                    Row(Modifier.fillMaxWidth()) {
                        for (key in row) BotScreenKeyCap(key, key is BotScreenBarKey.Held && key.modifier in held, press, Modifier.weight(botScreenGridUnits(key).toFloat()))
                    }
                }
            }
        }
    }
}

/** One row of whole keys that pages sideways: the button at its end says there's more. */
@Composable
private fun BotScreenKeyLine(held: List<BotScreenModifier>, press: (BotScreenBarKey) -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = PageCardSide)) {
        val target = MinTouchTarget
        val keys = botScreenWholeKeys(maxWidth - target, CoverKeyWidth)
        val page = CoverKeyWidth * keys
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            // The row shows whole keys only (it pages a row's width at a time), so nothing is faded or cut.
            Row(Modifier.width(page).horizontalScroll(scroll)) {
                for (key in BOT_SCREEN_KEY_LINE) {
                    BotScreenKeyCap(key, key is BotScreenBarKey.Held && key.modifier in held, press, Modifier.width(CoverKeyWidth * key.units))
                }
            }
            val more = scroll.canScrollForward || scroll.maxValue == 0
            IconButton(
                if (more) Glyphs.ChevronRight else Glyphs.ChevronLeft,
                stringResource(if (more) Res.string.botscreen_more_keys else Res.string.botscreen_first_keys),
                onClick = {
                    scope.launch {
                        // A page at a time, so the row stops on whole keys: every key is the same width (or two).
                        val step = with(density) { page.roundToPx() }
                        val next = if (scroll.canScrollForward) (scroll.value + step).coerceAtMost(scroll.maxValue) else 0
                        scroll.animateScrollTo(next)
                    }
                },
                enabled = scroll.maxValue > 0,
            )
        }
    }
}

/**
 * A key: its letters or arrow in the middle of a full-height touch target, on nothing until it's pressed. A sticky
 * modifier stays lit while it's held for the next key, and says so to a screen reader.
 */
@Composable
private fun BotScreenKeyCap(key: BotScreenBarKey, selected: Boolean, press: (BotScreenBarKey) -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val ink = Theme[colors][if (selected) onAccent else text]
    val description = botScreenKeyDescription(key)
    val touch = if (key is BotScreenBarKey.Held) {
        Modifier.toggleable(selected, interaction, indication = null, role = Role.Checkbox) { press(key) }
    } else {
        Modifier.clickable(interaction, indication = null, role = Role.Button) { press(key) }
    }
    Box(
        modifier
            .height(MinTouchTarget)
            .handCursor()
            .then(touch)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp, vertical = 5.dp)
                .clip(shape)
                .background(if (selected) Theme[colors][accent] else pressFill(interaction, rest = Color.Transparent), shape)
                .indication(interaction, rememberHoverIndication(ink, shape)),
            contentAlignment = Alignment.Center,
        ) {
            val icon = botScreenKeyIcon(key)
            if (icon != null) {
                UnstyledIcon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(21.dp))
            } else {
                Text(botScreenKeyLabel(key), style = Theme[typography][label], color = ink, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}

private fun botScreenKeyIcon(key: BotScreenBarKey): ImageVector? = when ((key as? BotScreenBarKey.Named)?.key) {
    BotScreenKey.Left -> Glyphs.ArrowLeft
    BotScreenKey.Right -> Glyphs.ArrowRight
    BotScreenKey.Up -> Glyphs.ArrowUp
    BotScreenKey.Down -> Glyphs.ArrowDown
    BotScreenKey.Backspace -> Glyphs.Delete
    BotScreenKey.Enter -> Glyphs.CornerDownLeft
    else -> null
}

@Composable
private fun botScreenKeyLabel(key: BotScreenBarKey): String = when (key) {
    BotScreenBarKey.CtrlAltDel -> "Ctrl+Alt+Del"
    is BotScreenBarKey.Held -> when (key.modifier) {
        BotScreenModifier.Ctrl -> "Ctrl"
        BotScreenModifier.Alt -> "Alt"
        BotScreenModifier.Shift -> "Shift"
        BotScreenModifier.Super -> stringResource(Res.string.botscreen_key_super)
    }
    is BotScreenBarKey.Named -> when (key.key) {
        BotScreenKey.Escape -> "Esc"
        BotScreenKey.Tab -> "Tab"
        else -> key.key.name
    }
}

/** What a screen reader says for a key drawn as an icon; a labelled key reads its label. */
@Composable
private fun botScreenKeyDescription(key: BotScreenBarKey): String? = when ((key as? BotScreenBarKey.Named)?.key) {
    BotScreenKey.Left -> stringResource(Res.string.botscreen_key_left)
    BotScreenKey.Right -> stringResource(Res.string.botscreen_key_right)
    BotScreenKey.Up -> stringResource(Res.string.botscreen_key_up)
    BotScreenKey.Down -> stringResource(Res.string.botscreen_key_down)
    BotScreenKey.Backspace -> stringResource(Res.string.botscreen_key_backspace)
    BotScreenKey.Enter -> stringResource(Res.string.botscreen_key_enter)
    else -> null
}
