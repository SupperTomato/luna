package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error as markError
import androidx.compose.ui.semantics.password as markPassword
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledButton
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesignWords
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.EyeOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography

/** Shows every code point as a bullet; the underlying [TextFieldState] keeps the real text. */
private object PasswordMask : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        var index = 0
        // The buffer shrinks as surrogate pairs become one bullet, so read it live: [index] is the next unmasked char.
        while (index < length) {
            val end = if (charAt(index).isHighSurrogate() && index + 1 < length && charAt(index + 1).isLowSurrogate()) index + 2 else index + 1
            // Each replacement is an editing unit. Keep a code point together, not the whole password, and give it one
            // bullet: an offset inside a replacement maps back to the whole range, so a cursor that arrow keys, TalkBack or
            // a selection handle put between two bullets of an emoji would select it, and the next key would replace it.
            replace(index, end, "•")
            index++
        }
    }
}

/**
 * The one text input: optional label above, helper/error text below, both flush with it, so that a field on a page's margin
 * keeps the page to one line; a soft pane in the corners the app's keys have.
 * Typed in, it takes an edge of the accent's, strong enough to be seen in any palette; wrong, it is tinted in the danger
 * colour with a fine edge of it, and an alert stands before the [error]; off, it lies flat with its words quiet.
 * [password] masks the text and adds a show/hide toggle; [clearable] adds a clear button once non-empty.
 */
