package dev.hermeskotlin.ui.transport

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Trash2
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger as dangerColor
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.tintSilver
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaCaption
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

// What the ways-in pages are made of. Each part keeps to the page's margins by itself: words on the one, panes on the other.

/** A page of the ways in, over the app: its title with Back, and what it holds scrolling under it. */
@Composable
internal fun T4Page(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().skyBackground().windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            LunaPageHead(title, onBack = TransportPages::close, subtitle = subtitle, large = false)
            Column(
                Modifier.fillMaxWidth().verticalScrollWithBar().padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(30.dp),
                content = content,
            )
        }
    }
}

/** A part of a page under its name, with what it is for in a quiet line or two that unfold. */
@Composable
internal fun T4Part(title: String, detail: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = PageCardSide), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LunaGroupLabel(title)
            if (detail != null) LunaCaption(detail, modifier = Modifier.padding(horizontal = PageGutter - PageCardSide))
        }
        content()
    }
}

/** One way to go, picked by a tap: what it is, what it is good for, and its moon at the end, lit for the one picked. */
@Composable
internal fun T4Way(title: String, detail: String, picked: Boolean, onPick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageCardSide)
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .selectable(picked, press, rememberHoverIndication(Theme[colors][text], shape), role = Role.RadioButton, onClick = onPick)
            .padding(horizontal = PageGutter - PageCardSide, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][text])
            Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        PhaseMark(if (picked) 1f else 0f, size = 14.dp, tone = if (picked) PhaseTone.Lit else PhaseTone.Quiet)
    }
}

/**
 * Something a page can do, as a row: what a tap does and, in the [line] under it, what came of the last time, in the danger
 * colour when that went [wrong]. While it is [busy] a half moon stands at its end and it isn't asked again.
 */
@Composable
internal fun T4Act(
    title: String,
    icon: ImageVector,
    line: String? = null,
    wrong: Boolean = false,
    busy: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val ink = Theme[colors][if (danger) dangerColor else text]
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageCardSide)
            .clip(shape)
            .background(pressFill(press))
            .handCursor(!busy)
            .clickable(press, rememberHoverIndication(ink, shape), enabled = !busy, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = PageGutter - PageCardSide, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(icon, if (danger) ink else Theme[colors][tintSilver])
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = lunaRowWords, color = ink)
            if (line != null) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][if (wrong) dangerColor else textTertiary])
        }
        if (busy) PhaseMark(0.5f, size = 14.dp, tone = PhaseTone.Working)
    }
}

/** A field of a page, its label on the page's margin and what belongs in it, or what's wrong with it, under it. */
@Composable
internal fun T4Field(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier.padding(horizontal = T4FieldSide),
    placeholder: String? = null,
    helper: String? = null,
    error: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    password: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
) = TextField(
    state = state,
    modifier = modifier,
    label = label,
    placeholder = placeholder,
    supportingText = helper,
    error = error,
    singleLine = singleLine,
    maxLines = maxLines,
    password = password,
    keyboardOptions = keyboardOptions,
)

/** How far a page's fields and the keys under them stand in: the kit starts a field's label a little further, on the margin. */
internal val T4FieldSide = PageGutter - 4.dp

/** A key's fingerprint under its label, recessed as code is and grouped so it can be compared by eye. */
@Composable
internal fun T4Fingerprint(label: String, fingerprint: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = PageCardSide), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val inset = PageGutter - PageCardSide
        Text(label, style = Theme[typography][labelStyle], color = Theme[colors][textSecondary], modifier = Modifier.padding(horizontal = inset))
        // Rows of 19 characters at most: short enough for the cover screen, so no row wraps and no group breaks.
        Text(
            t4GroupFingerprint(fingerprint),
            style = Theme[typography][code],
            color = Theme[colors][text],
            modifier = Modifier.fillMaxWidth()
                .background(Theme[colors][well], RoundedCornerShape(Theme[radii][radiusMedium]))
                .padding(horizontal = inset, vertical = 12.dp),
        )
    }
}

/**
 * [fingerprint] laid out to be compared by eye: OpenSSH's `SHA256:<base64>` as `SHA256:` on a line of its own, then
 * rows of four groups of four (`abcd efgh ijkl mnop`), so it never wraps by width and no group is ever split. Anything
 * else (the relay's grouped hex) is left as it is.
 */
internal fun t4GroupFingerprint(fingerprint: String): String {
    val f = fingerprint.trim()
    if (!f.startsWith("SHA256:")) return f
    val body = f.removePrefix("SHA256:").filterNot { it.isWhitespace() }
    return "SHA256:\n" + body.chunked(4).chunked(4).joinToString("\n") { it.joinToString(" ") }
}

/** Words on the page's margin about what is over them; [wrong] ones in the danger colour. */
@Composable
internal fun T4Note(words: String, wrong: Boolean = false) =
    Text(
        words,
        style = Theme[typography][bodySmall],
        color = Theme[colors][if (wrong) dangerColor else textSecondary],
        modifier = Modifier.padding(horizontal = PageGutter),
    )

/** What takes something away: a row in the danger colour, the last of its part, which asks first and says what is lost. */
@Composable
internal fun T4Remove(words: String, title: String, detail: String, visible: Boolean, onAsk: () -> Unit, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    T4Act(words, Glyphs.Trash2, danger = true, onClick = onAsk)
    Dialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        message = detail,
        actions = {
            Button(stringResource(Res.string.t4_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.t4_remove), onClick = { onDismiss(); onConfirm() }, variant = ButtonVariant.Danger)
        },
    )
}
