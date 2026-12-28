package dev.hermeskotlin.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.luna_credit_based_on
import org.jetbrains.compose.resources.stringResource

/**
 * A desktop window's top edge, which has no bar of its own: the screens run up to it, and the window's buttons sit over
 * its first [height]: [start] wide at the left (a Mac's), [end] at the right (Windows' and Linux's). [frame] goes on the
 * window's root, where it tells a drag on the free room up there from a click on the app's own controls in it.
 */
@Immutable
class TitleBar(val start: Dp, val end: Dp, val height: Dp, val frame: Modifier)

/** The window buttons over the screens, in pixels: the zoom the screens are drawn at doesn't move them. */
@Immutable
internal class WindowControls(val start: Int, val end: Int, val height: Int) {
    companion object {
        val None = WindowControls(0, 0, 0)
    }
}

internal val LocalWindowControls = staticCompositionLocalOf { WindowControls.None }

/**
 * Pads this row clear of the window's buttons where it runs under them along the window's top edge, so the sidebar's
 * header and the chat's sit in the buttons' row without a button of the app's going under Close. The buttons keep their
 * side in a language read right to left, and so does the room left for them. Nothing changes where there are no such
 * buttons (the phone) or the row is lower down.
 */
internal fun Modifier.clearOfWindowControls(): Modifier = composed {
    val controls = LocalWindowControls.current
    if (controls.height == 0) return@composed this
    val windowWidth = LocalWindowInfo.current.containerSize.width
    var left by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    this
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInRoot()
            val under = bounds.top < controls.height
            left = if (under) (controls.start - bounds.left).toInt().coerceAtLeast(0) else 0
            right = if (under) (bounds.right - (windowWidth - controls.end)).toInt().coerceAtLeast(0) else 0
        }
        .absolutePadding(left = with(density) { left.toDp() }, right = with(density) { right.toDp() })
}

/** How far down the window's buttons reach, at the zoom the screens are drawn at; zero on a phone. */
@Composable
internal fun windowControlsHeight(): Dp = with(LocalDensity.current) { LocalWindowControls.current.height.toDp() }

/** Room between the app's last control in the buttons' row and the window's first button. */
internal val WINDOW_CONTROLS_GAP = 8.dp

/**
 * What a window beside the app's shows (a chat in its own), run up to the window's top edge as the app's screens are and
 * drawn at the app's [zoom]. While the window has the width for both, the page's own head stands in the row of the
 * window's buttons ([titleBar]); in a narrower one that row holds the buttons alone, and the head has the whole line
 * under it. [content] is the same through both, so resizing the window loses nothing in it. With no [titleBar] the
 * system draws a bar over the window, and nothing has to keep clear.
 */
@Composable
fun WindowScreens(titleBar: TitleBar?, zoom: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val shared = with(density) { LocalWindowInfo.current.containerSize.width.toDp() } >= SHARED_ROW_FROM
    // Kept while nothing about it changes: every screen reads it, and a new one would draw them all again.
    val controls = remember(titleBar, shared, density) {
        fun room(side: Dp) = if (side > 0.dp) with(density) { (side + WINDOW_CONTROLS_GAP).roundToPx() } else 0
        if (titleBar == null || !shared) WindowControls.None
        else WindowControls(room(titleBar.start), room(titleBar.end), with(density) { titleBar.height.roundToPx() })
    }
    Box(Modifier.fillMaxSize().then(titleBar?.frame ?: Modifier).padding(top = if (titleBar == null || shared) 0.dp else titleBar.height)) {
        CompositionLocalProvider(
            LocalWindowControls provides controls,
            LocalDensity provides Density(density.density * zoom, density.fontScale),
            content = content,
        )
    }
}

/** From this width a chat's head and the window's buttons stand on one line with room left for the chat's name. */
private val SHARED_ROW_FROM = 640.dp

/** Whose work Luna contains, as Settings' About credits it, for the desktop's About window: one text, in one catalogue. */
@Composable
fun lunaCredit(): String = stringResource(Res.string.luna_credit_based_on)
