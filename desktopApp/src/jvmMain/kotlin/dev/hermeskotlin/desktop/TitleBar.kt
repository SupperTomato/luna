package dev.hermeskotlin.desktop

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.areAnyPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import com.jetbrains.JBR
import com.jetbrains.WindowDecorations
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ControlKeyShape
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Minus
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.desktop.WindowChrome.dragsWindowByTop
import dev.hermeskotlin.desktop.resources.*
import dev.hermeskotlin.ui.TitleBar
import java.awt.Frame
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** The row at a window's top that drags it, with the system's own buttons in it. */
private val TITLE_BAR_HEIGHT = 40.dp

/** The same row in Luna's own frame: down to the foot of the buttons, which are level with the icons of a page's head. */
private val LUNA_BAR_HEIGHT = 45.dp

/** A window button's target, and how far the three stand from the window's top and side: past the edge that resizes it. */
private val BUTTON_SIZE = 36.dp
private val BUTTONS_TOP = 9.dp
private val BUTTONS_SIDE = 8.dp

/**
 * A window's top edge. It has no bar: the page runs up to it, what the page leaves free there drags the window, and the
 * window's buttons stand in the corner. Where the runtime keeps the system's own buttons (Windows, macOS) they are only
 * made as quiet as the page; on Linux, in Luna's own frame ([WindowChrome.ownFrame]), the three are Luna's.
 */
internal sealed interface DesktopTitleBar {

    /** The row as the window's screens share it: the room its buttons take, and what drags the window. */
    @Composable
    fun forScreens(): TitleBar

    /** The buttons, in the theme's inks. Goes over the screens, in the theme, with the whole window for its room. */
    @Composable
    fun Buttons()

    companion object {
        /**
         * Takes over [window]'s top edge while in composition; null where the system's bar stays over it. [fixed] is for a
         * window that has only the one size: it has nothing but Close in Luna's frame.
         */
        @Composable
        fun rememberFor(window: Frame, state: WindowState, onClose: () -> Unit, fixed: Boolean = false): DesktopTitleBar? {
            val close by rememberUpdatedState(onClose)
            val titleBar = remember<DesktopTitleBar?>(window) {
                when {
                    WindowChrome.ownFrame -> LunaTitleBar(window, state, fixed) { close() }
                    runCatching { JBR.isWindowDecorationsSupported() }.getOrDefault(false) -> {
                        val decorations = JBR.getWindowDecorations()
                        val bar = decorations.createCustomTitleBar().apply { height = TITLE_BAR_HEIGHT.value }
                        decorations.setCustomTitleBar(window, bar)
                        SystemTitleBar(bar)
                    }
                    else -> null
                }
            }
            DisposableEffect(window) {
                onDispose { if (titleBar is SystemTitleBar) JBR.getWindowDecorations().setCustomTitleBar(window, null) }
            }
            return titleBar
        }
    }
}

/**
 * The top edge as the JetBrains Runtime lends it: the app draws under it, with the system's window buttons, dragging,
 * snapping and resizing left as they are.
 */
private class SystemTitleBar(private val bar: WindowDecorations.CustomTitleBar) : DesktopTitleBar {

    /** [TitleBar.frame] sees each event in the row's height after the app's controls have, so a click on one stays the app's. */
    @Composable
    override fun forScreens(): TitleBar {
        // The runtime measures the system's buttons once the window is up, and again when they change (another
        // screen's scale, full screen on a Mac): looked at often until they're known, then every second.
        var insets by remember { mutableStateOf(bar.leftInset to bar.rightInset) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(if (insets.first == 0f && insets.second == 0f) 100 else 1000)
                insets = bar.leftInset to bar.rightInset
            }
        }
        return remember(insets) {
            TitleBar(insets.first.dp, insets.second.dp, TITLE_BAR_HEIGHT, Modifier.draggable(bar, below = TITLE_BAR_HEIGHT))
        }
    }

    /** Tells the system's buttons the theme's inks: quiet at rest, lit under the mouse. A Mac's keep their colours. */
    @Composable
    override fun Buttons() {
        val ground = Theme[colors][background]
        val rest = Theme[colors][textMuted]
        val lit = Theme[colors][text]
        val over = Theme[colors][surface2].compositeOver(ground)
        val held = Theme[colors][surface3].compositeOver(ground)
        LaunchedEffect(bar, ground, rest, lit, over, held) {
            bar.putProperty("controls.dark", ground.luminance() < 0.5f)
            bar.putProperty("controls.foreground.normal", rest.toAwt())
            bar.putProperty("controls.foreground.hovered", lit.toAwt())
            bar.putProperty("controls.foreground.pressed", lit.toAwt())
            bar.putProperty("controls.foreground.inactive", rest.fade(BEHIND).compositeOver(ground).toAwt())
            bar.putProperty("controls.background.hovered", over.toAwt())
            bar.putProperty("controls.background.pressed", held.toAwt())
        }
    }

    /**
     * Compose takes every mouse event in the window, so the runtime would see the row as the app's and never drag it.
     * Each event above [below] that nothing took says it's the title bar's: drag, double-click to maximize, Windows' snap
     * layouts. One a control took (a press until its release) stays the app's.
     */
    private fun Modifier.draggable(bar: WindowDecorations.CustomTitleBar, below: Dp): Modifier = pointerInput(bar, below) {
        val limit = below.toPx()
        awaitPointerEventScope {
            var inControl = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                // With no button down, no control is being pressed, though its release went to a popup this never saw.
                if (inControl && event.type != PointerEventType.Release && !event.buttons.areAnyPressed) inControl = false
                event.changes.forEach {
                    if (it.position.y >= limit && !inControl) return@forEach
                    if (!it.isConsumed && !inControl) {
                        bar.forceHitTest(false)
                    } else {
                        if (event.type == PointerEventType.Press) inControl = true
                        if (event.type == PointerEventType.Release) inControl = false
                        bar.forceHitTest(true)
                    }
                }
            }
        }
    }
}

