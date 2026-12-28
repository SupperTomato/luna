package dev.hermeskotlin.ui.connect

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.error as markError
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.input
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography

/**
 * The field for Hermes's address. It looks as the app's other fields do, but what's typed is in code type, where a 1 and
 * an l or a dot and a colon can be told apart, and reads left to right whichever way the page goes. The app's own
 * TextField has no say in its type, so this draws the same frame round one that does.
 */
@Composable
internal fun EntryAddressField(
    state: TextFieldState,
    label: String,
    placeholder: String,
    /** Why what's typed is no address, said under it. */
    error: String?,
    focusRequester: FocusRequester,
    /** Enter, or the keyboard's Go. */
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val desktop = LocalDesktopLayout.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    // Read only while drawing.
    val focus = animateFloatAsState(if (focused) 1f else 0f, if (LocalLunaMotion.current == false) snap() else tween(FOCUS_MILLIS), label = "address")
    // As large as the words of the other fields: it's read letter by letter.
    val type = Theme[typography][code].copy(fontSize = 16.sp, lineHeight = 24.sp)
    val edge = Theme[colors][if (error != null) danger else accentText]
    // A look that outlines things (high contrast, E Ink) has a strong hairline that is more line than tint.
    val outline = Theme[colors][strokeStrong].let { if (it.alpha >= OUTLINES) it else edge.copy(alpha = 0f) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = Theme[typography][labelStyle], color = Theme[colors][textSecondary])
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            UnstyledTextField(
                state = state,
                accessibilityLabel = label,
                textStyle = type,
                textColor = Theme[colors][textColor],
                cursorBrush = SolidColor(Theme[colors][accent]),
                selectionColors = LocalTextSelectionColors.current,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                onKeyboardAction = { onGo() },
                interactionSource = interactions,
                modifier = Modifier
                    .focusRequester(focusRequester)
                    // Said with the field itself, so a screen reader hears what's wrong while in it.
                    .then(if (error != null) Modifier.semantics { markError(error) } else Modifier)
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = if (desktop) 40.dp else 52.dp)
                    .addressFrame(Theme[colors][input], outline, edge, Theme[radii][radiusMedium], wrong = error != null, focus = focus)
                    .padding(horizontal = if (desktop) 12.dp else 16.dp, vertical = 6.dp),
            ) {
                Row(Modifier.defaultMinSize(minHeight = if (desktop) 28.dp else 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextInput(
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(placeholder, style = type, color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }
        if (error != null) EntryProblem(error)
    }
}

/**
 * The frame of the app's fields: a soft [fill] with corners up to [most], at rest with an [outline] only in a look that
 * has them. Typed in, or [wrong], it takes the [edge], and as [focus] comes a band of its light just outside.
 */
private fun Modifier.addressFrame(fill: Color, outline: Color, edge: Color, most: Dp, wrong: Boolean, focus: State<Float>): Modifier = drawBehind {
    val on = focus.value
    val corner = minOf(size.height / 3f, most.toPx())
    if (on > 0f) {
        val band = 3.dp.toPx() * on
        drawRoundRect(
            edge.fade(0.16f),
            topLeft = Offset(-band / 2, -band / 2),
            size = Size(size.width + band, size.height + band),
            cornerRadius = CornerRadius(corner + band / 2),
            style = Stroke(band),
        )
    }
    drawRoundRect(fill, cornerRadius = CornerRadius(corner))
    val held = if (wrong) 1f else on
    val line = lerp(outline, edge, held)
    if (line.alpha == 0f) return@drawBehind
    val width = 1.dp.toPx() * (1f + 0.5f * held)
    drawRoundRect(
        line,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius((corner - width / 2).coerceAtLeast(0f)),
        style = Stroke(width),
    )
}

private const val FOCUS_MILLIS = 140
private const val OUTLINES = 0.45f
