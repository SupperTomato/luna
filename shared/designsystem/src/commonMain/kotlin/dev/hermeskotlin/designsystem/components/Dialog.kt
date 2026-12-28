package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.composeunstyled.DialogPanel
import com.composeunstyled.Scrim
import com.composeunstyled.Text
import com.composeunstyled.UnstyledDialog
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusXLarge
import dev.hermeskotlin.designsystem.scrim
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography

/**
 * On the desktop, gives back the input mode a dialog opened in once it closes. A rename box turns the keyboard's
 * mode on to select its name; kept on after a dialog opened with the mouse, it would leave a focus ring on
 * whatever takes the focus next.
 */
@Composable
internal fun RestoreInputMode(visible: Boolean) {
    if (!LocalDesktopLayout.current) return
    val manager = LocalInputModeManager.current
    // Taken while composing, before any effect of the dialog's own can change it.
    val opened = remember { arrayOfNulls<InputMode>(1) }
    if (visible && opened[0] == null) opened[0] = manager.inputMode
    val restore = {
        opened[0]?.let { was ->
            opened[0] = null
            if (manager.inputMode != was) manager.requestInputMode(was)
        }
    }
    LaunchedEffect(visible) { if (!visible) restore() }
    // A dialog taken away while still open (its screen left) gives it back too.
    DisposableEffect(Unit) { onDispose { restore() } }
}

/**
 * How many dialogs and sheets a window has open now. A desktop's keys that act on what's behind them (stepping to
 * another chat) wait while any is, as they would in a desktop app's modal window. One per window, through
 * [LocalOpenModals]: a sheet in one window doesn't hold another's keys.
 */
class OpenModals {
    private var count by mutableIntStateOf(0)

    val any: Boolean get() = count > 0

    companion object {
        /** Counts one in this window's [OpenModals] while [visible], and no longer once it's gone from the screen. */
        @Composable
        fun Count(visible: Boolean) {
            if (!visible) return
            val modals = LocalOpenModals.current
            DisposableEffect(modals) {
                modals.count++
                onDispose { modals.count-- }
            }
        }
    }
}

/** The window's [OpenModals]; the app's theme gives each window its own. */
val LocalOpenModals = staticCompositionLocalOf { OpenModals() }

/**
 * A dialog's distance from the edges of a window [room] across or tall: a twentieth of it, at most 24dp, closing in to
 * [least] as the window gets small, where every line counts.
 */
internal fun dialogMargin(room: Dp, least: Dp): Dp = (room / 20).coerceIn(least, 24.dp)

private fun Modifier.dialogMargins(): Modifier = layout { measurable, constraints ->
    val across = dialogMargin(constraints.maxWidth.toDp(), least = 16.dp).roundToPx()
    val tall = dialogMargin(constraints.maxHeight.toDp(), least = 8.dp).roundToPx()
    val placeable = measurable.measure(constraints.offset(-2 * across, -2 * tall))
    layout(placeable.width + 2 * across, placeable.height + 2 * tall) { placeable.place(across, tall) }
}

/**
 * Centered modal panel: [title], optional [message], free [content] (e.g. a text field) and a right-aligned row of
 * [actions]. Tapping the scrim or Back calls [onDismissRequest].
 *
 * However short the window, the [actions] keep their full height on screen. A long [message] scrolls; the [content] gets
 * the rest of the room, and one that can be taller scrolls in it: size it with `Modifier.weight(1f, fill = false)`.
 * Every dialog is opaque; [solid] is kept for the callers that say so.
 */