/** The top edge in Luna's own frame, for a window made without the system's: the window manager still does the moving. */
private class LunaTitleBar(
    window: Frame,
    private val state: WindowState,
    private val fixed: Boolean,
    private val onClose: () -> Unit,
) : DesktopTitleBar {
    private val bar = TitleBar(
        start = 0.dp,
        end = BUTTON_SIZE * (if (fixed) 1 else 3) + BUTTONS_SIDE,
        height = LUNA_BAR_HEIGHT,
        frame = Modifier.dragsWindowByTop(window, LUNA_BAR_HEIGHT) { if (!fixed) fillOrRestore() },
    )

    @Composable
    override fun forScreens(): TitleBar = bar

    @Composable
    override fun Buttons() {
        val floats = state.placement == WindowPlacement.Floating
        // A window that floats is black on whatever lies under it: a hairline says where it ends.
        if (floats) Box(Modifier.fillMaxSize().border(1.dp, Theme[colors][strokeStrong]))
        WindowButtons(
            filled = !floats,
            onMinimize = if (fixed) null else ({ state.isMinimized = true }),
            onFill = if (fixed) null else ::fillOrRestore,
            onClose = onClose,
        )
    }

    private fun fillOrRestore() {
        state.placement = if (state.placement == WindowPlacement.Floating) WindowPlacement.Maximized else WindowPlacement.Floating
    }
}

/**
 * A window's three buttons as Luna draws them, in the corner of what this fills: put away ([onMinimize]), fill the screen
 * or, once it does ([filled]), go back ([onFill]), and close. Quiet glyphs with nothing behind them, a step quieter still
 * while another window is in use; the one under the mouse lights up. A null action leaves its button out. They stand at the
 * right whichever way the app's language reads, as the desktop's other windows have them, and Tab passes them by.
 */
@Composable
internal fun WindowButtons(filled: Boolean, onMinimize: (() -> Unit)?, onFill: (() -> Unit)?, onClose: () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
            Row(Modifier.padding(top = BUTTONS_TOP, end = BUTTONS_SIDE)) {
                if (onMinimize != null) WindowButton(Glyphs.Minus, stringResource(Res.string.moon_desktop_window_minimize), onMinimize)
                if (onFill != null) {
                    WindowButton(
                        if (filled) Glyphs.Copy else Glyphs.Square,
                        stringResource(if (filled) Res.string.moon_desktop_window_restore else Res.string.moon_desktop_window_maximize),
                        onFill,
                    )
                }
                WindowButton(Glyphs.X, stringResource(Res.string.moon_desktop_window_close), onClose)
            }
        }
    }
}

@Composable
private fun WindowButton(icon: ImageVector, name: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val under by interaction.collectIsHoveredAsState()
    val inUse = LocalWindowInfo.current.isWindowFocused
    val lit = Theme[colors][text]
    val rest = Theme[colors][textMuted]
    val shape = ControlKeyShape(Theme[radii][radiusMedium])
    Box(
        Modifier
            .size(BUTTON_SIZE)
            .clip(shape)
            .focusProperties { canFocus = false }
            .clickable(interaction, rememberHoverIndication(lit, shape), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        UnstyledIcon(
            icon,
            contentDescription = null,
            tint = if (under) lit else if (inUse) rest else rest.fade(BEHIND),
            modifier = Modifier.size(15.dp),
        )
    }
}

/** How much of a window button's ink is left while another window is in use. */
private const val BEHIND = 0.6f

private fun Color.toAwt() = java.awt.Color(toArgb(), true)