@Composable
fun TextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    /** Grows up to this many lines when not [singleLine], then scrolls. */
    maxLines: Int = Int.MAX_VALUE,
    password: Boolean = false,
    leadingIcon: ImageVector? = null,
    clearable: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    /** Lets the caller move focus into the field, e.g. when a search opens. */
    focusRequester: FocusRequester? = null,
    /** On the desktop, takes the focus as it shows, so a dialog's or page's field is typed in straight away. */
    autofocus: Boolean = false,
    /** What autofill may offer here, e.g. [ContentType.SmsOtpCode]; null offers nothing. */
    contentType: ContentType? = null,
    /** Something inside the field's end, like the connect screen's Test button. */
    trailing: (@Composable () -> Unit)? = null,
) {
    var revealed by remember { mutableStateOf(false) }
    val desktop = LocalDesktopLayout.current
    val focusNow = autofocus && desktop
    val ownRequester = remember { FocusRequester() }
    val requester = focusRequester ?: ownRequester.takeIf { focusNow }
    if (focusNow) {
        LaunchedEffect(Unit) {
            // A dialog's panel is only put in on the frame after it opens, as the sheet's own focus waits for.
            withFrameNanos {}
            withFrameNanos {}
            runCatching { requester?.requestFocus() }
        }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val look = fieldLook(controlColors(), enabled, wrong = error != null)
    // Read only while drawing.
    val focus = animateFloatAsState(if (focused) 1f else 0f, if (LocalLunaMotion.current == false) snap() else tween(FOCUS_MILLIS), label = "field")
    // A field that's off keeps its text: nothing in it offers to take the text away.
    val canClear = clearable && enabled && state.text.isNotEmpty()
    val gutter = if (desktop) 12.dp else 16.dp
    val keySize = if (desktop) 28.dp else 40.dp

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (label != null) {
            Text(label, style = Theme[typography][labelStyle], color = Theme[colors][textSecondary])
        }
        UnstyledTextField(
            state = state,
            enabled = enabled,
            accessibilityLabel = label,
            textStyle = Theme[typography][body],
            textColor = look.ink,
            cursorBrush = SolidColor(Theme[colors][accent]),
            // UnstyledTextField defaults to unspecified colors, which hides the selection and its handles.
            selectionColors = LocalTextSelectionColors.current,
            lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(maxHeightInLines = maxLines),
            keyboardOptions = if (password) {
                keyboardOptions.copy(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)
            } else {
                keyboardOptions
            },
            outputTransformation = if (password && !revealed) PasswordMask else null,
            onKeyboardAction = onKeyboardAction,
            interactionSource = interactionSource,
            modifier = Modifier
                .then(requester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .then(if (password) Modifier.semantics { markPassword() } else Modifier)
                .then(contentType?.let { type -> Modifier.semantics { this.contentType = type } } ?: Modifier)
                // Said with the field itself, so a screen reader hears what's wrong while in it.
                .then(error?.let { problem -> Modifier.semantics { markError(problem) } } ?: Modifier)
                .then(if (singleLine) Modifier else Modifier.commitComposingOnEnter(state))
                .fillMaxWidth()
                // Under a mouse a desktop field keeps to a desktop's 40dp, as a phone's does to a finger's 52dp.
                .defaultMinSize(minHeight = if (desktop) 40.dp else 52.dp)
                .fieldFrame(look, Theme[radii][radiusMedium], focus)
                // A trailing control brings its own 48dp touch target, so the field keeps to 52dp round it.
                .padding(
                    start = gutter,
                    end = when {
                        trailing != null -> 6.dp
                        // The key's glyph, not its touch target, ends as far from the edge as the text starts.
                        canClear || password -> gutter - (keySize - FIELD_GLYPH) / 2
                        else -> gutter
                    },
                    // A field of several lines keeps room above its first line and below its last.
                    top = if (trailing != null) 2.dp else if (singleLine) 6.dp else 12.dp,
                    bottom = if (trailing != null) 2.dp else if (singleLine) 6.dp else 12.dp,
                ),
        ) {
            Row(Modifier.defaultMinSize(minHeight = if (desktop && trailing == null) 28.dp else 40.dp), verticalAlignment = Alignment.CenterVertically) {
                if (leadingIcon != null) {
                    UnstyledIcon(
                        leadingIcon,
                        contentDescription = null,
                        tint = Theme[colors][textTertiary],
                        modifier = Modifier.padding(end = 10.dp).size(FIELD_GLYPH),
                    )
                }
                TextInput(
                    modifier = Modifier.weight(1f),
                    // A hint keeps to the field's lines and ends in an ellipsis: wrapped in a one-line field, its second
                    // line was cut off unseen, so hints read as if they stopped mid-phrase (seen on an emulator).
                    placeholder = placeholder?.let {
                        {
                            Text(
                                it,
                                style = Theme[typography][body],
                                color = Theme[colors][textTertiary],
                                maxLines = if (singleLine) 1 else maxLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                )
                val words = LocalDesignWords.current
                if (canClear) FieldKey(Glyphs.X, words.clear, keySize) { state.clearText() }
                if (password) {
                    FieldKey(if (revealed) Glyphs.EyeOff else Glyphs.Eye, if (revealed) words.hidePassword else words.showPassword, keySize) {
                        revealed = !revealed
                    }
                }
                if (trailing != null) {
                    Box(Modifier.padding(start = 8.dp)) { trailing() }
                }
            }
        }
        if (error != null) {
            val line = @Composable { FieldError(error) }
            // An error can be copied on the desktop, to look it up or pass it on.
            if (desktop) SelectionContainer { line() } else line()
        } else if (supportingText != null) {
            Text(supportingText, style = Theme[typography][caption], color = Theme[colors][textTertiary])
        }
    }
}

/** What's wrong with a field, under it: an alert the size of the words' line, so colour alone doesn't say it, then the words. */
@Composable
private fun FieldError(words: String) {
    val ink = Theme[colors][danger]
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        UnstyledIcon(
            Glyphs.CircleAlert,
            contentDescription = null,
            tint = ink,
            // Beside the first line of an error that wraps, and as large as a large font makes it.
            modifier = Modifier.padding(top = 1.dp).size(with(LocalDensity.current) { ERROR_GLYPH.toDp() }),
        )
        Text(words, style = Theme[typography][caption], color = ink, modifier = Modifier.weight(1f))
    }
}

/** A button inside a field's end (clear, show the password): a 20dp glyph in a target [size] square, no taller than the field's line. */
@Composable
private fun FieldKey(icon: ImageVector, words: String, size: Dp, onClick: () -> Unit) {
    val ink = Theme[colors][textTertiary]
    val press = remember { ControlPress() }
    UnstyledButton(
        onClick = onClick,
        modifier = Modifier.size(size).handCursor().clip(CircleShape).pressedFace(press, ink),
        indication = rememberControlIndication(press, ink, ring = Theme[colors][accent], CircleShape),
    ) {
        UnstyledIcon(icon, contentDescription = words, tint = ink, modifier = Modifier.size(FIELD_GLYPH))
    }
}

/**
 * What a [TextField] is drawn in: its [fill], its [edge] at rest (if any) and while [focused], the flat [ring] round it then, and
 * the [ink] of its text.
 */
@Immutable
internal class FieldLook(val fill: Color, val edge: Color, val focused: Color, val ring: Color, val ink: Color)

/** The look of a field, [enabled] or off, right or [wrong], in the colours [c]. */
internal fun fieldLook(c: ControlColors, enabled: Boolean, wrong: Boolean): FieldLook {
    val focused = controlAccentLine(c.ground, c.accent, c.accentLow, c.accentText)
    return when {
        !enabled -> FieldLook(c.well, c.outline, focused, Color.Transparent, c.text3)
        wrong -> FieldLook(c.danger.fade(WRONG_TINT).compositeOver(c.input), c.danger.fade(WRONG_EDGE), c.danger, c.danger.fade(FOCUS_LIGHT), c.text)
        else -> FieldLook(c.input, c.outline, focused, focused.fade(FOCUS_LIGHT), c.text)
    }
}

/** How strong the band of light round a focused field is, beside its edge. */
private const val FOCUS_LIGHT = 0.16f

/** How much of the danger colour a wrong field's pane and, until it is typed in, its edge take. */
private const val WRONG_TINT = 0.08f
private const val WRONG_EDGE = 0.82f

/**
 * A field's body and its edge, with corners up to [most]. As [focus] goes from 0 to 1 the edge turns and thickens, and a
 * flat band of the accent's tint grows just outside it: outside only, since the fill lets through what's under it.
 */
private fun Modifier.fieldFrame(look: FieldLook, most: Dp, focus: State<Float>): Modifier = drawBehind {
    val on = focus.value
    val corner = controlCorner(size.height, most.toPx())
    if (on > 0f) {
        val band = FOCUS_BAND.toPx() * on
        drawRoundRect(
            look.ring,
            topLeft = Offset(-band / 2, -band / 2),
            size = Size(size.width + band, size.height + band),
            cornerRadius = CornerRadius(corner + band / 2),
            style = Stroke(band),
        )
    }
    drawRoundRect(look.fill, cornerRadius = CornerRadius(corner))
    // At rest it has no edge, but in a look that outlines things; it comes in with the focus.
    val edge = lerp(if (look.edge.alpha == 0f) look.focused.copy(alpha = 0f) else look.edge, look.focused, on)
    if (edge.alpha == 0f) return@drawBehind
    val thickness = 1f + (FIRM_EDGE - 1f) * on
    val width = 1.dp.toPx() * thickness
    drawRoundRect(
        edge,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius((corner - width / 2).coerceAtLeast(0f)),
        style = Stroke(width),
    )
}

/** The icons in a field, before its text and in its keys. */
private val FIELD_GLYPH = 20.dp

/** The alert before an error, sized with its words. */
private val ERROR_GLYPH = 14.sp

/** How wide the band round a focused field is, and how much thicker than a hairline its edge gets. */
private val FOCUS_BAND = 3.dp
private const val FIRM_EDGE = 1.5f

private const val FOCUS_MILLIS = 140