@Composable
fun Dialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    message: String? = null,
    actions: @Composable RowScope.() -> Unit,
    solid: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    RestoreInputMode(visible)
    OpenModals.Count(visible)
    UnstyledDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        overlay = { Scrim(scrimColor = Theme[colors][scrim], enter = fadeIn(), exit = fadeOut()) },
    ) {
        val desktop = LocalDesktopLayout.current
        // A desktop's dialog takes the keyboard as it opens, so Escape closes it as a desktop dialog's does, even
        // one with nothing focusable but its buttons; a field or button that took the focus first keeps it.
        val focus = remember { FocusRequester() }
        var focusInside by remember { mutableStateOf(false) }
        if (desktop) {
            LaunchedEffect(Unit) {
                withFrameNanos {}
                withFrameNanos {}
                if (!focusInside) runCatching { focus.requestFocus() }
            }
        }
        // Between the system bars and over the keyboard, so neither end of a tall dialog is under them.
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).dialogMargins(), contentAlignment = Alignment.Center) {
            DialogPanel(
                paneTitle = title,
                enter = fadeIn() + scaleIn(initialScale = 0.96f),
                exit = fadeOut() + scaleOut(targetScale = 0.96f),
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().then(
                    if (!desktop) Modifier else Modifier
                        .onFocusChanged { focusInside = it.hasFocus }
                        .focusRequester(focus)
                        .focusable()
                        .onKeyEvent { event ->
                            val escape = event.type == KeyEventType.KeyDown && event.key == Key.Escape
                            if (escape) onDismissRequest()
                            escape
                        },
                ),
            ) {
                DialogCard(title, message, actions = actions, content = content, solid = solid)
            }
        }
    }
}

/**
 * A [Dialog]'s panel on its own: the elevated surface lit from above and lifted, [title] in the heading style, an
 * optional [message], free [content] and a right-aligned row of [actions], in the room [Dialog] says each gets. For
 * showing a dialog in place (a gallery).
 */
@Composable
fun DialogCard(
    title: String,
    message: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
    @Suppress("UNUSED_PARAMETER") solid: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val desktop = LocalDesktopLayout.current
    val fill = panelFill()
    // The words belong to the title; the content and the answers each stand a step apart.
    val step = if (desktop) 14.dp else 20.dp
    Box(modifier.fillMaxWidth().glass(RoundedCornerShape(Theme[radii][radiusXLarge]), fill, floating = true)) {
        Layout(
            content = {
                Box(Modifier.fillMaxWidth()) {
                    Text(
                        title,
                        style = Theme[typography][headingStyle],
                        color = Theme[colors][textColor],
                        modifier = Modifier.semantics { heading() },
                    )
                }
                if (message == null) {
                    Spacer(Modifier)
                } else {
                    val scroll = rememberScrollState()
                    Box(Modifier.fillMaxWidth().scrollFade(scroll, fill).verticalScroll(scroll)) {
                        Text(message, style = Theme[typography][if (desktop) bodySmall else body], color = Theme[colors][textSecondary])
                    }
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (desktop) 10.dp else 12.dp), content = content)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    content = actions,
                )
            },
            modifier = Modifier.padding(if (desktop) 20.dp else 24.dp),
        ) { (name, words, form, answers), constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val near = 8.dp.roundToPx()
            val apart = step.roundToPx()
            // The answers first, then the title: a window too short for everything takes it from what can scroll.
            val row = answers.measure(loose)
            val head = name.measure(loose)
            val bounded = constraints.hasBoundedHeight
            val room = if (bounded) (constraints.maxHeight - row.height - apart - head.height).coerceAtLeast(0) else 0
            val wants = words.maxIntrinsicHeight(constraints.maxWidth)
            val kept = if (wants == 0) 0 else near + dialogMessageShare(wants, room)
            // Never more than the window has, even for content that would scroll inside a taller one: a question that
            // waits for its list to be read to the end goes by what of the list is on screen.
            val body = form.measure(if (bounded) loose.copy(maxHeight = (room - kept - apart).coerceAtLeast(0)) else loose)
            val used = if (body.height == 0) 0 else apart + body.height
            val said = words.measure(loose.copy(maxHeight = if (bounded) (room - used - near).coerceIn(0, wants) else wants))
            val saidAt = head.height + near
            val bodyAt = head.height + (if (said.height == 0) 0 else near + said.height) + apart
            val rowAt = head.height + (if (said.height == 0) 0 else near + said.height) + used + apart
            layout(maxOf(head.width, said.width, maxOf(body.width, row.width)), rowAt + row.height) {
                head.placeRelative(0, 0)
                said.placeRelative(0, saidAt)
                body.placeRelative(0, bodyAt)
                row.placeRelative(0, rowAt)
            }
        }
    }
}

/**
 * How tall a dialog's message is sure to be when it [wants] that much and shares [room] with the content: all it wants,
 * up to two fifths of the room, so a long one scrolls rather than push a form off the window. Without content it gets
 * all the room.
 */
internal fun dialogMessageShare(wants: Int, room: Int): Int = minOf(wants, room * 2 / 5)
