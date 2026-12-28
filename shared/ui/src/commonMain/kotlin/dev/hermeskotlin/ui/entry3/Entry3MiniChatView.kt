package dev.hermeskotlin.ui.entry3

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.entry3.Entry3MiniChat
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.commitComposingOnEnter
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.panelFill
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Maximize2
import dev.hermeskotlin.designsystem.icons.PictureInPicture2
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.assistant.LitKey
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.filter
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * The phone's ways to follow a chat over other apps (R3-10-6, R3-28-3): picture-in-picture for the open chat. Given by
 * the Android app; null elsewhere, and the menu row hides.
 */
interface Entry3OverApps {
    fun openPictureInPicture()
}

/** The chat menu's Picture in picture, while Settings › Triggers and shortcuts › Picture in picture is on. */
@Composable
fun Entry3PipMenuAction(dismiss: () -> Unit) {
    val over = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Entry3OverApps>() }.getOrNull() } ?: return
    val settings = rememberEntry3Settings() ?: return
    if (!settings.entryAutomation3.pipChat) return
    SheetAction(stringResource(Res.string.ea3_pip_menu), Glyphs.PictureInPicture2, {
        dismiss()
        over.openPictureInPicture()
    })
}

/**
 * A chat drawn small: its title, its last messages and the reply streaming now ([mini]). With a [composer], a line to write
 * on under it (the floating chat); without, read only (picture-in-picture). [onOpen] opens the chat in the app, [onClose]
 * closes the small window. It reads as the chat does: what the user asked in the serif, Hermes's words in plain text, and
 * nothing round either. [compact] leaves only the words, for a window the size of a stamp.
 */
@Composable
fun Entry3MiniChatView(
    mini: Entry3MiniChat,
    modifier: Modifier = Modifier,
    composer: TextFieldState? = null,
    onSend: () -> Unit = {},
    onOpen: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    val title = mini.title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.ea3_mini_untitled)
    if (compact) {
        Column(modifier.background(panelFill()).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (mini.running) PhaseMark(0.5f, size = 10.dp, tone = PhaseTone.Working)
                Text(title, style = Theme[typography][label], color = Theme[colors][textColor], maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MiniLines(mini, compact = true)
        }
        return
    }
    // Opaque: it lies over whatever app is behind it.
    Column(modifier.glass(RoundedCornerShape(Theme[radii][radiusLarge]), panelFill(), floating = true)) {
        Row(Modifier.fillMaxWidth().padding(start = MiniSide, end = MiniSide - 14.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    title, style = Theme[typography][section], color = Theme[colors][textColor], maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (mini.running) {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        PhaseMark(0.5f, size = 11.dp, tone = PhaseTone.Working)
                        Text(stringResource(Res.string.luna_shell_writing), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            onOpen?.let { IconButton(Glyphs.Maximize2, stringResource(Res.string.ea3_mini_open), onClick = it) }
            onClose?.let { IconButton(Glyphs.X, stringResource(Res.string.ea3_mini_close), onClick = it) }
        }
        MiniLines(mini, compact = false)
        if (composer != null) MiniAskLine(composer, onSend)
    }
}

/** The last messages, the newest in view. */
@Composable
private fun ColumnScope.MiniLines(mini: Entry3MiniChat, compact: Boolean) {
    val scroll = rememberScrollState()
    LaunchedEffect(scroll) {
        // Before the first layout it says there is no end.
        snapshotFlow { scroll.maxValue }.filter { it != Int.MAX_VALUE }.collect { scroll.scrollTo(it) }
    }
    val quiet = Theme[typography][if (compact) caption else bodySmall]
    // What was asked, in the serif the chat sets it in, or a step quieter where a stamp's type is too small for one.
    val asked = if (compact) quiet else Theme[typography][section].copy(fontSize = 17.sp, lineHeight = 22.sp)
    Column(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .fadeWhereMore(scroll)
            .verticalScroll(scroll)
            .padding(horizontal = if (compact) 0.dp else MiniSide, vertical = if (compact) 4.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 10.dp),
    ) {
        if (mini.hasMore && !compact) Text(stringResource(Res.string.ea3_mini_more), style = quiet, color = Theme[colors][textTertiary])
        if (mini.lines.isEmpty()) Text(stringResource(Res.string.ea3_mini_empty), style = quiet, color = Theme[colors][textTertiary])
        // A reply that has no words yet isn't one: the half moon at the title says that it is being written.
        mini.lines.filter { it.text.isNotEmpty() }.forEach { line ->
            Text(line.text, style = if (line.mine) asked else quiet, color = Theme[colors][if (line.mine && compact) textSecondary else textColor])
        }
    }
}

/** The line to write on, at the pane's foot on a low horizon, with the lit key that sends. */
@Composable
private fun MiniAskLine(composer: TextFieldState, onSend: () -> Unit) {
    val style = Theme[typography][body]
    Row(
        Modifier.fillMaxWidth().horizon(rise = 9.dp).padding(start = MiniSide, end = 10.dp, top = 12.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        UnstyledTextField(
            state = composer,
            textStyle = style,
            textColor = Theme[colors][textColor],
            cursorBrush = SolidColor(Theme[colors][accent]),
            selectionColors = LocalTextSelectionColors.current,
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.weight(1f).commitComposingOnEnter(composer),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp), contentAlignment = Alignment.CenterStart) {
                TextInput(
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(Res.string.ea3_mini_placeholder), style = style, color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
        LitKey(Glyphs.ArrowUp, stringResource(Res.string.ea3_mini_send), 48.dp, enabled = composer.text.isNotBlank(), onClick = onSend)
    }
}

/** The words' margin in so small a pane. */
private val MiniSide = 18.dp
