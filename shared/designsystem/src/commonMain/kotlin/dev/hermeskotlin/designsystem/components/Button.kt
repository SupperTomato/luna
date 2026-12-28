package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.ProvideContentColor
import com.composeunstyled.Text
import com.composeunstyled.UnstyledButton
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.typography

/** The pointing hand under the mouse while [enabled], as a link has: what it's over can be clicked. */
fun Modifier.handCursor(enabled: Boolean = true): Modifier = if (enabled) pointerHoverIcon(PointerIcon.Hand) else this

/**
 * [Primary] is the screen's main action, the one key with moonlight on it; [Secondary] a soft pane; [Outline] a hairline
 * only; [Ghost] the accent's text, for quiet actions (Cancel, Learn more); [Danger] the danger colour filled in, so a
 * destructive action or a Stop is the clearest thing near it; [Inverse] is the text colour filled in, for a strong action
 * that isn't the screen's one primary, like Run now; [Tonal] a pane a step stronger than [Secondary], for answers that
 * must weigh the same (both sides of a [DecisionButtons]).
 */
enum class ButtonVariant { Primary, Secondary, Outline, Ghost, Danger, Inverse, Tonal }

/** [desktopHeight] is the height under a mouse, where a button needn't be a thumb's size. */
enum class ButtonSize(val height: Dp, val horizontalPadding: Dp, val iconSize: Dp, val fontSize: TextUnit, val desktopHeight: Dp) {
    Small(38.dp, 16.dp, 17.dp, 14.5.sp, 32.dp),
    Medium(46.dp, 20.dp, 19.dp, 15.5.sp, 38.dp),
    Large(54.dp, 24.dp, 20.dp, 16.5.sp, 44.dp),
}

/**
 * The one button: a key (46 tall, 38 compact, 54 for a page's own action) with corners a third of its height. Style comes from [variant] and [size]; call sites don't restyle it. Pressed, it sinks a hair and its face
 * goes a step deeper.
 */
@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Primary,
    size: ButtonSize = ButtonSize.Medium,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    /** An icon after the label instead, like the arrow on "Continue". */
    trailingIcon: ImageVector? = null,
    /** Spoken label when it needs to differ from what the button shows. */
    accessibleLabel: String? = null,
) {
    val look = buttonLook(variant, enabled, controlColors())
    val shape = ControlKeyShape(Theme[radii][radiusMedium])
    val press = remember { ControlPress() }
    val live = enabled && !loading

    UnstyledButton(
        onClick = onClick,
        enabled = live,
        modifier = modifier
            .then(if (accessibleLabel == null) Modifier else Modifier.semantics { contentDescription = accessibleLabel })
            .handCursor(live)
            .defaultMinSize(minHeight = if (LocalDesktopLayout.current) size.desktopHeight else size.height)
            .settlesWith(press)
            .clip(shape)
            .keyFace(look.fill, look.foot, shape, look.rim)
            .pressedFace(press, look.ink),
        indication = rememberControlIndication(press, look.ink, look.ring, shape),
        contentPadding = PaddingValues(horizontal = size.horizontalPadding, vertical = LabelMargin),
    ) {
        ProvideContentColor(look.ink) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(ButtonIconGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    loading -> Spinner(Modifier.size(size.iconSize), color = look.ink)
                    leadingIcon != null -> UnstyledIcon(leadingIcon, contentDescription = null, modifier = Modifier.size(size.iconSize), tint = look.ink)
                }
                Text(
                    text,
                    style = size.labelStyle(),
                    // Large text wraps to a second line inside the key rather than running out of it.
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false)
                        .then(if (accessibleLabel == null) Modifier else Modifier.clearAndSetSemantics {}),
                )
                if (trailingIcon != null && !loading) {
                    UnstyledIcon(trailingIcon, contentDescription = null, modifier = Modifier.size(size.iconSize), tint = look.ink)
                }
            }
        }
    }
}

private val ButtonIconGap = 8.dp

/** Kept clear over and under a label that takes two lines; one line sits well inside every size's height. */
private val LabelMargin = 4.dp

/** The leading of a label that wrapped. */
private const val LABEL_LEADING = 1.3f

/** A button's words at this size. */
@Composable
private fun ButtonSize.labelStyle(): TextStyle =
    Theme[typography][label].copy(fontSize = fontSize, lineHeight = fontSize * LABEL_LEADING, fontWeight = FontWeight.SemiBold)

/** Width for one line of [text] in a ghost button with a leading icon. */
@Composable
fun ButtonSize.labelledIconWidth(text: String): Dp {
    val measurer = rememberTextMeasurer()
    val style = labelStyle()
    return with(LocalDensity.current) {
        (measurer.measure(text, style = style, maxLines = 1, softWrap = false).size.width +
            2 * horizontalPadding.roundToPx() + iconSize.roundToPx() + ButtonIconGap.roundToPx()).toDp()
    }
}

/**
 * What a [Button] is drawn in: its key's [fill], running to [foot] on a lit one, the [ink] of its words and icons, the
 * keyboard's focus [ring], and the [rim] round it if it has one.
 */
@Immutable
internal class ButtonLook(val fill: Color, val ink: Color, val ring: Color, val foot: Color = fill, val rim: Color = Color.Transparent)

/** The look of a [variant] button, [enabled] or off, in the colours [c]. */
internal fun buttonLook(variant: ButtonVariant, enabled: Boolean, c: ControlColors): ButtonLook {
    if (!enabled) return when (variant) {
        // Off, a filled key keeps a body in neutral glass, never a dimmed accent (which reads khaki on black).
        ButtonVariant.Primary, ButtonVariant.Danger, ButtonVariant.Inverse -> ButtonLook(c.surface3, c.text3, c.accent)
        ButtonVariant.Secondary, ButtonVariant.Tonal -> ButtonLook(c.surface2, c.text3, c.accent, rim = c.outline)
        ButtonVariant.Outline -> ButtonLook(Color.Transparent, c.text3, c.accent, rim = c.stroke)
        ButtonVariant.Ghost -> ButtonLook(Color.Transparent, c.text3, c.accent)
    }
    return when (variant) {
        // Light falls on it from above, as it does on every pane, as far as its words still read.
        ButtonVariant.Primary -> ButtonLook(
            fill = litStep(c.accent, c.accentHigh, c.onAccent, LIT_HEAD), ink = c.onAccent, ring = c.onAccent,
            foot = litStep(c.accent, c.accentLow, c.onAccent, LIT_FOOT),
        )
        ButtonVariant.Secondary -> ButtonLook(c.surface2, c.text, c.accent, rim = c.outline)
        ButtonVariant.Outline -> ButtonLook(Color.Transparent, c.text, c.accent, rim = c.strokeStrong)
        ButtonVariant.Ghost -> ButtonLook(Color.Transparent, c.accentText, c.accent)
        // Whichever inverse colour reads on it: the night ground on Night's light red, white on the day's deep one.
        ButtonVariant.Danger -> controlInk(c.danger, c.onInverse, c.inverse).let { ButtonLook(c.danger, it, ring = it) }
        ButtonVariant.Inverse -> ButtonLook(c.inverse, c.onInverse, ring = c.onInverse)
        ButtonVariant.Tonal -> ButtonLook(c.surface3, c.text, c.accent, rim = c.outline)
    }
}

/** How far a lit key's head goes toward the accent's light, and its foot toward the shade. */
private const val LIT_HEAD = 0.85f
private const val LIT_FOOT = 0.22f
